@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.simohypers.limusic.data.download

import com.simohypers.limusic.common.isSafeOfflineId
import okio.Buffer
import okio.FileSystem
import okio.HashingSource
import okio.Path.Companion.toPath
import okio.buffer
import okio.use
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSystemFreeSize
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask

/**
 * Where offline audio lives: `Documents/downloads/<videoId>.m4a`, with a
 * `<videoId>.receipt` beside it holding `<bytes>|<sha256>`.
 *
 * The video id alone names the file, so the song row's `downloadState` and the folder are the only
 * state: a launch rescans the folder and reconciles the rows. The receipt is what makes that
 * rescan trustworthy — a file without one is adopted (it predates receipts, or was copied in) and
 * a file that no longer matches its receipt is dropped instead of played as half a song.
 *
 * Files are excluded from iCloud backups — a downloaded library is replaceable and can be
 * gigabytes.
 */
internal object IosDownloads {
    private const val EXTENSION = "m4a"
    private const val RECEIPT = "receipt"
    private const val HASH_CHUNK_BYTES = 64L * 1024L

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
        if (!isSafeOfflineId(videoId)) return null
        val path = audioPath(videoId)
        return if (FileSystem.SYSTEM.exists(path.toPath())) path else null
    }

    fun partPath(videoId: String): String = "$directory/$videoId.$EXTENSION.part"

    /**
     * Atomically promotes the finished `.part`, keeps it out of iCloud backup and records what was
     * written.
     *
     * [sha256] was computed while the bytes streamed past, so recording it costs nothing here.
     */
    fun finish(
        videoId: String,
        bytes: Long,
        sha256: String,
    ) {
        require(isSafeOfflineId(videoId)) { "Unsafe download id" }
        val final = audioPath(videoId)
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
        writeReceipt(videoId, bytes, sha256)
    }

    fun delete(
        videoId: String,
        includePartial: Boolean = true,
    ) {
        if (!isSafeOfflineId(videoId)) return
        val paths = buildList {
            add(audioPath(videoId))
            add(receiptPath(videoId))
            add(receiptPath(videoId) + ".tmp")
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

    /** Drops partial writes from a run that did not get to finish: audio and receipt temporaries. */
    fun cleanPartials() {
        runCatching {
            FileSystem.SYSTEM.list(directory.toPath())
                .filter { it.name.endsWith(".$EXTENSION.part") || it.name.endsWith(".$RECEIPT.tmp") }
                .forEach { FileSystem.SYSTEM.delete(it, mustExist = false) }
        }
    }

    /**
     * Checks every finished file against its receipt and drops the ones that no longer match.
     *
     * Runs at launch, on the IO dispatcher, and hashes each file: that is the point of the receipt,
     * and the library is capped well below the size where this would be felt while browsing. The
     * sizes are compared first, so a truncated file is dropped without reading it.
     *
     * @return the ids that are intact, and the ones that were deleted.
     */
    fun verifyAll(): Pair<List<String>, List<String>> {
        val verified = mutableListOf<String>()
        val dropped = mutableListOf<String>()
        runCatching {
            FileSystem.SYSTEM.list(directory.toPath())
                .filter { it.name.endsWith(".$EXTENSION") }
                .forEach { path ->
                    val videoId = path.name.removeSuffix(".$EXTENSION")
                    if (!isSafeOfflineId(videoId)) {
                        FileSystem.SYSTEM.delete(path, mustExist = false)
                        return@forEach
                    }
                    val size = FileSystem.SYSTEM.metadata(path).size ?: 0L
                    val receipt = readReceipt(videoId)
                    when {
                        // A file from before receipts existed, or one copied in: adopt it rather
                        // than delete a download the listener can hear. An empty one is not a
                        // download, whatever its name says.
                        receipt == null && size > 0L -> {
                            writeReceipt(videoId, size, sha256(path.toString()))
                            verified += videoId
                        }
                        receipt == null -> {
                            delete(videoId)
                            dropped += videoId
                        }
                        receipt.first == size && receipt.second == sha256(path.toString()) -> verified += videoId
                        else -> {
                            delete(videoId)
                            dropped += videoId
                        }
                    }
                }
        }
        return verified to dropped
    }

    /** The space the finished downloads take, in bytes. */
    fun totalBytes(): Long =
        runCatching {
            FileSystem.SYSTEM
                .list(directory.toPath())
                .filter { it.name.endsWith(".$EXTENSION") }
                .sumOf { FileSystem.SYSTEM.metadata(it).size ?: 0L }
        }.getOrDefault(0L)

    /**
     * What the disk has left, in bytes.
     *
     * A download has to leave [com.simohypers.limusic.common.OFFLINE_FREE_RESERVE] untouched: the
     * database, artwork and the system's own needs are not part of the library's budget.
     */
    fun freeBytes(): Long =
        runCatching {
            val attributes = NSFileManager.defaultManager.attributesOfFileSystemForPath(directory, null)
            (attributes?.get(NSFileSystemFreeSize) as? NSNumber)?.longLongValue ?: 0L
        }.getOrDefault(0L)

    /** Every fully downloaded track, from the folder alone. Cheap: no receipts are read. */
    fun completedIds(): List<String> =
        runCatching {
            FileSystem.SYSTEM
                .list(directory.toPath())
                .mapNotNull { path -> path.name.removeSuffix(".$EXTENSION").takeIf { path.name.endsWith(".$EXTENSION") } }
                .filter(::isSafeOfflineId)
        }.getOrDefault(emptyList())

    // ---------------------------------------------------------------- receipts

    private fun audioPath(videoId: String): String = "$directory/$videoId.$EXTENSION"

    private fun receiptPath(videoId: String): String = "$directory/$videoId.$RECEIPT"

    private fun readReceipt(videoId: String): Pair<Long, String>? =
        runCatching {
            val fields =
                FileSystem.SYSTEM.read(receiptPath(videoId).toPath()) {
                    readUtf8()
                }.trim().split('|')
            require(fields.size == 2) { "Malformed receipt" }
            fields[0].toLong() to fields[1]
        }.getOrNull()

    /** Written through a temporary file: a process killed mid-write must not leave half a receipt. */
    private fun writeReceipt(
        videoId: String,
        bytes: Long,
        sha256: String,
    ) {
        val target = receiptPath(videoId).toPath()
        val temporary = (receiptPath(videoId) + ".tmp").toPath()
        FileSystem.SYSTEM.write(temporary) { writeUtf8("$bytes|$sha256") }
        FileSystem.SYSTEM.atomicMove(temporary, target)
    }

    private fun sha256(path: String): String {
        val hashing = HashingSource.sha256(FileSystem.SYSTEM.source(path.toPath()))
        // Reads the file in place through a reused buffer: nothing is kept, only hashed.
        val scratch = Buffer()
        hashing.buffer().use { source ->
            while (source.read(scratch, HASH_CHUNK_BYTES) != -1L) scratch.clear()
        }
        return hashing.hash.hex()
    }
}
