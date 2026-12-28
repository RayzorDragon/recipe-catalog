import FirebaseCore
import GoogleSignIn
import SwiftUI

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    /// One of each for the app's lifetime; the shared app keeps the first it gets.
    private let authService: FirebaseAuthService
    private let push: FirebasePushNotifications

    init() {
        // Reads GoogleService-Info.plist (git-ignored; see docs/sign-in-setup.md).
        FirebaseApp.configure()
        authService = FirebaseAuthService()
        push = FirebasePushNotifications()
        AppDelegate.push = push
        #if DEBUG
        authService.useAuthEmulatorIfAsked()
        #endif
    }

    var body: some Scene {
        WindowGroup {
            ContentView(authService: authService, push: push)
                // Google's sign-in sheet returns through the app's URL scheme.
                .onOpenURL { url in GIDSignIn.sharedInstance.handle(url) }
        }
    }
}
