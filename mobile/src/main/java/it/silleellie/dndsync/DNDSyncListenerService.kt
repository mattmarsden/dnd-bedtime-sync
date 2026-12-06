package it.silleellie.dndsync

import android.app.NotificationManager
import android.util.Log
import androidx.preference.PreferenceManager
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import it.silleellie.dndsync.shared.PreferenceKeys
import it.silleellie.dndsync.shared.SyncMetaKeys
import it.silleellie.dndsync.shared.sync.AlarmActionCommand
import it.silleellie.dndsync.shared.sync.SyncEchoGuard
import it.silleellie.dndsync.shared.sync.SyncPaths
import it.silleellie.dndsync.shared.sync.SyncValues
import it.silleellie.dndsync.shared.sync.WatchSyncState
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
        val watchStates = mutableListOf<WatchSyncState>()
        for (event in dataEvents) {
            if (event.type == DataEvent.TYPE_CHANGED &&
                event.dataItem.uri.path == SyncPaths.WATCH_STATE_PATH
            ) {
                val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                watchStates.add(WatchSyncState.fromDataMap(dataMap))
            }
        }

        for (watchState in watchStates) {
            handleWatchState(watchState)
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            SyncPaths.SYNC_REQUEST_PATH -> {
                Log.d(TAG, "Received sync request from watch")
                val prefs = PreferenceManager.getDefaultSharedPreferences(this)
                val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                val currentFilter = notificationManager.currentInterruptionFilter
                serviceScope.launch {
                    PhoneSyncClient.publishConfig(this@DNDSyncListenerService, prefs)
                    PhoneSyncClient.publishPhoneState(
                        context = this@DNDSyncListenerService,
                        prefs = prefs,
                        dndFilter = currentFilter,
                        forceTimestamp = true,
                    )
                    PhoneSyncClient.publishAlarmState(this@DNDSyncListenerService, prefs)
                }
            }
            SyncPaths.ALARM_ACTION_PATH -> {
                val prefs = PreferenceManager.getDefaultSharedPreferences(this)
                val alarmSync = prefs.getBoolean(
                    PreferenceKeys.AlarmSync.key,
                    PreferenceKeys.AlarmSync.defaultValue,
                )
                if (!alarmSync) {
                    Log.d(TAG, "Ignoring watch alarm action because alarm sync is disabled")
                    return
                }
                val command = AlarmActionCommand.fromByteArray(messageEvent.data)
                if (command == null) {
                    Log.w(TAG, "Received malformed alarm action payload from watch")
                    return
                }
                if (!command.isFresh()) {
                    Log.w(TAG, "Ignoring stale alarm action command sentAtMs=${command.sentAtMs}")
                    return
                }
                Log.d(TAG, "Received alarm action from watch: ${command.action} for ${command.alarmId}")
                val executed = AlarmNotificationTracker.executeAction(this, command)
                if (!executed) {
                    Log.w(TAG, "Could not execute watch alarm action=${command.action}")
                }
            }
            else -> super.onMessageReceived(messageEvent)
        }
    }

    private fun handleWatchState(watchState: WatchSyncState) {
        Log.d(TAG, "Received watch state: $watchState")

        if (!SyncValues.isValidDndFilter(watchState.dndFilter)) {
            Log.w(TAG, "Ignoring invalid watch DND filter: ${watchState.dndFilter}")
            return
        }

        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        val lastProcessedTs = prefs.getLong(SyncMetaKeys.LAST_PROCESSED_WATCH_DND_TS, 0L)
        if (watchState.dndUpdatedAtMs in 1L..lastProcessedTs) {
            Log.d(TAG, "Ignoring stale watch DND state (${watchState.dndUpdatedAtMs} <= $lastProcessedTs)")
            return
        }

        val shouldSync = prefs.getBoolean(
            PreferenceKeys.WatchDndSync.key,
            PreferenceKeys.WatchDndSync.defaultValue,
        )
        if (!shouldSync) {
            Log.d(TAG, "Watch-to-phone DND sync disabled; ignoring")
            return
        }

        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val currentDndState = notificationManager.currentInterruptionFilter
        val now = System.currentTimeMillis()

        if (currentDndState != watchState.dndFilter) {
            if (notificationManager.isNotificationPolicyAccessGranted) {
                SyncEchoGuard.instance.recordRemoteDnd(watchState.dndFilter)
                notificationManager.setInterruptionFilter(watchState.dndFilter)
                Log.d(TAG, "Phone DND set to ${watchState.dndFilter}")
            } else {
                Log.w(TAG, "Cannot set phone DND: notification policy access not granted")
                return
            }
        }

        prefs.edit()
            .putLong(SyncMetaKeys.LAST_PROCESSED_WATCH_DND_TS, watchState.dndUpdatedAtMs)
            .putInt(SyncMetaKeys.LAST_PHONE_DND_FILTER, watchState.dndFilter)
            .putLong(SyncMetaKeys.LAST_SYNCED_AT_MS, now)
            .apply()
    }

    companion object {
        private const val TAG = "DNDSyncListenerService"
    }
}
