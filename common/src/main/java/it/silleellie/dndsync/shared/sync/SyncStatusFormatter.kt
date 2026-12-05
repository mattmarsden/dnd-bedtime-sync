package it.silleellie.dndsync.shared.sync

import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object SyncStatusFormatter {
    private const val JUST_NOW_WINDOW_MS = 60_000L

    fun formatLastSynced(
        lastSyncedAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        timeFormatter: (Long) -> String = { ts ->
            DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(ts))
        },
    ): String {
        if (lastSyncedAtMs <= 0L) return "Not synced yet"
        val elapsed = nowMs - lastSyncedAtMs
        return if (elapsed in 0L until JUST_NOW_WINDOW_MS) {
            "Synced just now"
        } else {
            "Synced ${timeFormatter(lastSyncedAtMs)}"
        }
    }

    fun formatNextAlarmShort(
        triggerAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        timeFormatter: (Long) -> String = { ts ->
            DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(ts))
        },
    ): String {
        if (triggerAtMs <= nowMs) return "No alarm"
        return timeFormatter(triggerAtMs)
    }

    fun formatNextAlarm(
        triggerAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        locale: Locale = Locale.getDefault(),
        timeFormatter: (Long) -> String = { ts ->
            DateFormat.getTimeInstance(DateFormat.SHORT, locale).apply {
                this.timeZone = timeZone
            }.format(Date(ts))
        },
    ): String {
        if (triggerAtMs <= nowMs) return "No alarm set"

        val nowCal = Calendar.getInstance(timeZone, locale).apply { timeInMillis = nowMs }
        val targetCal = Calendar.getInstance(timeZone, locale).apply { timeInMillis = triggerAtMs }
        val timeText = timeFormatter(triggerAtMs)

        val sameYear = nowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR)
        val dayDelta = if (sameYear) {
            targetCal.get(Calendar.DAY_OF_YEAR) - nowCal.get(Calendar.DAY_OF_YEAR)
        } else {
            val tomorrowCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
            if (tomorrowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR) &&
                tomorrowCal.get(Calendar.DAY_OF_YEAR) == targetCal.get(Calendar.DAY_OF_YEAR)
            ) {
                1
            } else {
                2
            }
        }

        return when (dayDelta) {
            0 -> "Today · $timeText"
            1 -> "Tomorrow · $timeText"
            else -> {
                val dayName = SimpleDateFormat("EEE", locale).apply {
                    this.timeZone = timeZone
                }.format(Date(triggerAtMs))
                "$dayName · $timeText"
            }
        }
    }
}
