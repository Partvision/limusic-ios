import SwiftUI
import UIKit
import ComposeApp

@main
struct LimusicApp: App {
    var body: some Scene {
        WindowGroup {
            ComposeRoot()
                .ignoresSafeArea(.all)
                // limusic:// links (Discord sign-in redirect, shared tracks, room invites) reach the
                // Kotlin router through MainViewControllerKt, which stores them until Compose is up.
                .onOpenURL { url in
                    MainViewControllerKt.handleOpenUrl(url: url.absoluteString)
                }
        }
    }
}

/// Hosts the shared Compose UI; `MainViewControllerKt` is the Kotlin file's generated class.
struct ComposeRoot: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
