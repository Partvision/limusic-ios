package com.simohypers.limusic.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OfflineDownloadsTest {
    private val gb = 1024L * 1024 * 1024
    private val mb = 1024L * 1024

    @Test
    fun unsafeIdsAreRefused() {
        assertTrue(isSafeOfflineId("z7ImejeKrQE"))
        assertTrue(isSafeOfflineId("a_b-c"))
        assertTrue(isSafeOfflineId("x".repeat(128)))
        assertFalse(isSafeOfflineId(""))
        assertFalse(isSafeOfflineId("x".repeat(129)))
        assertFalse(isSafeOfflineId("../receipts"))
        assertFalse(isSafeOfflineId("songs/z7ImejeKrQE"))
        assertFalse(isSafeOfflineId("a b"))
        assertFalse(isSafeOfflineId("idé"))
        assertFalse(isSafeOfflineId("a.m4a"))
    }

    @Test
    fun aTrackMustFitBothTheLibraryAndTheDisk() {
        val empty = 0L
        assertTrue(canReserveOffline(bytes = 5 * mb, used = empty, free = 10 * gb))
        // Larger than one track is allowed to be.
        assertFalse(canReserveOffline(bytes = OFFLINE_FILE_LIMIT + 1, used = empty, free = 100 * gb))
        // Unknown length: never trusted.
        assertFalse(canReserveOffline(bytes = 0, used = empty, free = 10 * gb))
        assertFalse(canReserveOffline(bytes = -1, used = empty, free = 10 * gb))
    }

    @Test
    fun theLibraryCeilingAndTheFreeSpaceReserveAreBothEnforced() {
        val nearFull = OFFLINE_STORE_LIMIT - mb
        assertTrue(canReserveOffline(bytes = mb, used = nearFull, free = 10 * gb))
        assertFalse(canReserveOffline(bytes = mb + 1, used = nearFull, free = 10 * gb))
        // A download must not eat into the reserve the rest of the app needs.
        assertFalse(canReserveOffline(bytes = 5 * mb, used = 0, free = 5 * mb + OFFLINE_FREE_RESERVE - 1))
        assertTrue(canReserveOffline(bytes = 5 * mb, used = 0, free = 5 * mb + OFFLINE_FREE_RESERVE))
        // Nonsense inputs from a broken filesystem scan are refused, not arithmetic on.
        assertFalse(canReserveOffline(bytes = mb, used = -1, free = 10 * gb))
        assertFalse(canReserveOffline(bytes = mb, used = OFFLINE_STORE_LIMIT + 1, free = 10 * gb))
    }

    @Test
    fun aTruncatedTransferIsNotAFile() {
        assertTrue(isCompleteTransfer(expected = 3 * mb, received = 3 * mb))
        assertFalse(isCompleteTransfer(expected = 3 * mb, received = mb))
        assertFalse(isCompleteTransfer(expected = 3 * mb, received = 0))
        // No declared length means there is nothing to compare against.
        assertFalse(isCompleteTransfer(expected = 0, received = mb))
    }

    @Test
    fun theLimitsKeepTheirDocumentedOrder() {
        assertEquals(4 * gb, OFFLINE_STORE_LIMIT)
        assertEquals(512 * mb, OFFLINE_FILE_LIMIT)
        assertEquals(512 * mb, OFFLINE_FREE_RESERVE)
        assertTrue(OFFLINE_FILE_LIMIT < OFFLINE_STORE_LIMIT)
    }
}
