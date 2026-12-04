package it.silleellie.dndsync.shared.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncModelsTest {

    @Test
    fun syncConfigRoundTripsKeyValues() {
        val original = SyncConfig(
            dndSync = true,
            dndAsBedtime = true,
            bedtimeSync = false,
            watchDndSync = true,
            watchVibrate = true,
            updatedAtMs = 1_700_000_000_000L,
        )

        val restored = SyncConfig.fromKeyValues(original.toKeyValues())
        assertEquals(original, restored)
    }

    @Test
    fun phoneSyncStateRoundTripsKeyValuesAndDefaultsUnset() {
        val original = PhoneSyncState(
            dndFilter = SyncValues.DND_PRIORITY,
            dndUpdatedAtMs = 1_700_000_001_000L,
            bedtimeState = SyncValues.BEDTIME_ON,
            bedtimeUpdatedAtMs = 1_700_000_002_000L,
            originNodeId = "phone-node-1",
        )

        val restored = PhoneSyncState.fromKeyValues(original.toKeyValues())
        assertEquals(original, restored)

        val empty = PhoneSyncState.fromKeyValues(emptyMap())
        assertEquals(SyncValues.UNSET, empty.dndFilter)
        assertEquals(SyncValues.UNSET, empty.bedtimeState)
        assertEquals("", empty.originNodeId)
    }

    @Test
    fun watchSyncStateRoundTripsKeyValues() {
        val original = WatchSyncState(
            dndFilter = SyncValues.DND_OFF,
            dndUpdatedAtMs = 1_700_000_003_000L,
            originNodeId = "watch-node-1",
        )

        val restored = WatchSyncState.fromKeyValues(original.toKeyValues())
        assertEquals(original, restored)
    }

    @Test
    fun syncValuesValidationHelpers() {
        assertFalse(SyncValues.isValidDndFilter(-1))
        assertTrue(SyncValues.isValidDndFilter(0))
        assertTrue(SyncValues.isValidDndFilter(4))
        assertFalse(SyncValues.isValidDndFilter(5))

        assertFalse(SyncValues.isDndActive(1))
        assertTrue(SyncValues.isDndActive(2))
        assertTrue(SyncValues.isDndActive(3))
        assertTrue(SyncValues.isDndActive(4))

        assertTrue(SyncValues.isValidBedtimeState(SyncValues.BEDTIME_OFF))
        assertTrue(SyncValues.isValidBedtimeState(SyncValues.BEDTIME_ON))
        assertFalse(SyncValues.isValidBedtimeState(SyncValues.UNSET))
    }
}
