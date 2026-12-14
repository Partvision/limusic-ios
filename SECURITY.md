# Security policy

## Supported versions

Only the latest release of Limusic for iOS receives fixes. The app is distributed as an unsigned
IPA from GitHub Releases; older sideloaded copies are not updated automatically.

## Reporting a vulnerability

Please do **not** open a public issue for a vulnerability. Use GitHub's private reporting form:

**Security → Report a vulnerability** on
[exlgame/limusic-ios](https://github.com/exlgame/limusic-ios/security/advisories/new).

Include what you can: the app version (Settings → About), iOS version, device model, steps to
reproduce and the impact. A proof of concept is helpful but not required. You should get an
acknowledgement within a few days; this is a volunteer project, so fixes are best effort.

## What is in scope

- The iOS app itself (Koin configuration, storage, deep links `limusic://`, WebView and PO token
  handling, updates checking).
- The build and release workflows under `.github/workflows/`.
- Leaks of cookies, tokens or signed URLs in logs or crash reports.

Issues in YouTube's own services, in the Android app (report those to
[SimoHypers/limusic-android](https://github.com/SimoHypers/limusic-android)) or in a sideloading
tool (Sideloadly, AltStore) are out of scope here.

## Before you paste a log

Debug logs can contain cookies and signed stream links. The log produced by **Settings → About →
Report a bug** is cleaned before it is copied; raw `app.log` files and console output are not.
Strip tokens, cookies, signed URLs and IP addresses before attaching them to an issue.
