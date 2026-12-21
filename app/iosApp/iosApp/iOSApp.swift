import FirebaseCore
import GoogleSignIn
import SwiftUI

@main
struct iOSApp: App {
    /// One for the app's lifetime; the shared app keeps the first one it gets.
    private let authService: FirebaseAuthService

    init() {
        // Reads GoogleService-Info.plist (git-ignored; see docs/sign-in-setup.md).
        FirebaseApp.configure()
        authService = FirebaseAuthService()
        #if DEBUG
        authService.useAuthEmulatorIfAsked()
        #endif
    }

    var body: some Scene {
        WindowGroup {
            ContentView(authService: authService)
                // Google's sign-in sheet returns through the app's URL scheme.
                .onOpenURL { url in GIDSignIn.sharedInstance.handle(url) }
        }
    }
}
