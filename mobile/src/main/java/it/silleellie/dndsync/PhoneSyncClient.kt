package it.silleellie.dndsync

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import it.silleellie.dndsync.shared.SyncMetaKeys
import it.silleellie.dndsync.shared.sync.PhoneSyncState
import it.silleellie.dndsync.shared.sync.SyncConfig
import it.silleellie.dndsync.shared.sync.SyncPaths
import it.silleellie.dndsync.shared.sync.SyncValues
import kotlinx.coroutines.tasks.await

object PhoneSyncClient {
    private const val TAG = "PhoneSyncClient"

    suspend fun publishConfig(context: Context, prefs: SharedPreferences): Boolean {
        return try {
            val now = System.currentTimeMillis()
            val config = SyncConfig.fromPreferences(prefs, updatedAtMs = now)
            val request = PutDataMapRequest.create(SyncPaths.CONFIG_PATH).apply {
                config.writeTo(dataMap)
            }.asPutDataRequest().setUrgent()

            Wearable.getDataClient(context).putDataItem(request).await()
            Log.d(TAG, "Published SyncConfig: $config")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to publish SyncConfig", e)
            false
        }
    }

    suspend fun publishPhoneState(
        context: Context,
        prefs: SharedPreferences,
        dndFilter: Int? = null,
        bedtimeState: Int? = null,
        forceTimestamp: Boolean = false,
    ): Boolean {
        return try {
            val now = System.currentTimeMillis()
            val localNodeId = try {
                Wearable.getNodeClient(context).localNode.await().id
            } catch (e: Exception) {
                Log.w(TAG, "Could not resolve local node ID", e)
                ""
            }

            val prevDnd = prefs.getInt(SyncMetaKeys.LAST_PHONE_DND_FILTER, SyncValues.UNSET)
            val prevDndTs = prefs.getLong(SyncMetaKeys.LAST_PHONE_DND_TS, 0L)
            val prevBedtime = prefs.getInt(SyncMetaKeys.LAST_PHONE_BEDTIME_STATE, SyncValues.UNSET)
            val prevBedtimeTs = prefs.getLong(SyncMetaKeys.LAST_PHONE_BEDTIME_TS, 0L)

            val resolvedDnd = dndFilter ?: prevDnd
            val resolvedDndTs = when {
                dndFilter != null -> now
                forceTimestamp && SyncValues.isValidDndFilter(resolvedDnd) -> now
                else -> prevDndTs
            }

            val resolvedBedtime = bedtimeState ?: prevBedtime
            val resolvedBedtimeTs = when {
                bedtimeState != null -> now
                forceTimestamp && SyncValues.isValidBedtimeState(resolvedBedtime) -> now
                else -> prevBedtimeTs
            }

            val state = PhoneSyncState(
                dndFilter = resolvedDnd,
                dndUpdatedAtMs = resolvedDndTs,
                bedtimeState = resolvedBedtime,
                bedtimeUpdatedAtMs = resolvedBedtimeTs,
                originNodeId = localNodeId,
            )

            prefs.edit()
                .putInt(SyncMetaKeys.LAST_PHONE_DND_FILTER, state.dndFilter)
                .putLong(SyncMetaKeys.LAST_PHONE_DND_TS, state.dndUpdatedAtMs)
                .putInt(SyncMetaKeys.LAST_PHONE_BEDTIME_STATE, state.bedtimeState)
                .putLong(SyncMetaKeys.LAST_PHONE_BEDTIME_TS, state.bedtimeUpdatedAtMs)
                .putLong(SyncMetaKeys.LAST_SYNCED_AT_MS, now)
                .apply()

            val request = PutDataMapRequest.create(SyncPaths.PHONE_STATE_PATH).apply {
                state.writeTo(dataMap)
            }.asPutDataRequest().setUrgent()

            Wearable.getDataClient(context).putDataItem(request).await()
            Log.d(TAG, "Published PhoneSyncState: $state")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to publish PhoneSyncState", e)
            false
        }
    }

    suspend fun requestPeerSync(context: Context) {
        try {
            val capabilityInfo = Wearable.getCapabilityClient(context)
                .getCapability(SyncPaths.CAPABILITY_NAME, CapabilityClient.FILTER_REACHABLE)
                .await()
            val messageClient = Wearable.getMessageClient(context)
            for (node in capabilityInfo.nodes) {
                messageClient.sendMessage(node.id, SyncPaths.SYNC_REQUEST_PATH, byteArrayOf()).await()
            }
        } catch (e: Exception) {
            Log.d(TAG, "Best-effort peer sync request skipped: ${e.message}")
        }
    }
}
