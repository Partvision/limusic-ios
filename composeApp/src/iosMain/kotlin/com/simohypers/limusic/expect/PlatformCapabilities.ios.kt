package com.simohypers.limusic.expect

/**
 * iOS runs on AVPlayer. The equalizer is a native ten-band DSP attached to each item through an
 * `MTAudioProcessingTap`; downloads are app-level files played back from disk. Crossfade, volume
 * levelling, storage numbers and the backup archive are still the Android-only parts.
 */
actual object PlatformCapabilities {
    actual val downloads: Boolean = true
    actual val equalizer: Boolean = true
    actual val crossfade: Boolean = false
    actual val volumeNormalization: Boolean = false
    actual val storageStats: Boolean = false
    actual val backupRestore: Boolean = false
    actual val systemEqualizer: Boolean = false
}
