package it.silleellie.dndsync

import android.app.NotificationManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.util.Log
import androidx.core.content.getSystemService
import androidx.preference.PreferenceManager
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import it.silleellie.dndsync.shared.PreferenceKeys
import it.silleellie.dndsync.shared.SyncMetaKeys
import it.silleellie.dndsync.shared.sync.AlarmRingEvent
import it.silleellie.dndsync.shared.sync.AlarmStopEvent
import it.silleellie.dndsync.shared.sync.PhoneAlarmState
import it.silleellie.dndsync.shared.sync.PhoneSyncState
import it.silleellie.dndsync.shared.sync.SyncConfig
import it.silleellie.dndsync.shared.sync.SyncEchoGuard
import it.silleellie.dndsync.shared.sync.SyncPaths
import it.silleellie.dndsync.shared.sync.SyncValues
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class DNDSyncListenerService : WearableListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val configs = mutableListOf<SyncConfig>()
        val phoneStates = mutableListOf<PhoneSyncState>()
        val alarmStates = mutableListOf<PhoneAlarmState>()

        for (event in dataEvents) {
            if (event.type != DataEvent.TYPE_CHANGED) continue
            val path = event.dataItem.uri.path ?: continue
            val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
            when (path) {
                SyncPaths.CONFIG_PATH -> configs.add(SyncConfig.fromDataMap(dataMap))
                SyncPaths.PHONE_STATE_PATH -> phoneStates.add(PhoneSyncState.fromDataMap(dataMap))
                SyncPaths.ALARM_STATE_PATH -> alarmStates.add(PhoneAlarmState.fromDataMap(dataMap))
            }
        }

        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        for (config in configs) {
            Log.d(TAG, "Caching synced config from phone: $config")
            config.writeToPreferences(prefs)
            prefs.edit().putLong(SyncMetaKeys.LAST_SYNCED_AT_MS, System.currentTimeMillis()).apply()

            if (!config.alarmSync) {
                WatchAlarmMirror.cancel(this)
                WatchAlarmService.stopFromPhone(this, "")
            } else {
                WatchAlarmMirror.syncFromPreferences(this)
            }
            NextAlarmComplicationService.requestUpdate(this)
        }

        for (phoneState in phoneStates) {
            applyPhoneState(phoneState)
        }

        for (alarmState in alarmStates) {
            applyPhoneAlarmState(prefs, alarmState)
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            SyncPaths.SYNC_REQUEST_PATH -> {
                Log.d(TAG, "Received sync request from phone")
                val prefs = PreferenceManager.getDefaultSharedPreferences(this)
                val syncToPhone = prefs.getBoolean(
                    PreferenceKeys.WatchDndSync.key,
                    PreferenceKeys.WatchDndSync.defaultValue,
                )
                if (syncToPhone) {
                    val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                    val currentFilter = notificationManager.currentInterruptionFilter
                    serviceScope.launch {
                        WatchSyncClient.publishWatchDndState(
                            context = this@DNDSyncListenerService,
                            prefs = prefs,
                            dndFilter = currentFilter,
                        )
                    }
                } else {
                    prefs.edit().putLong(SyncMetaKeys.LAST_SYNCED_AT_MS, System.currentTimeMillis()).apply()
                }
            }
            SyncPaths.ALARM_RING_PATH -> {
                val ringEvent = AlarmRingEvent.fromByteArray(messageEvent.data)
                if (ringEvent == null) {
                    Log.w(TAG, "Received malformed alarm ring payload")
                    return
                }
                Log.d(TAG, "Received alarm ring from phone: $ringEvent")
                WatchAlarmService.startRinging(this, ringEvent)
            }
            SyncPaths.ALARM_STOP_PATH -> {
                val stopEvent = AlarmStopEvent.fromByteArray(messageEvent.data)
                Log.d(TAG, "Received alarm stop from phone: $stopEvent")
                WatchAlarmService.stopFromPhone(this, stopEvent?.alarmId.orEmpty())
            }
            else -> super.onMessageReceived(messageEvent)
        }
    }

    private fun applyPhoneAlarmState(
        prefs: android.content.SharedPreferences,
        alarmState: PhoneAlarmState,
    ) {
        val lastUpdatedAtMs = prefs.getLong(SyncMetaKeys.LAST_ALARM_UPDATED_AT_MS, 0L)
        if (alarmState.updatedAtMs in 1L until lastUpdatedAtMs) {
            Log.d(TAG, "Ignoring stale PhoneAlarmState (${alarmState.updatedAtMs} < $lastUpdatedAtMs)")
            return
        }
        Log.d(TAG, "Applying PhoneAlarmState: $alarmState")
        val now = System.currentTimeMillis()
        prefs.edit()
            .putLong(SyncMetaKeys.NEXT_ALARM_TRIGGER_MS, alarmState.nextAlarmTriggerAtMs)
            .putString(SyncMetaKeys.NEXT_ALARM_LABEL, alarmState.nextAlarmLabel)
            .putString(SyncMetaKeys.NEXT_ALARM_PACKAGE, alarmState.nextAlarmPackage)
            .putLong(SyncMetaKeys.LAST_ALARM_UPDATED_AT_MS, alarmState.updatedAtMs)
            .putLong(SyncMetaKeys.LAST_SYNCED_AT_MS, now)
            .apply()

        val alarmSyncEnabled = prefs.getBoolean(
            PreferenceKeys.AlarmSync.key,
            PreferenceKeys.AlarmSync.defaultValue,
        )
        WatchAlarmMirror.sync(this, alarmState.nextAlarmTriggerAtMs, alarmSyncEnabled)
        NextAlarmComplicationService.requestUpdate(this)
    }

    private fun applyPhoneState(phoneState: PhoneSyncState) {
        Log.d(TAG, "Applying PhoneSyncState: $phoneState")
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val editor = prefs.edit()
        var didMutate = false

        // 1. Evaluate DND independently
        val lastProcessedDndTs = prefs.getLong(SyncMetaKeys.LAST_PROCESSED_PHONE_DND_TS, 0L)
        if (SyncValues.isValidDndFilter(phoneState.dndFilter) &&
            phoneState.dndUpdatedAtMs > lastProcessedDndTs
        ) {
            val currentDndState = notificationManager.currentInterruptionFilter
            if (phoneState.dndFilter != currentDndState) {
                if (changeDndSetting(notificationManager, phoneState.dndFilter)) {
                    didMutate = true
                }
            }
            editor.putLong(SyncMetaKeys.LAST_PROCESSED_PHONE_DND_TS, phoneState.dndUpdatedAtMs)
        }

        // 2. Evaluate Bedtime independently (never short-circuited by DND equality)
        val lastProcessedBedtimeTs = prefs.getLong(SyncMetaKeys.LAST_PROCESSED_PHONE_BEDTIME_TS, 0L)
        if (SyncValues.isValidBedtimeState(phoneState.bedtimeState) &&
            phoneState.bedtimeUpdatedAtMs > lastProcessedBedtimeTs
        ) {
            val currentBedtimeState = WatchSyncClient.readBedtimeState(this)
            if (phoneState.bedtimeState != currentBedtimeState) {
                // Mirror native watch behavior: toggling Bedtime also toggles DND.
                val linkedDnd = if (phoneState.bedtimeState == SyncValues.BEDTIME_ON) {
                    SyncValues.DND_PRIORITY
                } else {
                    SyncValues.DND_OFF
                }
                changeDndSetting(notificationManager, linkedDnd)

                if (changeBedtimeSetting(phoneState.bedtimeState)) {
                    Log.d(TAG, "Bedtime mode set to ${phoneState.bedtimeState}")
                    didMutate = true
                } else {
                    Log.w(TAG, "Bedtime mode toggle failed")
                }
            }
            editor.putLong(SyncMetaKeys.LAST_PROCESSED_PHONE_BEDTIME_TS, phoneState.bedtimeUpdatedAtMs)
        }

        editor.putLong(SyncMetaKeys.LAST_SYNCED_AT_MS, System.currentTimeMillis())
        editor.apply()

        val vibrateEnabled = prefs.getBoolean(
            PreferenceKeys.WatchVibrate.key,
            PreferenceKeys.WatchVibrate.defaultValue,
        )
        if (didMutate && vibrateEnabled) {
            vibrate()
        }
    }

    private fun changeDndSetting(notificationManager: NotificationManager, newFilter: Int): Boolean {
        return if (notificationManager.isNotificationPolicyAccessGranted) {
            SyncEchoGuard.instance.recordRemoteDnd(newFilter)
            notificationManager.setInterruptionFilter(newFilter)
            Log.d(TAG, "Watch DND set to $newFilter")
            true
        } else {
            Log.w(TAG, "Attempting to set watch DND but notification policy access not granted")
            false
        }
    }

    private fun changeBedtimeSetting(newSetting: Int): Boolean {
        return try {
            SyncEchoGuard.instance.recordRemoteBedtime(newSetting)
            val bedtimeKey = WatchSyncClient.getBedtimeSettingName()
            val bedtimeModeSuccess = Settings.Global.putInt(
                applicationContext.contentResolver,
                bedtimeKey,
                newSetting,
            )
            val zenModeSuccess = Settings.Global.putInt(
                applicationContext.contentResolver,
                "zen_mode",
                newSetting,
            )
            bedtimeModeSuccess && zenModeSuccess
        } catch (e: SecurityException) {
            Log.w(TAG, "WRITE_SECURE_SETTINGS not granted; cannot toggle bedtime mode", e)
            false
        }
    }

    private fun vibrate() {
        val vibrator = getSystemService<Vibrator>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(100)
        }
    }

    companion object {
        private const val TAG = "DNDSyncListenerService"
    }
}
