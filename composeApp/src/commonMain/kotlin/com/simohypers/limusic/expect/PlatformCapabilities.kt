package com.simohypers.limusic.expect

/**
 * What the running build can actually do, so screens offer only features they can carry out.
 *
 * The port started from the Android app, where downloads have a Media3 cache and an ffmpeg build,
 * the equalizer is an `AudioProcessor`, crossfade is ExoPlayer, and storage statistics come from
 * `StorageStatsManager`. iOS has since grown its own downloads, a tap-based equalizer and the
 * matching settings; the rest is still Android-only. A switch that logs a warning or a button
 * that silently refuses is worse than no switch at all, so the UI asks these flags rather than
 * the platform name. Adding the feature later means flipping one flag.
 */
expect object PlatformCapabilities {
    /** Song and collection downloads for offline listening. */
    val downloads: Boolean

    /** The ten-band equalizer, its AutoEq presets and the curve stored with it. */
    val equalizer: Boolean

    /** Fading the end of one track into the start of the next. */
    val crossfade: Boolean

    /** ReplayGain-style volume levelling. */
    val volumeNormalization: Boolean

    /** The cache/download/database/free-space breakdown, which needs per-app storage numbers. */
    val storageStats: Boolean

    /** Writing and restoring the app's backup archive. */
    val backupRestore: Boolean

    /** Opening the system equalizer by audio session id. */
    val systemEqualizer: Boolean
}
