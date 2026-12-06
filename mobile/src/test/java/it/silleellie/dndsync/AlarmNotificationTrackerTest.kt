package it.silleellie.dndsync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmNotificationTrackerTest {

    @Test
    fun googleClockFiringAlarmTriggersRingingAndExtractsBothActions() {
        val snapshot = AlarmNotificationSnapshot(
            key = "0|com.google.android.deskclock|1|null|100",
            packageName = "com.google.android.deskclock",
            category = "alarm",
            channelId = "firingAlarms",
            hasFullScreenIntent = true,
            isInsistent = false,
            title = "Wake up",
            text = "7:00 AM",
            actionTitles = listOf("Snooze", "Dismiss"),
        )

        val result = AlarmNotificationClassifier.classify(snapshot)
        assertTrue(result is AlarmNotificationClassification.Ringing)
        val ringing = result as AlarmNotificationClassification.Ringing
        assertEquals("Wake up", ringing.label)
        assertEquals(0, ringing.snoozeIndex)
        assertEquals(1, ringing.dismissIndex)
    }

    @Test
    fun googleClockUpcomingAlarmDoesNotTriggerRingingButExtractsLabel() {
        val snapshot = AlarmNotificationSnapshot(
            key = "0|com.google.android.deskclock|2|null|100",
            packageName = "com.google.android.deskclock",
            category = "alarm",
            channelId = "alarmLowPriority",
            hasFullScreenIntent = false,
            isInsistent = false,
            title = "Upcoming alarm",
            text = "7:00 AM - Morning Gym",
            actionTitles = listOf("Dismiss"),
        )

        val result = AlarmNotificationClassifier.classify(snapshot)
        assertEquals(AlarmNotificationClassification.Upcoming("Morning Gym"), result)
    }

    @Test
    fun googleClockSnoozingNotificationIsIgnoredToPreventReRingLoop() {
        val snapshot = AlarmNotificationSnapshot(
            key = "0|com.google.android.deskclock|3|null|100",
            packageName = "com.google.android.deskclock",
            category = "alarm",
            channelId = "alarmLowPriority",
            hasFullScreenIntent = false,
            isInsistent = false,
            title = "Snoozing",
            text = "7:10 AM - Wake up",
            actionTitles = listOf("Dismiss"),
        )

        val result = AlarmNotificationClassifier.classify(snapshot)
        assertEquals(AlarmNotificationClassification.Ignored, result)
    }

    @Test
    fun thirdPartyClockWithCategoryAlarmAndFullScreenIntentIsSupported() {
        val snapshot = AlarmNotificationSnapshot(
            key = "0|com.example.customclock|9|null|200",
            packageName = "com.example.customclock",
            category = "alarm",
            channelId = "alerts",
            hasFullScreenIntent = true,
            isInsistent = false,
            title = "Alarm",
            text = "Take medication",
            actionTitles = listOf("Stop", "+10 min"),
        )

        val result = AlarmNotificationClassifier.classify(snapshot)
        assertTrue(result is AlarmNotificationClassification.Ringing)
        val ringing = result as AlarmNotificationClassification.Ringing
        assertEquals("Take medication", ringing.label)
        assertEquals(1, ringing.snoozeIndex)
        assertEquals(0, ringing.dismissIndex)
    }

    @Test
    fun nonEnglishDeskClockFallsBackToPositionalActions() {
        val snapshot = AlarmNotificationSnapshot(
            key = "0|com.google.android.deskclock|4|null|100",
            packageName = "com.google.android.deskclock",
            category = "alarm",
            channelId = "firingAlarms",
            hasFullScreenIntent = true,
            isInsistent = false,
            title = "Alarm",
            text = "7:00 AM",
            actionTitles = listOf("Schlummern", "Aus"),
        )

        val result = AlarmNotificationClassifier.classify(snapshot)
        assertTrue(result is AlarmNotificationClassification.Ringing)
        val ringing = result as AlarmNotificationClassification.Ringing
        assertEquals("Alarm", ringing.label)
        assertEquals(0, ringing.snoozeIndex)
        assertEquals(1, ringing.dismissIndex)
    }

    @Test
    fun singleActionFiringAlarmMapsToDismissOnly() {
        val snapshot = AlarmNotificationSnapshot(
            key = "0|com.example.minimalclock|5|null|300",
            packageName = "com.example.minimalclock",
            category = "alarm",
            channelId = "alarm_alert",
            hasFullScreenIntent = false,
            isInsistent = true,
            title = "Stand up",
            text = "9:00 AM",
            actionTitles = listOf("Done"),
        )

        val result = AlarmNotificationClassifier.classify(snapshot)
        assertTrue(result is AlarmNotificationClassification.Ringing)
        val ringing = result as AlarmNotificationClassification.Ringing
        assertNull(ringing.snoozeIndex)
        assertEquals(0, ringing.dismissIndex)
    }

    @Test
    fun ownPackageNotificationsAreIgnored() {
        val snapshot = AlarmNotificationSnapshot(
            key = "0|it.silleellie.dndsync|1|null|400",
            packageName = "it.silleellie.dndsync",
            category = "alarm",
            channelId = "alarm_ringing",
            hasFullScreenIntent = true,
            isInsistent = true,
            title = "Wake up",
            text = "7:00 AM",
            actionTitles = listOf("Snooze", "Dismiss"),
        )

        assertEquals(AlarmNotificationClassification.Ignored, AlarmNotificationClassifier.classify(snapshot))
    }

    @Test
    fun inPlaceSnoozeTransitionStopsActiveAlarmAndAllowsReRing() {
        AlarmNotificationTracker.clear()
        val key = "0|com.sec.android.app.clockpackage|42|null|100"
        val ringingSnapshot = AlarmNotificationSnapshot(
            key = key,
            packageName = "com.sec.android.app.clockpackage",
            category = "alarm",
            channelId = "firingAlarms",
            hasFullScreenIntent = true,
            isInsistent = true,
            title = "Wake up",
            text = "7:00 AM",
            actionTitles = listOf("Snooze", "Dismiss"),
        )
        val snoozingSnapshot = ringingSnapshot.copy(
            channelId = "alarmLowPriority",
            hasFullScreenIntent = false,
            isInsistent = false,
            title = "Snoozing",
            text = "7:09 AM - Wake up",
            actionTitles = listOf("Dismiss"),
        )

        // Initial ring -> NewRinging
        val first = AlarmNotificationTracker.onSnapshotPosted(ringingSnapshot, nowMs = 1_000L)
        assertTrue(first is AlarmTrackerPostedResult.NewRinging)

        // Duplicate notification update while still ringing -> UpdatedRinging
        val duplicate = AlarmNotificationTracker.onSnapshotPosted(ringingSnapshot, nowMs = 2_000L)
        assertEquals(AlarmTrackerPostedResult.UpdatedRinging, duplicate)

        // Clock app updates the same notification key in-place to "Snoozing" -> StoppedRinging
        val stopped = AlarmNotificationTracker.onSnapshotPosted(snoozingSnapshot, nowMs = 3_000L)
        assertTrue(stopped is AlarmTrackerPostedResult.StoppedRinging)
        assertEquals(key, (stopped as AlarmTrackerPostedResult.StoppedRinging).event.alarmId)

        // 9 minutes later, snoozed alarm rings again under the same key -> NewRinging again
        val reRing = AlarmNotificationTracker.onSnapshotPosted(ringingSnapshot, nowMs = 543_000L)
        assertTrue(reRing is AlarmTrackerPostedResult.NewRinging)

        AlarmNotificationTracker.clear()
    }
}
