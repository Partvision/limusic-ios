package com.simohypers.limusic.expect

/**
 * None of these exist in the iOS port yet. Playback runs on a plain `AVPlayer`, which has no
 * download cache, no audio graph to hang an equalizer or loudness stage on, and no crossfade;
 * downloads would need `URLSession` plus the offline player, and backups need an archive of the
 * iOS database and caches. They are the roadmap's features, not this build's.
 */
actual object PlatformCapabilities {
    actual val downloads: Boolean = false
    actual val equalizer: Boolean = false
    actual val crossfade: Boolean = false
    actual val volumeNormalization: Boolean = false
    actual val storageStats: Boolean = false
    actual val backupRestore: Boolean = false
    actual val systemEqualizer: Boolean = false
}
