@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.simohypers.limusic.data.download

import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask

/**
 * Where offline audio lives: `Documents/downloads/<videoId>.m4a`.
 *
 * The video id alone names the file, so the song row's `downloadState` and the folder are the only
 * state: a launch rescans the folder and reconciles the rows. Files are excluded from iCloud
 * backups — a downloaded library is replaceable and can be gigabytes.
 */
internal object IosDownloads {
    private const val EXTENSION = "m4a"

    private val directory: String by lazy {
        val url =
            NSFileManager.defaultManager.URLForDirectory(
                NSDocumentDirectory,
                NSUserDomainMask,
                null,
                true,
                null,
            )
        val path = "${requireNotNull(url?.path) { "No Documents directory on this device" }}/downloads"
        FileSystem.SYSTEM.createDirectories(path.toPath())
        path
    }

    fun fileFor(videoId: String): String? {
        val path = "$directory/$videoId.$EXTENSION"
        return if (FileSystem.SYSTEM.exists(path.toPath())) path else null
    }

    fun partPath(videoId: String): String = "$directory/$videoId.$EXTENSION.part"

    /** Atomically promotes the finished `.part` and keeps it out of iCloud backup. */
    fun finish(videoId: String) {
        val final = "$directory/$videoId.$EXTENSION"
        // A leftover copy from an interrupted removal would make the move fail on some filesystems.
        FileSystem.SYSTEM.delete(final.toPath(), mustExist = false)
        FileSystem.SYSTEM.atomicMove(partPath(videoId).toPath(), final.toPath())
        runCatching {
            NSURL.fileURLWithPath(final).setResourceValue(
                value = true,
                forKey = NSURLIsExcludedFromBackupKey,
                error = null,
            )
        }
    }

    fun delete(
        videoId: String,
        includePartial: Boolean = true,
    ) {
        val paths = buildList {
            add("$directory/$videoId.$EXTENSION")
            if (includePartial) add(partPath(videoId))
        }
        paths.forEach { path ->
            runCatching { FileSystem.SYSTEM.delete(path.toPath(), mustExist = false) }
        }
    }

    fun deleteAll() {
        runCatching { FileSystem.SYSTEM.deleteRecursively(directory.toPath()) }
        FileSystem.SYSTEM.createDirectories(directory.toPath())
    }

    /** Drops partial downloads from a run that did not get to finish. */
    fun cleanPartials() {
        runCatching {
            FileSystem.SYSTEM.list(directory.toPath())
                .filter { it.name.endsWith(".$EXTENSION.part") }
                .forEach { FileSystem.SYSTEM.delete(it, mustExist = false) }
        }
    }

    /** The space the finished downloads take, in bytes. */
    fun totalBytes(): Long =
        runCatching {
            FileSystem.SYSTEM
                .list(directory.toPath())
                .filter { it.name.endsWith(".$EXTENSION") }
                .sumOf { FileSystem.SYSTEM.metadata(it).size ?: 0L }
        }.getOrDefault(0L)

    /** Every fully downloaded track, from the folder alone. */
    fun completedIds(): List<String> =
        runCatching {
            FileSystem.SYSTEM
                .list(directory.toPath())
                .mapNotNull { path -> path.name.removeSuffix(".$EXTENSION").takeIf { path.name.endsWith(".$EXTENSION") } }
        }.getOrDefault(emptyList())
}
