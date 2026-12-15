<div align="center">

<img src="./assets/banner.webp" alt="Limusic Banner" width="100%">

# Limusic for iOS

**A native iOS YouTube Music client. Kotlin Multiplatform + Compose Multiplatform, ad-free.**

<p align="center">
  <a href="https://github.com/exlgame/limusic-ios/releases/latest"><img alt="GitHub Release" src="https://img.shields.io/github/v/release/exlgame/limusic-ios?display_name=release&style=for-the-badge&color=a10935"></a>
  <img alt="License" src="https://img.shields.io/github/license/exlgame/limusic-ios?style=for-the-badge&color=1881cc">
  <img alt="iOS 16.0+" src="https://img.shields.io/badge/iOS_16.0+-000000?style=for-the-badge&logo=apple&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white">
  <img alt="Compose Multiplatform" src="https://img.shields.io/badge/Compose_Multiplatform-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white">
</p>

**Limusic for iOS** is the iPhone and iPad side of [Limusic](https://github.com/SimoHypers/limusic),
built from the code of [Limusic for Android](https://github.com/SimoHypers/limusic-android).
It talks directly to YouTube's internal API — no backend server, no ads in the audio — and plays
through AVPlayer. It is an **unofficial, experimental port**: the shared Kotlin code is the
Android app's, the Android-only layers were replaced with iOS equivalents.

</div>

---

> **Status: v0.2.0, early preview.** The app runs, signs in to YouTube Music, browses, searches,
> plays audio in the background and drives the lock screen, Control Center and headset buttons.
> Several Android features are stubbed out on purpose (see the table below); this is a real port,
> not a mock-up, but treat it as a daily driver you can lose on a bad day.

---

## Features

**What works today**

- **Ad-free playback** from YouTube's own streams, with the app open, in the background, or with
  the screen locked
- **Lock screen, Control Center, AirPods and headset controls**: title, artist, album, artwork,
  queue position, play/pause, next/previous, 15-second skips, scrubbing, and correct behaviour on
  calls and Siri interruptions or when headphones are unplugged
- **Search & browse**: songs, albums, artists, playlists and the YouTube Music home feed
- **Sign in** with your YouTube Music account, several accounts at once with switching between them
- **Your library**: likes, follows and saved playlists on your account; playlists, albums, artists
  and songs in the usual tabs; unsigned, everything stays on the phone
- **Queue** with radio and autoplay, shuffle that sticks, repeat
- **Synced lyrics** with the provider picker and timing nudge; word-by-word sources where available,
  and romanization of twelve languages, Japanese included
- **Three player styles** (Classic, Material 3 Expressive, Immersive) with animated covers
- **Themes and colour**: cover-tinted colours, Catppuccin, AMOLED, Neon, custom accent, fonts,
  corner roundness, light and dark
- **Last.fm scrobbling** with live preview and title-cleaning rules
- **Ten-band equalizer** with the stored AutoEq presets, preamp and a curve that follows the slider
  while the track plays
- **AirPlay, Bluetooth and speaker routing** from the player's output sheet, through Apple's route picker
- **Playback speed**, sleep timer with fade-out, seek and volume from the system UI
- **Offline downloads**: songs, albums, playlists and the liked-songs library saved as AAC files
  in the app's own folder and played from disk with no network
- **Listen Together** rooms and **Play Anywhere** device linking, shared with the desktop app

**Shipped but iOS-limited**

| Area | What to expect on iOS |
|---|---|
| **Downloads** | Audio-only, in AAC inside the app's Documents folder (no folder picker). Downloads run while the app is open: iOS suspends them in the background, and an interrupted one starts over. Each file carries a `<bytes>\|<sha256>` receipt, checked at launch, so a truncated or replaced file is dropped instead of played. The library stops at 4 GB and always leaves 512 MB free. The Wi-Fi-only switch is hidden |
| **Crossfade, loudness normalization** | Android does these inside ExoPlayer; AVPlayer has no audio graph to hook into, so the settings are hidden. Planned on top of `AVAudioEngine`. The equalizer is implemented, on an `MTAudioProcessingTap` |
| **Chromecast** | Google Cast is not implemented. The player's output sheet shows Apple's own route picker instead, which hands the existing session to AirPlay, Bluetooth or the speaker |
| **QR scanning** (joining a Listen Together room) | The camera sheet says the scanner is not available; type the room code instead |
| **Backup / restore, storage stats** | The archive and the storage numbers are Android file formats; the settings are hidden rather than writing a broken backup |
| **Discord Rich Presence** | The OAuth redirect now returns to the app through its `limusic://` handler; the presence gateway itself is untested on iOS |
| **Music videos, picture in picture** | Video renders in the player, but there is no PiP or background video yet |
| **Widget, CarPlay, Siri shortcuts** | Not yet |
| **In-app updates** | Impossible on iOS by design: a new build means a new IPA |

The interface, the translations, the themes and the icons come from the Android app and are shared
verbatim. A capability set in `PlatformCapabilities` now decides what is offered, so the iPhone UI
no longer shows Android-only entries that would refuse every tap.

---

## Install

There is no App Store build. Every release is an **unsigned IPA**, ready to sideload.

1. Download `Limusic-unsigned.ipa` from the [latest release](https://github.com/exlgame/limusic-ios/releases/latest).
2. On a Windows or Mac computer, use [Sideloadly](https://sideloadly.io) (or
   [AltStore](https://altstore.io)): plug the iPhone in, drop the IPA, sign in with your Apple ID.
3. Open the app on the phone. The first launch asks iOS to trust the developer: approve it in
   **Settings → General → VPN & Device Management**.

With a free Apple ID the app is valid for **7 days** and you can keep **3 apps** signed at once;
re-sideload to renew. A paid Apple Developer account ($99/year) gives a year and TestFlight.

Requires **iOS 16.0 or newer**, arm64. The app keeps its database and logs in its own Documents
folder, which is visible in the Files app (`Limusic/logs` holds the app log and the boot trace).

Since **v0.1.1** the IPA is a **Release** build (~30 MB IPA, ~113 MB installed), linked on CI with
the lean whole-program options (devirtualization and static-initializer phases disabled, see
`IOS-PORT.md` for the details). v0.1.0 was a Debug build (~44 MB IPA) while the Release link was
still being solved; the app code is the same.
---

## Roadmap

**v0.1 — first public preview**
- [x] Shared Kotlin core compiled for iOS (Room, Ktor/Darwin, QuickJS signature solver)
- [x] Compose Multiplatform UI with iOS `actual`s for platform services
- [x] AVPlayer backend with YouTube stream resolution, AAC/MP4 renditions and seek handling
- [x] Now Playing panel, remote commands, audio interruptions and route changes
- [x] Unsigned IPA pipeline on GitHub Actions, reproducible from a clean checkout
- [x] Android-only settings hidden behind a capability set; version and release notes read from
      this repository, not the Android one
- [x] `limusic://` deep links (Discord sign-in redirect, shared tracks, room invites, shortcuts)
- [x] The next two queue entries resolved while the current song plays, so skipping does not wait
      on YouTube's API

**v0.1.1 — playback that survives a dropped stream**
- [x] Release build on CI with the lean whole-program link (v0.1.0 was Debug: ~44 MB IPA;
      v0.1.1 is ~30 MB and starts faster)
- [x] A track that stalls or dies mid-play is reloaded at the same second from a freshly signed
      URL, up to three times, instead of stopping without a word
- [x] The app log now says why playback stopped: every time-control change with its position,
      AVFoundation's failed-to-play-to-end notification, audio interruptions, route changes, and
      background/memory-warning breadcrumbs
- [x] **Report a bug** and **Suggest a feature** open this repository's forms, not the Android one
- [x] Playback and Data summaries no longer advertise the equalizer, crossfade, downloads or
      backup rows this build hides

**v0.1.2 — an update you can actually see**
- [x] When a newer release exists, the app says so on open and offers the IPA's download page
      (Settings → About → Check for updates works on iOS too)
- [x] A track keeps its real length: AVFoundation read the fragmented googlevideo AAC as twice as
      long, so the bar put "half" at the end of the audio and the clock ran on in silence
- [x] A stall is detected on our own clock, not only through AVPlayer's notifications, and the
      track is reloaded at the same second from a freshly signed URL

**v0.2 — downloads, routing and a proper equalizer**
- [x] Download tracks for offline playback: the AAC stream the player already uses, written to
      `Documents/downloads/<videoId>.m4a` (`IosDownloadHandler`), played from disk by
      `AvPlayerMediaPlayer`; progress and pause come from the existing library header, and the
      library pass keeps the liked songs downloaded. Foreground only for now: iOS suspends the
      transfer when the app leaves, and an interrupted file starts over
- [x] Every finished download gets a `<bytes>|<sha256>` receipt checked at launch; a truncated or
      replaced file is dropped instead of played, and a file without a receipt is adopted. The
      library stops at 4 GB, one track at 512 MB, and 512 MB always stay free on disk
- [x] Ten-band equalizer with the stored AutoEq presets, preamp and a curve that follows the
      slider: a portable C DSP on an `MTAudioProcessingTap`, re-attached to every `AVPlayerItem`
- [x] AirPlay, Bluetooth and speaker routing from the player's output sheet, through Apple's route
      picker
- [x] Japanese lyrics romanized through `CFStringTokenizer` (contextual readings, not a table),
      with the all-Han line rule and the Hepburn fixes shared with Android
- [x] A smoke test in CI that launches the app in the Simulator and checks it composed
- [x] `OSLog` diagnostics and crash reports

**v0.3 — native features**
- [ ] Crossfade and loudness normalization through `AVAudioEngine`
- [ ] Picture in picture and background video
- [ ] Widget (WidgetKit), Siri/Shortcuts intents, CarPlay
- [ ] Keychain for cookies and tokens, privacy manifest

**Later**
- [ ] App Store distribution, TestFlight, iPad layout review
- [ ] BotGuard PO tokens in `WKWebView` and HLS live streams (both currently return nothing)

---

## Community

Limusic for iOS is meant to grow with the people using it, not stay a one-person project.

- [CONTRIBUTING.md](CONTRIBUTING.md) — how to build, test, and open a pull request; the house rules
  for this port.
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — the module map and one song's trip from the queue
  to the lock screen.
- [Good first issues](https://github.com/exlgame/limusic-ios/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22)
  and [help wanted](https://github.com/exlgame/limusic-ios/issues?q=is%3Aissue+is%3Aopen+label%3A%22help+wanted%22)
  are the easiest ways in.
- [Code of Conduct](CODE_OF_CONDUCT.md) and the [security policy](SECURITY.md).
- Bug reports and ideas go through the issue forms; [Discord](https://discord.gg/jWWydPV3FF) is
  for questions and music talk.
- No Mac? Open a PR and ask for the `ci:smoke` label: the Simulator build and the startup logs run
  on GitHub Actions, so you can contribute from Linux or Windows.

---

## How it works

- **One codebase, two platforms.** The UI, the YouTube client, the library, lyrics, Last.fm,
  Listen Together and the playback state machine live in `commonMain`. Android binds them to
  Media3; iOS binds them to AVPlayer.
- **YouTube on the phone.** Streams are resolved the way the Android app does it: InnerTube
  identities, a signature/`n` solver running in QuickJS, and BotGuard PO tokens where the web
  client needs them. Nothing goes through a third-party server.
- **iOS substitutes**, in `*iosMain` source sets: `AVPlayer` + `AVAudioSession` for playback,
  `MPNowPlayingInfoCenter`/`MPRemoteCommandCenter` for the lock screen, NSURLSession/Ktor Darwin
  for networking, `IosDownloadHandler` + `URLSession`-backed Ktor for offline files, Room's KMP
  driver for storage, Coil with the Ktor fetcher for artwork.
- **The queue stays platform-neutral.** Items carry a `videoId`; the iOS player resolves it to a
  signed URL just before loading, prefers AAC in MP4 (AVPlayer has no WebM demuxer) and reuses a
  cached format row until it expires. A downloaded track short-circuits that lookup: the file on
  disk always wins, even when its format row has expired.

Repository layout for the iOS side:

```
composeApp/            Compose Multiplatform app (commonMain + iosMain actuals)
core/data/             KMP data layer, AvPlayerMediaPlayer, Room, downloads
core/domain/           models, repositories, the playback handler contract
core/common/           shared utilities (config, logging, i18n helpers)
iosApp/                XcodeGen shell: SwiftUI host + ComposeUIViewController
.github/workflows/     ios-foundation (compile gate), ios-ipa (unsigned IPA)
dist/                  last locally kept IPA
```

---

## Build from source

Requirements: **macOS with Xcode 16 or newer**, JDK 21, the Android SDK (Gradle configures the
Android modules even for an iOS build), and [XcodeGen](https://github.com/yonaskolb/XcodeGen).

```bash
# 1. Compile check for both Apple targets (no Xcode needed beyond the SDK)
./gradlew :composeApp:compileKotlinIosArm64

# 2. Generate the Xcode project and build an unsigned app
(cd iosApp && xcodegen generate)
xcodebuild -project iosApp/Limusic.xcodeproj -scheme Limusic \
  -configuration Debug -sdk iphoneos -destination 'generic/platform=iOS' \
  -derivedDataPath build CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO build

# 3. Package it as an IPA
mkdir -p Payload && cp -R build/Build/Products/Debug-iphoneos/Limusic.app Payload/
zip -qry Limusic-unsigned.ipa Payload
```

`ios-foundation` and `ios-ipa` run on a macOS GitHub runner and can be triggered by hand from the
Actions tab. `ios-ipa` accepts `Debug` (default, fast) or `Release` (the published build: lean
whole-program link, ~80 minutes, job timeout 150 minutes). The `Debug` commands above are the
quick local loop; the Release build is best left to CI.

Last.fm needs your own API credentials and they are not in the repo. Add them to
`local.properties` — everything else builds and runs without them:

```
LASTFM_API_KEY=your_key
LASTFM_SECRET=your_secret
```

---

## Diagnostics

If the app fails to launch, open **Files → On My iPhone → Limusic → logs**:

- `boot.log` — one line per startup step, written synchronously, so a crash still names the last
  step it reached
- `app.log` — the normal log (player errors, stream resolution, network failures)
- `crash.log` — the last uncaught Kotlin or Objective-C exception; it is folded into `app.log` at
  the next launch, then removed

Attach them to a bug report. The app also copies a ready-made report to the clipboard from
**Settings → About → Report a bug**.

The same lines also go to Apple's unified log, under the `com.simohypers.limusic` subsystem and
one category per area (`boot`, `player`, `network`, `ui`). On a Mac, connect the iPhone and run:

```bash
log stream --predicate 'subsystem == "com.simohypers.limusic"' --level debug
```

Or open **Console.app**, select the phone, and filter on that subsystem. Signed URLs, cookies and
tokens are stripped from these public entries; `app.log` keeps them and is the one to attach. On
Windows or Linux, `idevicesyslog` from libimobiledevice reads the same stream. Signal-level crashes
(segfault, watchdog kill, out of memory) do not run the exception hooks: `boot.log` is the trail
there.

---

## Credits

- [Limusic for Android](https://github.com/SimoHypers/limusic-android) and
  [Limusic](https://github.com/SimoHypers/limusic) by SimoHypers — the app this is a port of, and
  the source of nearly all of its code
- [SimpMusic](https://github.com/maxrave-dev/SimpMusic) by maxrave-dev and its contributors — the
  project Limusic for Android grew from
- [NewPipe](https://github.com/TeamNewPipe/NewPipe) — the PoToken minter, ported into the app

Limusic for iOS is distributed under the **GPL-3.0**, like its upstream. If you fork it or ship a
modified build, keep the source available and keep this attribution.

---

## Disclaimer

This project is not affiliated with, funded, authorized, endorsed by, or in any way associated with
YouTube, Google LLC, or any of their affiliates and subsidiaries. All trademarks and intellectual
property referenced here belong to their respective owners. Sideloading voids nothing you own, but
follow the laws and terms that apply to you.

[GPL-3.0](LICENSE)
