package it.silleellie.dndsync

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.preference.PreferenceManager
import it.silleellie.dndsync.shared.PreferenceKeys
import it.silleellie.dndsync.shared.SyncMetaKeys
import it.silleellie.dndsync.shared.sync.SyncEchoGuard
import it.silleellie.dndsync.shared.sync.SyncValues
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class DNDNotificationService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun isWindDownNotification(sbn: StatusBarNotification): Boolean {
        return sbn.packageName == WELLBEING_PACKAGE &&
            sbn.notification.channelId == WIND_DOWN_CHANNEL
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!isWindDownNotification(sbn)) return

        val actions = sbn.notification.actions
        val actionCount = actions?.size ?: 0
        val newBedtimeState = when (actionCount) {
            // 2 actions ("Pause" and "Turn off") => Bedtime is active
            2 -> SyncValues.BEDTIME_ON
            // 1 action ("Resume bedtime") => Bedtime is paused
            1 -> SyncValues.BEDTIME_OFF
            else -> return
        }

        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        prefs.edit().putInt(SyncMetaKeys.LAST_PHONE_BEDTIME_STATE, newBedtimeState).apply()

        val syncBedtime = prefs.getBoolean(
            PreferenceKeys.BedtimeSync.key,
            PreferenceKeys.BedtimeSync.defaultValue,
        )
        if (!syncBedtime) return

        Log.d(TAG, "Bedtime mode changed via notification: $newBedtimeState")
        serviceScope.launch {
            PhoneSyncClient.publishPhoneState(
                context = this@DNDNotificationService,
                prefs = prefs,
                bedtimeState = newBedtimeState,
            )
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (!isWindDownNotification(sbn)) return

        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        prefs.edit().putInt(SyncMetaKeys.LAST_PHONE_BEDTIME_STATE, SyncValues.BEDTIME_OFF).apply()

        val syncBedtime = prefs.getBoolean(
            PreferenceKeys.BedtimeSync.key,
            PreferenceKeys.BedtimeSync.defaultValue,
        )
        if (!syncBedtime) return

        Log.d(TAG, "Bedtime notification removed -> bedtime OFF")
        serviceScope.launch {
            PhoneSyncClient.publishPhoneState(
                context = this@DNDNotificationService,
                prefs = prefs,
                bedtimeState = SyncValues.BEDTIME_OFF,
            )
        }
    }

    override fun onInterruptionFilterChanged(interruptionFilter: Int) {
        Log.d(TAG, "Interruption filter changed to $interruptionFilter")

        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        prefs.edit().putInt(SyncMetaKeys.LAST_PHONE_DND_FILTER, interruptionFilter).apply()

        if (SyncEchoGuard.instance.shouldSuppressDnd(interruptionFilter)) {
            Log.d(TAG, "Suppressing DND echo for filter=$interruptionFilter")
            return
        }

        val syncDnd = prefs.getBoolean(
            PreferenceKeys.DndSync.key,
            PreferenceKeys.DndSync.defaultValue,
        )
        if (!syncDnd) return

        val dndAsBedtime = prefs.getBoolean(
            PreferenceKeys.DndAsBedtime.key,
            PreferenceKeys.DndAsBedtime.defaultValue,
        )
        val derivedBedtime = if (dndAsBedtime && SyncValues.isValidDndFilter(interruptionFilter)) {
            if (SyncValues.isDndActive(interruptionFilter)) SyncValues.BEDTIME_ON else SyncValues.BEDTIME_OFF
        } else {
            null
        }

        if (derivedBedtime != null) {
            prefs.edit().putInt(SyncMetaKeys.LAST_PHONE_BEDTIME_STATE, derivedBedtime).apply()
        }

        serviceScope.launch {
            PhoneSyncClient.publishPhoneState(
                context = this@DNDNotificationService,
                prefs = prefs,
                dndFilter = interruptionFilter,
                bedtimeState = derivedBedtime,
            )
        }
    }

    companion object {
        private const val TAG = "DNDNotificationService"
        private const val WELLBEING_PACKAGE = "com.google.android.apps.wellbeing"
        private const val WIND_DOWN_CHANNEL = "wind_down_notifications"
    }
}
