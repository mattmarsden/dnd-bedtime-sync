package it.silleellie.dndsync

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.content.ContextCompat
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
    private var nextAlarmReceiverRegistered = false

    private val nextAlarmChangedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED) return
            val prefs = PreferenceManager.getDefaultSharedPreferences(this@DNDNotificationService)
            val alarmSync = prefs.getBoolean(
                PreferenceKeys.AlarmSync.key,
                PreferenceKeys.AlarmSync.defaultValue,
            )
            if (!alarmSync) return
            Log.d(TAG, "ACTION_NEXT_ALARM_CLOCK_CHANGED received; publishing alarm state")
            serviceScope.launch {
                PhoneSyncClient.publishAlarmState(this@DNDNotificationService, prefs)
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        registerNextAlarmReceiver()
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        if (prefs.getBoolean(PreferenceKeys.AlarmSync.key, PreferenceKeys.AlarmSync.defaultValue)) {
            serviceScope.launch {
                PhoneSyncClient.publishAlarmState(this@DNDNotificationService, prefs)
            }
        }
    }

    override fun onListenerDisconnected() {
        unregisterNextAlarmReceiver()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        unregisterNextAlarmReceiver()
        AlarmNotificationTracker.clear()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun registerNextAlarmReceiver() {
        if (nextAlarmReceiverRegistered) return
        val filter = IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
        ContextCompat.registerReceiver(
            this,
            nextAlarmChangedReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        nextAlarmReceiverRegistered = true
    }

    private fun unregisterNextAlarmReceiver() {
        if (!nextAlarmReceiverRegistered) return
        try {
            unregisterReceiver(nextAlarmChangedReceiver)
        } catch (e: IllegalArgumentException) {
            Log.d(TAG, "Next-alarm receiver already unregistered")
        }
        nextAlarmReceiverRegistered = false
    }

    private fun isWindDownNotification(sbn: StatusBarNotification): Boolean {
        return sbn.packageName == WELLBEING_PACKAGE &&
            sbn.notification.channelId == WIND_DOWN_CHANNEL
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (isWindDownNotification(sbn)) {
            handleWindDownPosted(sbn)
            return
        }

        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        val alarmSync = prefs.getBoolean(
            PreferenceKeys.AlarmSync.key,
            PreferenceKeys.AlarmSync.defaultValue,
        )
        if (!alarmSync) return

        when (val result = AlarmNotificationTracker.onNotificationPosted(sbn)) {
            is AlarmTrackerPostedResult.NewRinging -> {
                serviceScope.launch {
                    PhoneSyncClient.sendAlarmRing(this@DNDNotificationService, result.event)
                }
            }
            is AlarmTrackerPostedResult.UpcomingLabel -> {
                serviceScope.launch {
                    PhoneSyncClient.publishAlarmState(
                        context = this@DNDNotificationService,
                        prefs = prefs,
                        labelOverride = result.label,
                    )
                }
            }
            is AlarmTrackerPostedResult.StoppedRinging -> {
                serviceScope.launch {
                    PhoneSyncClient.sendAlarmStop(this@DNDNotificationService, result.event)
                    PhoneSyncClient.publishAlarmState(this@DNDNotificationService, prefs)
                }
            }
            AlarmTrackerPostedResult.UpdatedRinging,
            AlarmTrackerPostedResult.Ignored,
            -> Unit
        }
    }

    private fun handleWindDownPosted(sbn: StatusBarNotification) {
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
        if (isWindDownNotification(sbn)) {
            handleWindDownRemoved()
            return
        }

        val stopEvent = AlarmNotificationTracker.onNotificationRemoved(sbn.key)
        if (stopEvent != null) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(this)
            serviceScope.launch {
                PhoneSyncClient.sendAlarmStop(this@DNDNotificationService, stopEvent)
                if (prefs.getBoolean(PreferenceKeys.AlarmSync.key, PreferenceKeys.AlarmSync.defaultValue)) {
                    PhoneSyncClient.publishAlarmState(this@DNDNotificationService, prefs)
                }
            }
        }
    }

    private fun handleWindDownRemoved() {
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
