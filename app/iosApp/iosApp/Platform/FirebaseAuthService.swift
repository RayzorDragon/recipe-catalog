import AuthenticationServices
import CryptoKit
import FirebaseAuth
import FirebaseCore
import GoogleSignIn
import Network
import Shared
import UIKit

/// `AuthService` for iOS (ADR 1, tier 1): Sign in with Apple through
/// AuthenticationServices and Google through GoogleSignIn, both signed in to
/// Firebase Auth. Created once in `iOSApp` and passed to the shared app.
final class FirebaseAuthService: NSObject, AuthService {

    private let pathMonitor = NWPathMonitor()
    /// Kept while Apple's sheet is open: the controller holds its delegate weakly.
    private var appleSignIn: AppleSignIn?
    /// Set by `useAuthEmulatorIfAsked()` in Debug builds (RC-122).
    var usingEmulator = false

    override init() {
        super.init()
        pathMonitor.start(queue: .main)
    }

    func currentUser() -> AuthUser? {
        Auth.auth().currentUser.map(Self.authUser)
    }

    func observeUser(onChange: @escaping (AuthUser?) -> Void) -> AuthSubscription {
        // Firebase calls it on the main thread: now, and on every sign-in and sign-out.
        let handle = Auth.auth().addStateDidChangeListener { _, user in
            onChange(user.map(Self.authUser))
        }
        return FirebaseAuthSubscription(handle: handle)
    }

    func refreshSession(completionHandler: @escaping (Error?) -> Void) {
        Task { @MainActor in
            if let user = Auth.auth().currentUser {
                do {
                    try await user.reload()
                } catch let error as NSError where Self.endsSession(error) {
                    // Deleted, disabled, or its sign-in revoked.
                    signOut { _ in }
                } catch {
                    // Offline or Firebase unreachable: keep the session.
                }
            }
            completionHandler(nil)
        }
    }

    /// Errors that mean the account can't be used any more.
    private static func endsSession(_ error: NSError) -> Bool {
        guard error.domain == AuthErrors.domain, let code = AuthErrorCode(rawValue: error.code) else { return false }
        return [.userNotFound, .userDisabled, .userTokenExpired, .invalidUserToken].contains(code)
    }

    func idToken(completionHandler: @escaping (String?, Error?) -> Void) {
        guard let user = Auth.auth().currentUser else {
            completionHandler(nil, nil)
            return
        }
        // Firebase refreshes the token when it's about to expire. Offline with
        // an expired token there's none: the server then answers 401.
        user.getIDToken { token, _ in completionHandler(token, nil) }
    }

    func signIn(provider: AuthProvider, completionHandler: @escaping (SignInResult?, Error?) -> Void) {
        Task { @MainActor in
            completionHandler(await signIn(provider), nil)
        }
    }

    var testAccounts: [TestAccount] {
        usingEmulator ? TestAccountKt.TEST_ACCOUNTS : []
    }

    func signInWithTestAccount(account: TestAccount, completionHandler: @escaping (SignInResult?, Error?) -> Void) {
        guard usingEmulator else {
            completionHandler(SignInResultFailed.shared, nil)
            return
        }
        Task { @MainActor in
            do {
                let result = try await Auth.auth().signIn(withEmail: account.email, password: account.password)
                completionHandler(SignInResultSignedIn(user: Self.authUser(result.user)), nil)
            } catch let error as NSError where error.domain == AuthErrors.domain
                && error.code == AuthErrorCode.networkError.rawValue {
                // Usually the emulator isn't running.
                completionHandler(SignInResultNoConnection.shared, nil)
            } catch {
                completionHandler(SignInResultFailed.shared, nil)
            }
        }
    }

    func signOut(completionHandler: @escaping (Error?) -> Void) {
        // Firebase only fails here if the keychain can't be written; the
        // shared screen shows the signed-out state either way.
        try? Auth.auth().signOut()
        GIDSignIn.sharedInstance.signOut()
        completionHandler(nil)
    }

    @MainActor
    private func signIn(_ provider: AuthProvider) async -> SignInResult {
        do {
            let credential = provider == AuthProvider.apple
                ? try await appleCredential()
                : try await googleCredential()
            let result = try await Auth.auth().signIn(with: credential)
            return SignInResultSignedIn(user: Self.authUser(result.user))
        } catch {
            return result(for: error)
        }
    }

    // MARK: Apple

    @MainActor
    private func appleCredential() async throws -> AuthCredential {
        let nonce = Self.randomNonce()
        let request = ASAuthorizationAppleIDProvider().createRequest()
        request.requestedScopes = [.fullName, .email]
        // Firebase checks the token against the nonce, so a stolen token can't be replayed.
        request.nonce = Self.sha256(nonce)

        let signIn = AppleSignIn()
        appleSignIn = signIn
        defer { appleSignIn = nil }
        let appleID = try await signIn.perform(request)

        guard let tokenData = appleID.identityToken,
              let idToken = String(data: tokenData, encoding: .utf8) else {
            throw SignInFailure.missingToken
        }
        // Apple shares the name only the first time; Firebase stores it then.
        return OAuthProvider.appleCredential(withIDToken: idToken, rawNonce: nonce, fullName: appleID.fullName)
    }

    // MARK: Google

    @MainActor
    private func googleCredential() async throws -> AuthCredential {
        guard let clientID = FirebaseApp.app()?.options.clientID,
              let presenter = Self.topViewController() else {
            throw SignInFailure.notConfigured
        }
        GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: clientID)
        let result = try await GIDSignIn.sharedInstance.signIn(withPresenting: presenter)
        guard let idToken = result.user.idToken?.tokenString else {
            throw SignInFailure.missingToken
        }
        return GoogleAuthProvider.credential(withIDToken: idToken, accessToken: result.user.accessToken.tokenString)
    }

    // MARK: Results

    private func result(for error: Error) -> SignInResult {
        let nsError = error as NSError
        // Offline, the sheets show their own error and report a cancel when
        // closed, so being offline wins over cancelling.
        if (nsError.domain == AuthErrorDomain && nsError.code == AuthErrorCode.networkError.rawValue)
            || pathMonitor.currentPath.status != .satisfied {
            return SignInResultNoConnection.shared
        }
        if (nsError.domain == ASAuthorizationError.errorDomain && nsError.code == ASAuthorizationError.canceled.rawValue)
            || (nsError.domain == kGIDSignInErrorDomain && nsError.code == GIDSignInError.canceled.rawValue) {
            return SignInResultCancelled.shared
        }
        return SignInResultFailed.shared
    }

    private static func authUser(_ user: User) -> AuthUser {
        let email = user.email ?? user.providerData.compactMap(\.email).first
        return AuthUser(id: user.uid, name: user.displayName.nonBlank, email: email.nonBlank)
    }

    // MARK: Helpers

    private enum SignInFailure: Error {
        case notConfigured
        case missingToken
    }

    private static func topViewController() -> UIViewController? {
        let window = UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .flatMap(\.windows)
            .first(where: \.isKeyWindow)
        var top = window?.rootViewController
        while let presented = top?.presentedViewController {
            top = presented
        }
        return top
    }

    private static func randomNonce(length: Int = 32) -> String {
        let charset = Array("0123456789ABCDEFGHIJKLMNOPQRSTUVXYZabcdefghijklmnopqrstuvwxyz-._")
        var generator = SystemRandomNumberGenerator()
        return String((0..<length).map { _ in charset.randomElement(using: &generator)! })
    }

    private static func sha256(_ input: String) -> String {
        SHA256.hash(data: Data(input.utf8)).map { String(format: "%02x", $0) }.joined()
    }
}

/// Runs one Sign in with Apple request and returns its credential.
@MainActor
private final class AppleSignIn: NSObject, ASAuthorizationControllerDelegate,
    ASAuthorizationControllerPresentationContextProviding {

    private var continuation: CheckedContinuation<ASAuthorizationAppleIDCredential, Error>?

    func perform(_ request: ASAuthorizationAppleIDRequest) async throws -> ASAuthorizationAppleIDCredential {
        try await withCheckedThrowingContinuation { continuation in
            self.continuation = continuation
            let controller = ASAuthorizationController(authorizationRequests: [request])
            controller.delegate = self
            controller.presentationContextProvider = self
            controller.performRequests()
        }
    }

    nonisolated func authorizationController(controller: ASAuthorizationController,
                                             didCompleteWithAuthorization authorization: ASAuthorization) {
        MainActor.assumeIsolated {
            if let credential = authorization.credential as? ASAuthorizationAppleIDCredential {
                continuation?.resume(returning: credential)
            } else {
                continuation?.resume(throwing: ASAuthorizationError(.unknown))
            }
            continuation = nil
        }
    }

    nonisolated func authorizationController(controller: ASAuthorizationController,
                                             didCompleteWithError error: Error) {
        MainActor.assumeIsolated {
            continuation?.resume(throwing: error)
            continuation = nil
        }
    }

    nonisolated func presentationAnchor(for controller: ASAuthorizationController) -> ASPresentationAnchor {
        MainActor.assumeIsolated {
            UIApplication.shared.connectedScenes
                .compactMap { $0 as? UIWindowScene }
                .flatMap(\.windows)
                .first(where: \.isKeyWindow) ?? ASPresentationAnchor()
        }
    }
}

private extension Optional where Wrapped == String {
    /// Nil for a missing, empty or blank string.
    var nonBlank: String? {
        guard let value = self?.trimmingCharacters(in: .whitespacesAndNewlines), !value.isEmpty else { return nil }
        return value
    }
}

/// Removes a Firebase auth state listener when the shared code stops observing.
private final class FirebaseAuthSubscription: NSObject, AuthSubscription {
    private var handle: AuthStateDidChangeListenerHandle?

    init(handle: AuthStateDidChangeListenerHandle) {
        self.handle = handle
    }

    func cancel() {
        if let handle { Auth.auth().removeStateDidChangeListener(handle) }
        handle = nil
    }
}
