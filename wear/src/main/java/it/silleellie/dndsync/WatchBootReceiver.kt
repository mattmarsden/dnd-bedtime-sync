package it.silleellie.dndsync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Restores the silent AlarmManager next-alarm mirror and refreshes the Watch Face Complication
 * after an overnight watch reboot.
 */
class WatchBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Log.d(TAG, "Boot completed; restoring WatchAlarmMirror and refreshing complication")
        WatchAlarmMirror.syncFromPreferences(context)
        NextAlarmComplicationService.requestUpdate(context)
    }

    companion object {
        private const val TAG = "WatchBootReceiver"
    }
}
