package com.simohypers.limusic.common

/**
 * The rules an offline download has to satisfy, in pure Kotlin so they can be checked without a
 * device.
 *
 * They are here rather than in the iOS download handler because a limit that is only enforced
 * inside one platform's `while` loop is a limit nobody can test: the interesting cases are all
 * arithmetic (an unknown length, a file too large for the reserve, a full disk).
 */

/**
 * Whether [id] may be used as a file name.
 *
 * A video id arrives from the network and is pasted straight into `<id>.m4a`; anything with a
 * separator or a parent reference would write outside the downloads folder, and anything empty
 * would land on the extension itself. YouTube ids are `[A-Za-z0-9_-]{11}`, but radio and shared
 * tracks carry longer ids, so the ceiling is generous while the alphabet stays closed.
 */
fun isSafeOfflineId(id: String): Boolean = id.matches(SAFE_OFFLINE_ID)

private val SAFE_OFFLINE_ID = Regex("[A-Za-z0-9_-]{1,128}")

/** What the whole offline library may take. iOS reports it as "Documents" space either way. */
const val OFFLINE_STORE_LIMIT: Long = 4L * 1024 * 1024 * 1024

/** One track. Longer than any song, short enough that a mistyped stream cannot fill the disk. */
const val OFFLINE_FILE_LIMIT: Long = 512L * 1024 * 1024

/** Space left for everything that is not a download: the database, artwork, the system itself. */
const val OFFLINE_FREE_RESERVE: Long = 512L * 1024 * 1024

/**
 * Whether a track of [bytes] fits, given what is already downloaded and what the disk has free.
 *
 * A zero or negative [bytes] means the server did not send a length; that is refused rather than
 * trusted, because the whole point of the check is to know the size before writing it.
 */
fun canReserveOffline(
    bytes: Long,
    used: Long,
    free: Long,
): Boolean =
    bytes in 1..OFFLINE_FILE_LIMIT &&
        used >= 0 &&
        used <= OFFLINE_STORE_LIMIT &&
        bytes <= OFFLINE_STORE_LIMIT - used &&
        free >= bytes + OFFLINE_FREE_RESERVE

/**
 * Whether the bytes that arrived are exactly the file the server described.
 *
 * A truncated body is the failure this exists for: an interrupted transfer that ends cleanly looks
 * like a finished download, and the file only reveals itself as half a song when played.
 */
fun isCompleteTransfer(
    expected: Long,
    received: Long,
): Boolean = expected > 0 && received == expected
