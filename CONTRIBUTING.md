# Contributing to Limusic for iOS

Thanks for wanting to help. Limusic for iOS is a community port of
[Limusic for Android](https://github.com/SimoHypers/limusic-android): the shared Kotlin modules
and the Compose UI come from the Android app, and the iOS side adds the `actual`s, the Xcode
shell and the IPA pipeline. Bugs in the Android app belong in the
[Android repository](https://github.com/SimoHypers/limusic-android/issues); desktop bugs belong in
[limusic](https://github.com/SimoHypers/limusic/issues).

## Ways to help

- **Try a release on your iPhone or iPad.** Playlists, lock screen, deep links and playback
  interrupted by a call or a network drop are always worth a report.
- **Report bugs with the in-app log.** Settings → About → Report a bug fills in the version and
  device and copies the log, cleaned of cookies and signed URLs. Playback bugs are close to
  impossible to fix without it.
- **Pick a [`good first issue`](https://github.com/exlgame/limusic-ios/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22)**
  or any issue labelled `help wanted`. If an issue looks stale, ask in it before starting.
- **Improve the docs.** If something in the README, `IOS-PORT.md` or the code comments was wrong
  or missing while you learned the codebase, a fix is welcome.
- **Translate.** The UI strings live in
  `composeApp/src/commonMain/composeResources/values/strings.xml`; other languages are welcome
  as pull requests, placeholders (`%1$s`, `%d`) kept intact.

This project follows a [Code of Conduct](CODE_OF_CONDUCT.md). By participating, you agree to
uphold it.

## Before you write code

- **Bugs and features start with the issue forms.** For a bug, use
  [Something is broken](https://github.com/exlgame/limusic-ios/issues/new?template=bug_report.yml);
  for an idea, use
  [Feature request](https://github.com/exlgame/limusic-ios/issues/new?template=feature_request.yml).
  A small fix (a typo, a one-line bug) can go straight to a PR, but linking an issue always
  helps.
- **Every PR should refer to an issue.** Put `Closes #123` in the description. If there is no
  issue yet, open one first; the PR checklist title warns instead of closing, so you can fix the
  description and carry on. A PR that redesigns a screen or changes behaviour without an agreed
  issue will usually wait for that discussion first.
- **One change per PR.** Unrelated changes in one PR cannot be reviewed or merged separately.
- **Two open PRs at a time.** Wait until one of yours is reviewed before opening another.
- **Silence for a few days is normal, not a no.** This is a volunteer project; a gentle ping after
  a week is fine.

### Labels

| Label | Meaning |
| --- | --- |
| `bug` | Something behaves differently from what it says or does on Android |
| `enhancement` | A new feature or improvement |
| `accepted` | A maintainer agreed on the scope; PRs can start |
| `p0` / `p1` / `p2` | Bug priority: breaking, annoying, minor |
| `needs-info` | Waiting on the reporter; closes after three weeks without a reply |
| `good first issue` | Scoped so a newcomer can pick it up |
| `help wanted` | Open for anyone, maintainer not working on it right now |
| `ci:smoke` | Added by a maintainer to run the iOS Simulator smoke test on a PR |
| `area: playback`, `area: ui`, `area: build`, `area: docs` | Which part of the project an issue touches |

## Reporting a bug well

Settings → About → Report a bug opens the form with your version and device filled in and puts
the app log on the clipboard. Paste the log in the form; without it, playback and sign-in bugs
are hard to reproduce. Steps to make it happen again and a screen recording for anything visual
help the most.

The app writes its logs to its own Documents folder, visible in the Files app under
`Limusic/logs` (`app.log`, `boot.log`, `error.log`). If the app cannot start, `boot.log` names the
last startup step it reached.

If a bug is labelled `needs-info`, it is waiting on you. Comment with the missing details and it
stays open; with no reply for three weeks it closes by itself, and a comment reopens it. A report
with nothing to go on (no steps, no version, a one-line "it doesn't work") is closed with a note
asking for a new one through the form. That is not a no to the bug: a new report with the details
gets looked at like any other.

## Getting set up

Needs **macOS with Xcode 16 or newer**, JDK 21, the Android SDK (Gradle configures the Android
modules even for an iOS build) and [XcodeGen](https://github.com/yonaskolb/XcodeGen). The
instructions are in the [README](README.md#build-from-source).

Gradle needs more memory than its default for this project. If the Kotlin daemon gets killed
mid-build, cap the heaps:

```bash
./gradlew -Dorg.gradle.jvmargs="-Xmx4g -XX:+UseParallelGC" \
  -Pkotlin.daemon.jvmargs=-Xmx3g :composeApp:compileKotlinIosArm64
```

The Xcode build phase runs the Gradle framework task for you; after editing `iosApp/project.yml`
or `Info.plist`, regenerate the project with `(cd iosApp && xcodegen generate)`.

A Debug build links in a fraction of the time of a Release build and is what you want while
iterating. The Release configuration passes `-Plimusic.leanReleaseLink=true`; that path is only
needed for the shipped IPA and takes around 80 minutes on CI.

### Tests

Common tests run on the iOS Simulator (or on the JVM hosts where a module has them). Run the
tests of every module you touched, for example:

```bash
./gradlew :composeApp:iosSimulatorArm64Test
./gradlew :common:testAndroidHostTest
```

None of them need the network. A PR that touches the app shell or the startup path should also
say whether it was run in the Simulator or on a device.

### Testing without a Mac

The code compiles and runs on GitHub Actions, so you can contribute from Linux or Windows:

- Open your PR and ask a maintainer for the **`ci:smoke`** label. It builds the app for the iOS
  Simulator, launches it, checks `boot.log` reached `startup done` and `app.log` recorded the
  first composition, and uploads both logs as artifacts.
- The **iOS foundation** workflow compiles every Apple target. A maintainer can dispatch it on
  your branch; it is not run automatically on every push.
- The unsigned IPA workflow is heavy (it links a Release framework for ~80 minutes) and is only
  dispatched from `main` when a release is cut.

## Where the code lives

See the [README](README.md#how-it-works) for the architecture overview and
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the module map and the porting rules.

## Rules for this port

- **Text comes from resources.** Every string the user sees is in
  `composeApp/src/commonMain/composeResources/values/strings.xml`, read with `stringResource`.
  No user-facing text in code.
- **Android-only features are gated.** A feature that exists only on Android must be hidden on iOS
  through `PlatformCapabilities` (settings row, buttons and any Settings section summary that
  mentions it). It must never fail at runtime on iOS because a binding is missing.
- **Playback stays behind the shared contract.** The UI talks to the player through the
  `MediaServiceHandler`/`MediaPlayer` interfaces in `core/domain`; `AvPlayerMediaPlayer` is the
  only place that touches `AVPlayer`. Keep the queue platform-neutral.
- **No JVM-only APIs in `commonMain`.** Add an `expect`/`actual` pair or a Ktor engine instead of
  reaching for `java.*` or `android.*`. The `ios-foundation` workflow is the gate for this.
- **Kotlin/Native gotchas.** No `String.format`; `NS_ENUM` constants go through `Enum.Entry`;
  shared mutable state needs an explicit `kotlin.concurrent.Volatile`; `Flow.lastOrNull(predicate)`
  does not exist in the common API.
- **Keep Android compiling.** Shared modules still build for Android; changes to `commonMain`
  must not break `:androidApp:assembleDebug` or the Media3 player.
- **Streams always have a fallback.** Stream resolving tries several YouTube clients in turn.
  Don't add a path that relies on a single one.
- **Degrade gracefully.** The app talks to YouTube's private API and breaks whenever YouTube
  changes something; extraction-related code should fail with a recoverable error, not a crash.
- **Never paste a debug log in public.** Debug builds can log cookies and signed stream links.
  The log copied by Report a bug is cleaned first; logcat or raw files are not.

## Pull requests

- **Target `main`.** Branch from `main` with a short name: `feat/...`, `fix/...`, `ci/...`,
  `docs/...`. `main` is the release branch; releases are tagged from it.
- **Open from your own branch, not your fork's `main`.** One topic per branch.
- **Say why.** The description says what problem it fixes, not only what the code does.
- **Say what you tested, and on which device.** "Played a playlist with shuffle on, iPhone 15,
  iOS 27.0.1" is worth more than a description of the code. For a Simulator run, say which one.
- **Screenshots for anything visual.** Before/after, light and dark if the change affects themes.
- **Used AI to write the code? Say which model.** AI-assisted PRs are welcome, but the description
  has to name the model that wrote the code (for example "Claude Opus 5.5" or "GPT-5"), not just
  "AI". You own every line of the PR.
- **Commits** are small and imperative, prefixed with the area (`ios:`, `ci:`, `docs:`). The
  maintainer merges with a squash commit, so the PR description ends up in the history.

## A note on scope

This port grows by phases (see the roadmap in the README and `IOS-PORT.md`). Large features
(offline downloads, the AVAudioEngine equalizer, Picture in Picture) are listed as issues with
their current status; ask in the issue before starting a big chunk so two people don't build the
same thing differently.

## Questions

[Discord](https://discord.gg/jWWydPV3FF) is the quickest place to ask; GitHub issues are the
place for anything that should stay searchable.
