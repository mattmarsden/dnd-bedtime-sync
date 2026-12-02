package it.silleellie.dndsync.shared.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncStatusFormatterTest {

    @Test
    fun formatsNeverJustNowAndOlderTimestamps() {
        assertEquals("Not synced yet", SyncStatusFormatter.formatLastSynced(0L, nowMs = 100_000L))
        assertEquals("Synced just now", SyncStatusFormatter.formatLastSynced(90_000L, nowMs = 100_000L))
        assertEquals(
            "Synced 9:56 AM",
            SyncStatusFormatter.formatLastSynced(
                lastSyncedAtMs = 10_000L,
                nowMs = 100_000L,
                timeFormatter = { "9:56 AM" },
            ),
        )
    }
}
