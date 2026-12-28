import FirebaseMessaging
import Shared
import UIKit
import UserNotifications

/// `PushNotifications` for iOS (RC-41; ADR 1, tier 1): Apple's APNs gives the
/// app a token, Firebase Cloud Messaging turns it into the one the server
/// sends to. Created once in `iOSApp`, before the app finishes launching, so
/// it hears about the notification that started the app.
final class FirebasePushNotifications: NSObject, PushNotifications {

    let recipeToOpen = RecipeToOpen()

    /// Waiting for Apple's token, which `AppDelegate` passes on.
    private var waiting: [CheckedContinuation<Bool, Never>] = []

    override init() {
        super.init()
        UNUserNotificationCenter.current().delegate = self
    }

    func allowed(completionHandler: @escaping (KotlinBoolean?, Error?) -> Void) {
        UNUserNotificationCenter.current().getNotificationSettings { settings in
            let allowed = [.authorized, .provisional, .ephemeral].contains(settings.authorizationStatus)
            DispatchQueue.main.async { completionHandler(KotlinBoolean(bool: allowed), nil) }
        }
    }

    func requestPermission(completionHandler: @escaping (Error?) -> Void) {
        // iOS asks only the first time; after that it answers at once.
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound]) { _, _ in
            DispatchQueue.main.async { completionHandler(nil) }
        }
    }

    func token(completionHandler: @escaping (String?, Error?) -> Void) {
        Task { @MainActor in
            guard await hasAppleToken() else {
                completionHandler(nil, nil)
                return
            }
            // Fails offline, and in a build with the placeholder Firebase config.
            completionHandler(try? await Messaging.messaging().token(), nil)
        }
    }

    func openPhoneSettings() {
        guard let url = URL(string: UIApplication.openNotificationSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }

    // MARK: Apple's token

    /// Asks Apple for this phone's token unless there is one. Gives up after 15 s: offline, iOS may never answer.
    @MainActor
    private func hasAppleToken() async -> Bool {
        if Messaging.messaging().apnsToken != nil { return true }
        return await withCheckedContinuation { continuation in
            waiting.append(continuation)
            UIApplication.shared.registerForRemoteNotifications()
            DispatchQueue.main.asyncAfter(deadline: .now() + 15) { [weak self] in self?.finishWaiting(false) }
        }
    }

    /// Call on the main thread, with nil when Apple gave none.
    func receivedAppleToken(_ token: Data?) {
        if let token { Messaging.messaging().apnsToken = token }
        finishWaiting(token != nil)
    }

    private func finishWaiting(_ hasToken: Bool) {
        let done = waiting
        waiting = []
        done.forEach { $0.resume(returning: hasToken) }
    }
}

extension FirebasePushNotifications: UNUserNotificationCenterDelegate {
    /// Shows notifications while the app is open too.
    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification,
                                withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void) {
        completionHandler([.banner, .list, .sound])
    }

    /// A tapped notification: opens the recipe the server put in it.
    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse,
                                withCompletionHandler completionHandler: @escaping () -> Void) {
        let recipeId = response.notification.request.content.userInfo["recipeId"] as? String
        DispatchQueue.main.async { [self] in
            if let recipeId, !recipeId.isEmpty { recipeToOpen.open(id: recipeId) }
            completionHandler()
        }
    }
}

/// Only here because iOS gives Apple's push token to nothing but the app delegate.
final class AppDelegate: NSObject, UIApplicationDelegate {
    /// Set by `iOSApp` before the app finishes launching.
    static var push: FirebasePushNotifications?

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        Self.push?.receivedAppleToken(deviceToken)
    }

    func application(_ application: UIApplication, didFailToRegisterForRemoteNotificationsWithError error: Error) {
        Self.push?.receivedAppleToken(nil)
    }
}
