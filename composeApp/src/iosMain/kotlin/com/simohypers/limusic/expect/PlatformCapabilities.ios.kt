package com.simohypers.limusic.expect

/**
 * iOS runs on a plain `AVPlayer`, which has no audio graph to hang an equalizer or loudness stage
 * on and no crossfade. Downloads are an app-level file download played back from disk; backups and
 * the storage breakdown still need an archive and per-app storage numbers.
 */
actual object PlatformCapabilities {
    actual val downloads: Boolean = true
    actual val equalizer: Boolean = false
    actual val crossfade: Boolean = false
    actual val volumeNormalization: Boolean = false
    actual val storageStats: Boolean = false
    actual val backupRestore: Boolean = false
    actual val systemEqualizer: Boolean = false
}
