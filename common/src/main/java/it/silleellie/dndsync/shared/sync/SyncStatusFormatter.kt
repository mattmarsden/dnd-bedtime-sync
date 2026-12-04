package it.silleellie.dndsync.shared.sync

import java.text.DateFormat
import java.util.Date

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
}
