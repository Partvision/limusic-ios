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
        // Must run before Kotlin builds the playback backend: the equalizer renderer is installed
        // once, and every AVPlayerItem the player creates afterwards asks for its curve.
        NativeAudioEffectsKt.installNativeEqualizer(renderer: NativeEqualizerHost.shared)
        return MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
