package it.silleellie.dndsync

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import it.silleellie.dndsync.shared.SyncMetaKeys
import it.silleellie.dndsync.shared.sync.AlarmAction
import it.silleellie.dndsync.shared.sync.AlarmActionCommand
import it.silleellie.dndsync.shared.sync.SyncPaths
import it.silleellie.dndsync.shared.sync.SyncValues
import it.silleellie.dndsync.shared.sync.WatchSyncState
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await

object WatchSyncClient {
    private const val TAG = "WatchSyncClient"

    fun getBedtimeSettingName(): String {
        return if (Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
            "setting_bedtime_mode_running_state"
        } else {
            "bedtime_mode"
        }
    }

    fun readBedtimeState(context: Context): Int {
        return try {
            Settings.Global.getInt(context.contentResolver, getBedtimeSettingName(), SyncValues.UNSET)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read bedtime setting", e)
            SyncValues.UNSET
        }
    }

    suspend fun publishWatchDndState(
        context: Context,
        prefs: SharedPreferences,
        dndFilter: Int,
    ): Boolean {
        return try {
            val now = System.currentTimeMillis()
            val localNodeId = try {
                Wearable.getNodeClient(context).localNode.await().id
            } catch (e: Exception) {
                Log.w(TAG, "Could not resolve local node ID", e)
                ""
            }

            val state = WatchSyncState(
                dndFilter = dndFilter,
                dndUpdatedAtMs = now,
                originNodeId = localNodeId,
            )

            val request = PutDataMapRequest.create(SyncPaths.WATCH_STATE_PATH).apply {
                state.writeTo(dataMap)
            }.asPutDataRequest().setUrgent()

            Wearable.getDataClient(context).putDataItem(request).await()
            prefs.edit().putLong(SyncMetaKeys.LAST_SYNCED_AT_MS, now).apply()
            Log.d(TAG, "Published WatchSyncState: $state")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to publish WatchSyncState", e)
            false
        }
    }

    suspend fun requestPhoneSync(context: Context): Boolean {
        return sendMessageToPhone(context, SyncPaths.SYNC_REQUEST_PATH, byteArrayOf())
    }

    suspend fun sendAlarmAction(
        context: Context,
        alarmId: String,
        action: AlarmAction,
        maxAttempts: Int = 3,
    ): Boolean {
        val payload = AlarmActionCommand(
            alarmId = alarmId,
            action = action,
            sentAtMs = System.currentTimeMillis(),
        ).toByteArray()

        repeat(maxAttempts) { attempt ->
            if (sendMessageToPhone(context, SyncPaths.ALARM_ACTION_PATH, payload)) {
                return true
            }
            if (attempt < maxAttempts - 1) {
                delay(500L)
            }
        }
        return false
    }

    private suspend fun sendMessageToPhone(
        context: Context,
        path: String,
        payload: ByteArray,
    ): Boolean {
        return try {
            val capabilityNodes = try {
                Wearable.getCapabilityClient(context)
                    .getCapability(SyncPaths.CAPABILITY_NAME, CapabilityClient.FILTER_REACHABLE)
                    .await()
                    .nodes
                    .map { it.id }
            } catch (e: Exception) {
                Log.w(TAG, "Capability lookup failed for $path: ${e.message}")
                emptyList()
            }

            val targetNodeIds = capabilityNodes.ifEmpty {
                Wearable.getNodeClient(context).connectedNodes.await().map { it.id }
            }

            if (targetNodeIds.isEmpty()) {
                Log.d(TAG, "No reachable phone nodes for $path")
                return false
            }

            val messageClient = Wearable.getMessageClient(context)
            var sentAny = false
            for (nodeId in targetNodeIds) {
                try {
                    messageClient.sendMessage(nodeId, path, payload).await()
                    sentAny = true
                } catch (e: Exception) {
                    Log.w(TAG, "Failed sending $path to phone node=$nodeId: ${e.message}")
                }
            }
            sentAny
        } catch (e: Exception) {
            Log.e(TAG, "Failed sending $path to phone", e)
            false
        }
    }
}
