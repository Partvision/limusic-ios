import AppIntents
import Foundation
#if !WIDGET_EXTENSION
import ComposeApp
#endif

struct PlaybackSnapshot: Codable, Equatable {
    static let kind = "LimusicPlayback"
    static let file: URL? = {
        guard let group = Bundle.main.object(forInfoDictionaryKey: "LimusicGroup") as? String else { return nil }
        return FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group)?
            .appendingPathComponent("playback.json")
    }()

    let title: String
    let artist: String
    let playing: Bool
    let image: Data?
    let queue: [String]
}

@available(iOS 17, *)
struct PlaybackIntent: AudioPlaybackIntent {
    static var title: LocalizedStringResource = "Control Limusic"
    static var isDiscoverable: Bool { false }

    @Parameter(title: "Action") var action: String

    init() {}
    init(_ action: String) { self.action = action }

    @MainActor
    func perform() async throws -> some IntentResult {
        // AudioPlaybackIntent runs in the app process. Only the app links Kotlin.
        #if !WIDGET_EXTENSION
        PlaybackHost.prepare()
        try await WidgetBridgeKt.widgetAction(action: action)
        #endif
        return .result()
    }
}
