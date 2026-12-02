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
import it.silleellie.dndsync.shared.sync.SyncPaths
import it.silleellie.dndsync.shared.sync.SyncValues
import it.silleellie.dndsync.shared.sync.WatchSyncState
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
        return try {
            val capabilityInfo = Wearable.getCapabilityClient(context)
                .getCapability(SyncPaths.CAPABILITY_NAME, CapabilityClient.FILTER_REACHABLE)
                .await()
            if (capabilityInfo.nodes.isEmpty()) {
                Log.d(TAG, "No reachable phone nodes for sync request")
                return false
            }
            val messageClient = Wearable.getMessageClient(context)
            for (node in capabilityInfo.nodes) {
                messageClient.sendMessage(node.id, SyncPaths.SYNC_REQUEST_PATH, byteArrayOf()).await()
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to request sync from phone", e)
            false
        }
    }
}
