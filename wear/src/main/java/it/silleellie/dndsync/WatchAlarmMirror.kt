package it.silleellie.dndsync

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.preference.PreferenceManager
import it.silleellie.dndsync.shared.PreferenceKeys
import it.silleellie.dndsync.shared.SyncMetaKeys

/**
 * Mirrors the phone's next scheduled alarm time into the watch's system AlarmManager via
 * setAlarmClock() using a silent no-op receiver.
 *
 * Benefits:
 * 1. Populates AlarmManager.getNextAlarmClock() for Watch Face Format watch faces and watch apps.
 * 2. Exits Deep Doze right at alarm time so incoming /dnd-sync/alarm/ring messages arrive with
 *    minimal Bluetooth latency.
 * 3. Never causes phantom ringing because the receiver is intentionally a no-op; the phone's
 *    real-time /dnd-sync/alarm/ring message remains the single source of truth for ringing.
 */
object WatchAlarmMirror {
    private const val TAG = "WatchAlarmMirror"
    private const val MIRROR_REQUEST_CODE = 4201
    private const val SHOW_INTENT_REQUEST_CODE = 4202
    private const val MIN_LEAD_TIME_MS = 5_000L

    fun syncFromPreferences(context: Context) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val alarmSync = prefs.getBoolean(
            PreferenceKeys.AlarmSync.key,
            PreferenceKeys.AlarmSync.defaultValue,
        )
        val triggerAtMs = prefs.getLong(SyncMetaKeys.NEXT_ALARM_TRIGGER_MS, 0L)
        sync(context, triggerAtMs, alarmSync)
    }

    fun sync(context: Context, triggerAtMs: Long, alarmSyncEnabled: Boolean) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val operation = buildNoOpPendingIntent(context)

        if (!alarmSyncEnabled || triggerAtMs <= System.currentTimeMillis() + MIN_LEAD_TIME_MS) {
            cancel(context)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            Log.w(TAG, "Exact alarm permission unavailable; skipping watch AlarmManager mirror")
            return
        }

        try {
            val showIntent = PendingIntent.getActivity(
                context,
                SHOW_INTENT_REQUEST_CODE,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val info = AlarmManager.AlarmClockInfo(triggerAtMs, showIntent)
            alarmManager.setAlarmClock(info, operation)
            Log.d(TAG, "Mirrored next phone alarm into watch AlarmManager for $triggerAtMs")
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException mirroring next alarm into watch AlarmManager", e)
        } catch (e: Exception) {
            Log.e(TAG, "Failed mirroring next alarm into watch AlarmManager", e)
        }
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val operation = buildNoOpPendingIntent(context)
        alarmManager.cancel(operation)
        Log.d(TAG, "Canceled watch AlarmManager mirror")
    }

    private fun buildNoOpPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MirrorAlarmNoOpReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            MIRROR_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
