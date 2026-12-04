package it.silleellie.dndsync.shared.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EchoSuppressionGuardTest {

    @Test
    fun suppressesMatchingDndWithinTtlAndExpiresAfterTtl() {
        var now = 10_000L
        val guard = EchoSuppressionGuard(ttlMs = 3_000L, clockMs = { now })

        guard.recordRemoteDnd(SyncValues.DND_PRIORITY)

        // Exact match within TTL is suppressed
        now = 11_500L
        assertTrue(guard.shouldSuppressDnd(SyncValues.DND_PRIORITY))

        // Different filter is NOT suppressed
        assertFalse(guard.shouldSuppressDnd(SyncValues.DND_OFF))

        // After TTL expires, same filter is no longer suppressed
        now = 13_001L
        assertFalse(guard.shouldSuppressDnd(SyncValues.DND_PRIORITY))
    }

    @Test
    fun suppressesMatchingBedtimeIndependentlyOfDnd() {
        var now = 5_000L
        val guard = EchoSuppressionGuard(ttlMs = 2_000L, clockMs = { now })

        guard.recordRemoteBedtime(SyncValues.BEDTIME_ON)

        now = 6_000L
        assertTrue(guard.shouldSuppressBedtime(SyncValues.BEDTIME_ON))
        assertFalse(guard.shouldSuppressBedtime(SyncValues.BEDTIME_OFF))
        assertFalse(guard.shouldSuppressDnd(SyncValues.DND_PRIORITY))

        guard.clear()
        assertFalse(guard.shouldSuppressBedtime(SyncValues.BEDTIME_ON))
    }
}
