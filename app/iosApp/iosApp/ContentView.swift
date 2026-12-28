import UIKit
import SwiftUI
import Shared

struct ComposeView: UIViewControllerRepresentable {
    let authService: AuthService
    let push: PushNotifications

    func makeUIViewController(context: Self.Context) -> UIViewController {
        MainViewControllerKt.MainViewController(authService: authService, push: push)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Self.Context) {}
}

struct ContentView: View {
    let authService: AuthService
    let push: PushNotifications

    var body: some View {
        ComposeView(authService: authService, push: push)
            .ignoresSafeArea()
    }
}
