package it.silleellie.dndsync.shared.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class AlarmSyncModelsTest {

    @Test
    fun syncConfigAlarmDefaultsAreOptInAndVibrateOnly() {
        val legacyMap = mapOf<String, Any?>(
            SyncConfig.KEY_DND_SYNC to true,
            SyncConfig.KEY_BEDTIME_SYNC to true,
        )
        val restored = SyncConfig.fromKeyValues(legacyMap)
        assertTrue(restored.watchVibrate)
        assertFalse(restored.alarmSync)
        assertTrue(restored.watchAlarmVibrate)
        assertFalse(restored.watchAlarmSound)
    }

    @Test
    fun syncConfigRoundTripsAlarmSettings() {
        val original = SyncConfig(
            dndSync = true,
            dndAsBedtime = false,
            bedtimeSync = true,
            watchDndSync = false,
            watchVibrate = true,
            alarmSync = true,
            watchAlarmVibrate = false,
            watchAlarmSound = true,
            updatedAtMs = 1_750_000_000_000L,
        )
        val restored = SyncConfig.fromKeyValues(original.toKeyValues())
        assertEquals(original, restored)
    }

    @Test
    fun phoneAlarmStateRoundTripsKeyValues() {
        val original = PhoneAlarmState(
            nextAlarmTriggerAtMs = 1_750_003_600_000L,
            nextAlarmLabel = "Wake up ☀️",
            nextAlarmPackage = "com.google.android.deskclock",
            updatedAtMs = 1_750_000_000_000L,
            originNodeId = "pixel-11-pro",
        )
        val restored = PhoneAlarmState.fromKeyValues(original.toKeyValues())
        assertEquals(original, restored)
        assertTrue(original.hasUpcomingAlarm(nowMs = 1_750_000_000_000L))
        assertFalse(original.hasUpcomingAlarm(nowMs = 1_750_003_600_000L))
    }

    @Test
    fun alarmRingEventBinaryRoundTripAndFreshnessWithClockSkew() {
        val event = AlarmRingEvent(
            alarmId = "0|com.google.android.deskclock|42|null|10123",
            label = "Morning Run\n\"Early\" 🏃",
            triggerTimeMs = 1_750_003_600_000L,
            canSnooze = true,
            canDismiss = true,
            sentAtMs = 1_750_003_600_500L,
        )

        val decoded = AlarmRingEvent.fromByteArray(event.toByteArray())
        assertEquals(event, decoded)

        // Fresh right now
        assertTrue(event.isFresh(nowMs = 1_750_003_601_000L))
        // Tolerates watch clock 10 seconds behind phone clock
        assertTrue(event.isFresh(nowMs = 1_750_003_590_500L))
        // Rejects far-future clock skew (> 30s)
        assertFalse(event.isFresh(nowMs = 1_750_003_550_000L))
        // Rejects stale reconnect ring (> 120s old)
        assertFalse(event.isFresh(nowMs = 1_750_003_730_000L))
    }

    @Test
    fun alarmStopAndActionBinaryRoundTrip() {
        val stop = AlarmStopEvent(alarmId = "alarm-1", sentAtMs = 1_750_003_610_000L)
        assertEquals(stop, AlarmStopEvent.fromByteArray(stop.toByteArray()))

        val snooze = AlarmActionCommand("alarm-1", AlarmAction.SNOOZE, 1_750_003_612_000L)
        assertEquals(snooze, AlarmActionCommand.fromByteArray(snooze.toByteArray()))

        val dismiss = AlarmActionCommand("alarm-1", AlarmAction.DISMISS, 1_750_003_615_000L)
        assertEquals(dismiss, AlarmActionCommand.fromByteArray(dismiss.toByteArray()))
        assertTrue(dismiss.isFresh(nowMs = 1_750_003_616_000L))
        assertTrue(dismiss.isFresh(nowMs = 1_750_003_605_000L))
        assertFalse(dismiss.isFresh(nowMs = 1_750_003_570_000L))
        assertFalse(dismiss.isFresh(nowMs = 1_750_003_750_000L))

        // Corrupted/empty payloads safely decode to null
        assertNull(AlarmRingEvent.fromByteArray(byteArrayOf()))
        assertNull(AlarmStopEvent.fromByteArray(byteArrayOf(99)))
        assertNull(AlarmActionCommand.fromByteArray(byteArrayOf(1, 0, 1, 97, 99)))
    }

    @Test
    fun formatNextAlarmHandlesTodayTomorrowFutureAndPast() {
        val tz = TimeZone.getTimeZone("UTC")
        val now = Calendar.getInstance(tz, Locale.US).apply {
            set(2026, Calendar.DECEMBER, 4, 22, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val todayLater = now + 30 * 60_000L
        val tomorrow = Calendar.getInstance(tz, Locale.US).apply {
            set(2026, Calendar.DECEMBER, 5, 7, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val monday = Calendar.getInstance(tz, Locale.US).apply {
            set(2026, Calendar.DECEMBER, 7, 7, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertEquals(
            "No alarm set",
            SyncStatusFormatter.formatNextAlarm(now - 1000L, nowMs = now, timeZone = tz, locale = Locale.US),
        )
        assertEquals(
            "Today · 10:30 PM",
            SyncStatusFormatter.formatNextAlarm(todayLater, nowMs = now, timeZone = tz, locale = Locale.US) { "10:30 PM" },
        )
        assertEquals(
            "Tomorrow · 7:00 AM",
            SyncStatusFormatter.formatNextAlarm(tomorrow, nowMs = now, timeZone = tz, locale = Locale.US) { "7:00 AM" },
        )
        assertEquals(
            "Mon · 7:30 AM",
            SyncStatusFormatter.formatNextAlarm(monday, nowMs = now, timeZone = tz, locale = Locale.US) { "7:30 AM" },
        )
        assertEquals(
            "7:00 AM",
            SyncStatusFormatter.formatNextAlarmShort(tomorrow, nowMs = now) { "7:00 AM" },
        )
        assertEquals(
            "No alarm",
            SyncStatusFormatter.formatNextAlarmShort(0L, nowMs = now) { "7:00 AM" },
        )
    }
}
