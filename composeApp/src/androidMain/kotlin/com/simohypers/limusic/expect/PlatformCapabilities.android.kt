package com.simohypers.limusic.expect

/** The Android app is the reference: it can carry out every feature the flags describe. */
actual object PlatformCapabilities {
    actual val downloads: Boolean = true
    actual val equalizer: Boolean = true
    actual val crossfade: Boolean = true
    actual val volumeNormalization: Boolean = true
    actual val storageStats: Boolean = true
    actual val backupRestore: Boolean = true
    actual val systemEqualizer: Boolean = true
}
