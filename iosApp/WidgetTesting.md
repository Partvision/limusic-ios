# Testing the Now Playing widget

The app writes one playback snapshot to the shared App Group. The widget reads that file without contacting YouTube. WidgetKit schedules refreshes, so the display can lag behind playback.

## Build and sign

1. Register separate bundle IDs for Limusic and LimusicWidget under the same team. Keep the widget ID prefixed with the app ID plus a dot. Set both PRODUCT_BUNDLE_IDENTIFIER values in iosApp/project.yml.
2. Register an App Group, enable it for both IDs, and set LIMUSIC_GROUP to that exact identifier in project.yml. Refresh both provisioning profiles.
3. Regenerate the project with xcodegen generate in iosApp. For a device build, enable signing for both targets and select the team in Xcode. Override the unsigned defaults for CODE_SIGNING_ALLOWED, CODE_SIGNING_REQUIRED and CODE_SIGN_IDENTITY.
4. Confirm Limusic.app/PlugIns/LimusicWidget.appex is embedded. Check both signed executables with codesign -d --entitlements :- followed by the bundle path. Both must include the same com.apple.security.application-groups entry.

The unsigned IPA alone grants no App Group access. A signing tool that removes extensions also removes the widget. If the extension remains but lacks shared storage, tap the widget to open the app.

## Device checks

- Launch Limusic once and add all three Home Screen sizes plus the rectangular Lock Screen widget. Check the empty state before starting playback.
- Play a playlist with at least four tracks. Compare title, artist and artwork with the player. Check the large widget shows the next three queue entries and fewer near the end.
- On iOS 17 or later, toggle playback in each size. Try previous and next on medium and large. Verify audio changes without bringing the app to the foreground. Test while locked and after relaunch.
- On iOS 16, confirm tapping opens the app and no action buttons appear.
- Skip quickly across several tracks, including a track without artwork. Check that a late cover never replaces the current track's cover.
- If available, check small-widget visibility in CarPlay on iOS 26 or later. This build contains no dedicated CarPlay app.
