import ComposeApp
import UIKit
import WidgetKit

final class PlaybackHost: NSObject, WidgetSink {
    private static let setup: Void = {
        NativeAudioEffectsKt.installNativeEqualizer(renderer: NativeEqualizerHost.shared)
        WidgetBridgeKt.installWidget(sink: PlaybackHost())
        MainViewControllerKt.preparePlayback()
    }()

    static func prepare() { _ = setup }

    private var last: PlaybackSnapshot?
    private weak var source: UIImage?

    func clear() {
        guard let file = PlaybackSnapshot.file, FileManager.default.fileExists(atPath: file.path) else { return }
        last = nil
        source = nil
        try? FileManager.default.removeItem(at: file)
        WidgetCenter.shared.reloadTimelines(ofKind: PlaybackSnapshot.kind)
    }

    func update(title: String, artist: String, playing: Bool, cover: UIImage?, upcoming: String) {
        guard let file = PlaybackSnapshot.file else { return }
        var image = last?.image
        if cover == nil {
            image = nil
        } else if let cover, source !== cover {
            let format = UIGraphicsImageRendererFormat()
            format.scale = 1
            let size = CGSize(width: 300, height: 300)
            image = UIGraphicsImageRenderer(size: size, format: format).jpegData(withCompressionQuality: 0.82) { _ in
                let scale = max(size.width / cover.size.width, size.height / cover.size.height)
                let w = cover.size.width * scale, h = cover.size.height * scale
                cover.draw(in: CGRect(x: (size.width - w) / 2, y: (size.height - h) / 2, width: w, height: h))
            }
        }
        let state = PlaybackSnapshot(title: title, artist: artist, playing: playing, image: image,
                                     queue: upcoming.split(separator: "\n").prefix(3).map(String.init))
        guard last != state else { return }
        do {
            try JSONEncoder().encode(state).write(to: file, options: .atomic)
            last = state
            source = cover
            WidgetCenter.shared.reloadTimelines(ofKind: PlaybackSnapshot.kind)
        } catch {
            NSLog("Widget snapshot write failed: %@", error.localizedDescription)
        }
    }
}
