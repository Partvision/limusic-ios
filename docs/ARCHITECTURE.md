# Architecture

This page is for contributors. It maps the code, follows one song from the queue to the lock
screen, and lists the rules the port is built on. `IOS-PORT.md` (French) keeps the history of the
port and the CI failures that shaped the build; the README covers the user-facing picture.

## What this project is

Limusic for iOS is the iPhone/iPad port of [Limusic for Android](https://github.com/SimoHypers/limusic-android).
It is a native Kotlin Multiplatform + Compose Multiplatform app: the shared modules are the
Android app's, and the iOS source sets replace every platform service with an `actual`. There is
no backend: the app talks to YouTube's internal API, resolves signed audio URLs on the device and
plays them with `AVPlayer`.

## Modules

| Module | Role |
| --- | --- |
| `core/common` | Small shared utilities: app identity, config, logging, i18n helpers, download twin types |
| `core/domain` | Models, repository contracts and the playback handler interface. No platform code |
| `core/data` | The data layer on KMP: Room, Ktor, stream resolving, repositories, `AvPlayerMediaPlayer` (iosMain) and the Media3-backed player (androidMain) |
| `core/media/media3`, `media3-ui` | Android playback service and UI extensions. Kept compiling for Android |
| `core/service/ktorExt`, `lyricsService`, `autoEqService` | Shared services: Ktor helpers, lyrics, equalizer presets |
| `lastfm`, `discord`, `listenTogether`, `kotlinYtmusicScraper` | Integrations and the YouTube Music scraper |
| `composeApp` | The app: `commonMain` holds the whole UI and navigation; `iosMain` has the `actual`s; `androidMain` still builds the Android app |
| `iosApp` | XcodeGen shell: a SwiftUI `App` hosting `ComposeUIViewController`, the Info.plist, icons and the URL scheme |
| `androidApp` | Android entry point (activity, workers, notifications). Not the target of this repo |

## Source sets and `actual`s

Everything that can be shared lives in `commonMain`. A platform service is declared with
`expect` in `commonMain` and implemented per platform:

- `composeApp/src/iosMain` — AVFoundation, UIKit, Photos/Share sheets, Keychain-adjacent storage,
  deep links, `PlatformCapabilities`, `AppUpdate`.
- `composeApp/src/androidMain` — the Android equivalents. The Android app must keep compiling.
- `core/data/src/iosMain` — `AvPlayerMediaPlayer`, the iOS media service handler, the download
  handler stub, platform player helpers.

Rules of thumb:

- Never call a `java.*`, `android.*` or Apple-only API from `commonMain`.
- Two related calls (start/stop, register/unregister) belong in the same `actual` so their
  lifetimes can't drift apart.
- If a shared interface has no iOS implementation yet, add a small `actual` that refuses cleanly
  (like `IosDownloadHandler`) instead of leaving the Koin graph broken.

## Startup

1. `iosApp/Limusic/LimusicApp.swift` creates `MainViewControllerKt.MainViewController()`.
2. `MainViewController.startLimusic()` writes a step to `boot.log` before each phase, enables file
   logging, configures Last.fm, starts Koin (`AppIdentity`, all modules, the view-model module),
   installs the Coil image loader and starts `NowPlayingBridge`. A failure renders an error screen
   with the stack trace instead of a blank window.
3. A `limusic://` URL that launched the app is held in `pendingUrl` until Koin is up, then turned
   into the same `GenericIntent` the Android activity builds.
4. `BootContent` logs `first composition` and calls `App()`. The iOS smoke workflow greps for that
   line to prove the UI really started, not just that the process did.

Logs live in the app's Documents folder (`Limusic/logs`): `app.log` is the cleaned logger output,
`boot.log` the startup trace, `error.log` crashes and caught failures.

## Playback, end to end

1. **Queue.** `SharedViewModel` keeps platform-neutral `GenericMediaItem`s; every item carries a
   `videoId` and an optional `mediaId` for library rows.
2. **Resolve.** `MediaServiceHandlerImpl` (commonMain) asks the stream repository for a playable
   URL. On iOS the resolver asks for AAC/MP4 renditions (`playsWebmOpus = false`) because AVPlayer
   cannot demux WebM/Opus. Signed URLs expire, so the player resolves a fresh one just before
   loading and keeps a format row cached until it goes stale.
3. **Play.** `AvPlayerMediaPlayer` wraps `AVPlayer` + `AVAudioSession`, exposes position, duration,
   buffered position and play/pause/seek, and reports through the shared `MediaPlayer` contract.
   It pre-resolves the next two queue entries so a skip does not wait on the network.
4. **Recover.** AVPlayer sometimes stops with the item still `READY` and the clock frozen, or gives
   up with `AVPlayerItemFailedToPlayToEndTime`. After six stalled seconds, or on that
   notification, the player invalidates the format row, resolves a fresh URL and resumes at the
   same second (three attempts), then reports an error so the queue can move on. Every state change
   is logged with its position.
5. **Lock screen.** `NowPlayingBridge` (composeApp/iosMain) feeds `MPNowPlayingInfoCenter` and
   handles `MPRemoteCommandCenter` commands, interruptions, route changes and lifecycle warnings.
   It extrapolates the position between updates and refreshes it when the app resigns active.

## Capabilities

`PlatformCapabilities` is an `expect object` of booleans (`downloads`, `equalizer`, `crossfade`,
`volumeNormalization`, `storageStats`, `backupRestore`, `systemEqualizer`). Android returns true,
iOS false. The UI reads it to hide settings rows, buttons and whole sections, and the Settings
section summaries are built from it (`SettingsSection.hintText()`), so iOS never advertises a
feature it cannot run. Add a flag when you add an Android-only feature, and make the iOS `actual`
refuse cleanly.

## Updates

`Updater` checks the GitHub releases API: `SimoHypers/limusic-android` on Android,
`exlgame/limusic-ios` on iOS. On Android it downloads the APK matching `preferredAbi()`, verifies
its SHA-256 and hands it to the package installer. On iOS it matches the release's `.ipa` asset and
offers the release page: the app cannot replace its own binary, so the update is a new IPA through
Sideloadly/AltStore. The same repository feeds **What's new**, so the notes match the build.

## Networking and YouTube

Ktor with the Darwin engine on iOS and CIO on Android. The scraper uses InnerTube identities, a
QuickJS signature/`n` solver and WebView-based BotGuard tokens where the web client needs them.
BotGuard PO tokens and HLS live streams are still stubbed on iOS; they return nothing rather than
crashing.

## CI

| Workflow | Runner | What it proves |
| --- | --- | --- |
| `ios-foundation.yml` | macOS arm64 | Every shared module compiles for the Apple targets (klibs, no device link) |
| `ios-smoke.yml` | macOS arm64 | The Debug app builds for the Simulator, launches, reaches `startup done` and composes; uploads logs and crash reports |
| `ios-ipa.yml` | macOS Intel (14 GB) | The Release framework links (lean link, ~80 min), Xcode builds the app and the unsigned IPA is packaged |

All three are dispatch-only. `ios-smoke` also runs on a PR labelled `ci:smoke`, which is how a
maintainer opts a fork PR into the simulator run. There is no automatic run on every push: the
macOS minutes are the scarce resource.

Releasing: bump `MARKETING_VERSION` in `iosApp/project.yml`, dispatch `ios-ipa` with
`configuration=Release`, inspect the IPA, tag `vX.Y.Z` and attach the IPA plus its SHA-256 to the
GitHub release. The tag and the app version must match; **What's new** and the update prompt read
the release list.

## Adding a feature: checklist

1. Open or pick an issue; agree on the scope.
2. Shared code in `commonMain`, platform code behind an `expect`/`actual`.
3. If the feature is Android-only for now, add a `PlatformCapabilities` flag and hide the UI.
4. New strings in `composeResources/values/strings.xml`, read with `stringResource`.
5. Tests for the pure logic; a Simulator run for anything that touches startup or playback.
6. Fill the PR template with the device, the build configuration and what you tried.
