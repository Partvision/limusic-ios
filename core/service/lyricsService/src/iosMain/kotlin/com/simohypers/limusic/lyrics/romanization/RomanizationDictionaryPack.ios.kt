package com.simohypers.limusic.lyrics.romanization

/**
 * The dictionary pack on iOS: there is nothing to download and nothing to wait for.
 *
 * Japanese readings come from the system lexicon (see `PlatformRomanizer`), which ships with the
 * OS, so no pack is ever needed. [isReady] answers true so no caller ever offers a download that
 * could not be used, and [download] succeeds immediately for the same reason. Matches the contract
 * the expect documents: platforms where a pack is not used report ready.
 */
actual object RomanizationDictionaryPack {
    actual fun configure(directoryPath: String) = Unit

    actual fun isReady(): Boolean = true

    actual suspend fun download(): Result<Unit> = Result.success(Unit)
}
