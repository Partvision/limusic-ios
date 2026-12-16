import SwiftUI
import WidgetKit
import UIKit

struct Entry: TimelineEntry {
    let date = Date()
    let song: PlaybackSnapshot?
}

struct Provider: TimelineProvider {
    func placeholder(in context: Context) -> Entry {
        Entry(song: PlaybackSnapshot(title: "Night Drive", artist: "Limusic", playing: true,
                                     image: nil, queue: ["Daybreak", "Signals", "Afterglow"]))
    }

    func getSnapshot(in context: Context, completion: @escaping (Entry) -> Void) {
        completion(context.isPreview ? placeholder(in: context) : current())
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<Entry>) -> Void) {
        completion(Timeline(entries: [current()], policy: .never))
    }

    private func current() -> Entry {
        guard let file = PlaybackSnapshot.file, let data = try? Data(contentsOf: file) else {
            return Entry(song: nil)
        }
        return Entry(song: try? JSONDecoder().decode(PlaybackSnapshot.self, from: data))
    }
}

struct PlayerView: View {
    @Environment(\.widgetFamily) private var family
    let entry: Entry
    private let accent = Color(red: 1, green: 0.4, blue: 0.49)
    private var small: Bool { family == .systemSmall }

    private var backdrop: some View {
        LinearGradient(colors: [Color(red: 0.31, green: 0.05, blue: 0.13),
                                Color(red: 0.07, green: 0.06, blue: 0.09)],
                       startPoint: .topLeading, endPoint: .bottomTrailing)
    }

    var body: some View {
        if #available(iOS 17, *) {
            content.containerBackground(for: .widget) { backdrop }
        } else if family == .accessoryRectangular {
            content
        } else {
            content.padding(14).background(backdrop)
        }
    }

    @ViewBuilder private var content: some View {
        if family == .accessoryRectangular {
            HStack {
                Image(systemName: "waveform").widgetAccentable()
                labels
                if let song = entry.song { toggle(song) }
            }
        } else {
            VStack(alignment: .leading, spacing: 6) {
                if small {
                    HStack {
                        cover(48)
                        Spacer()
                        if let song = entry.song { toggle(song) }
                    }
                    Spacer(minLength: 0)
                    labels
                } else {
                    HStack(spacing: 14) {
                        cover(96)
                        VStack(alignment: .leading, spacing: 6) {
                            labels
                            if let song = entry.song {
                                HStack(spacing: 6) {
                                    control("previous", "backward.fill", "Previous")
                                    toggle(song)
                                    control("next", "forward.fill", "Next")
                                }
                            }
                        }
                    }
                    if family == .systemLarge {
                        Divider().overlay(.white.opacity(0.25)).padding(.vertical, 8)
                        Text("UP NEXT").font(.caption.bold()).tracking(1.5).foregroundStyle(accent)
                        let queue = entry.song?.queue ?? []
                        if queue.isEmpty {
                            Text("Queue is empty").foregroundStyle(.secondary)
                        }
                        ForEach(queue.indices, id: \.self) { index in
                            HStack(spacing: 12) {
                                Text("\(index + 1)").font(.caption.monospacedDigit()).foregroundStyle(accent)
                                Text(queue[index]).font(.subheadline).lineLimit(1)
                            }.padding(.vertical, 4)
                        }
                        Spacer(minLength: 0)
                    }
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
            .foregroundStyle(.white)
        }
    }

    private var labels: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(entry.song?.title ?? "Limusic").font(.headline)
            Text(entry.song?.artist ?? (PlaybackSnapshot.file == nil ? "Shared storage unavailable" : "Open to play music"))
                .font(.caption).foregroundStyle(.secondary)
        }
        .lineLimit(1)
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func cover(_ size: CGFloat) -> some View {
        ZStack {
            if let data = entry.song?.image, let image = UIImage(data: data) {
                Image(uiImage: image).resizable().scaledToFill()
            } else {
                accent.opacity(0.2)
                Image(systemName: "music.note").font(.title2).foregroundStyle(accent)
            }
        }.frame(width: size, height: size).clipShape(RoundedRectangle(cornerRadius: 12))
    }

    private func toggle(_ song: PlaybackSnapshot) -> some View {
        control("toggle", song.playing ? "pause.fill" : "play.fill", song.playing ? "Pause" : "Play")
    }

    @ViewBuilder private func control(_ action: String, _ symbol: String, _ label: String) -> some View {
        if #available(iOS 17, *) {
            Button(intent: PlaybackIntent(action)) {
                Image(systemName: symbol).font(.body.bold())
                    .frame(width: 40, height: 40)
                    .background(action == "toggle" ? accent : .clear, in: Circle())
            }.buttonStyle(.plain).accessibilityLabel(Text(label))
        }
    }
}

@main
struct LimusicWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: PlaybackSnapshot.kind, provider: Provider()) { entry in
            PlayerView(entry: entry)
        }
        .configurationDisplayName("Limusic")
        .description("See what’s playing and what’s next.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge, .accessoryRectangular])
    }
}
