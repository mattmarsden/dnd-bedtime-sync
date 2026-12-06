package it.silleellie.dndsync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Silent receiver for WatchAlarmMirror's setAlarmClock() entry.
 * Intentionally does NOT start ringing — the phone's /dnd-sync/alarm/ring message is the
 * source of truth — but refreshes the Watch Face Complication once the scheduled time passes.
 */
class MirrorAlarmNoOpReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "Mirrored alarm time reached; refreshing complication")
        NextAlarmComplicationService.requestUpdate(context)
    }

    companion object {
        private const val TAG = "MirrorAlarmNoOpReceiver"
    }
}
