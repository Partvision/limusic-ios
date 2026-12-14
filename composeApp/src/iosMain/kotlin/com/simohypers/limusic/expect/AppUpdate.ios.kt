package com.simohypers.limusic.expect

/** There is no APK to name on iOS; the updater is Android-only. */
actual fun preferredAbi(): String = "ios"

/** There is no installer to hand a binary to on iOS: updates come from the store or a new IPA. */
actual fun selfUpdatesSupported(): Boolean = false

/**
 * iOS apps cannot install a downloaded binary themselves: updates go through the App Store or a
 * re-sideloaded IPA. Returning the reason keeps the Settings screen honest instead of pretending
 * a download is happening.
 */
actual suspend fun downloadAndInstallApk(
    url: String,
    sha256: String,
    userAgent: String,
    onProgress: (Float) -> Unit,
): String? = "Updates are installed from the App Store on iOS."
