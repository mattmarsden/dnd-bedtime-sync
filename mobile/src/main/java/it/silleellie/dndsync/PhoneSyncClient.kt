package it.silleellie.dndsync

import android.app.AlarmManager
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import it.silleellie.dndsync.shared.PreferenceKeys
import it.silleellie.dndsync.shared.SyncMetaKeys
import it.silleellie.dndsync.shared.sync.AlarmRingEvent
import it.silleellie.dndsync.shared.sync.AlarmStopEvent
import it.silleellie.dndsync.shared.sync.PhoneAlarmState
import it.silleellie.dndsync.shared.sync.PhoneSyncState
import it.silleellie.dndsync.shared.sync.SyncConfig
import it.silleellie.dndsync.shared.sync.SyncPaths
import it.silleellie.dndsync.shared.sync.SyncValues
import kotlinx.coroutines.tasks.await

object PhoneSyncClient {
    private const val TAG = "PhoneSyncClient"
    private val IGNORED_NEXT_ALARM_PACKAGES = setOf(
        "net.dinglisch.android.taskerm",
    )

    data class NextAlarmSnapshot(
        val triggerAtMs: Long,
        val packageName: String,
    )

    fun readNextAlarmClock(context: Context): NextAlarmSnapshot {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return NextAlarmSnapshot(0L, "")
        val info = alarmManager.nextAlarmClock ?: return NextAlarmSnapshot(0L, "")
        val pkg = info.showIntent?.creatorPackage.orEmpty()
        if (pkg in IGNORED_NEXT_ALARM_PACKAGES) {
            return NextAlarmSnapshot(0L, "")
        }
        return NextAlarmSnapshot(triggerAtMs = info.triggerTime, packageName = pkg)
    }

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
            val localNodeId = resolveLocalNodeId(context)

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

    suspend fun publishAlarmState(
        context: Context,
        prefs: SharedPreferences,
        labelOverride: String? = null,
    ): Boolean {
        val alarmSyncEnabled = prefs.getBoolean(
            PreferenceKeys.AlarmSync.key,
            PreferenceKeys.AlarmSync.defaultValue,
        )
        if (!alarmSyncEnabled) {
            return clearAlarmState(context, prefs)
        }

        return try {
            val now = System.currentTimeMillis()
            val localNodeId = resolveLocalNodeId(context)
            val nextAlarm = readNextAlarmClock(context)
            val prevTrigger = prefs.getLong(SyncMetaKeys.NEXT_ALARM_TRIGGER_MS, 0L)
            val prevLabel = prefs.getString(SyncMetaKeys.NEXT_ALARM_LABEL, "") ?: ""

            val resolvedLabel = when {
                nextAlarm.triggerAtMs <= 0L -> ""
                !labelOverride.isNullOrBlank() -> labelOverride.trim()
                nextAlarm.triggerAtMs == prevTrigger -> prevLabel
                else -> ""
            }

            val state = PhoneAlarmState(
                nextAlarmTriggerAtMs = nextAlarm.triggerAtMs,
                nextAlarmLabel = resolvedLabel,
                nextAlarmPackage = nextAlarm.packageName,
                updatedAtMs = now,
                originNodeId = localNodeId,
            )

            prefs.edit()
                .putLong(SyncMetaKeys.NEXT_ALARM_TRIGGER_MS, state.nextAlarmTriggerAtMs)
                .putString(SyncMetaKeys.NEXT_ALARM_LABEL, state.nextAlarmLabel)
                .putString(SyncMetaKeys.NEXT_ALARM_PACKAGE, state.nextAlarmPackage)
                .putLong(SyncMetaKeys.LAST_ALARM_UPDATED_AT_MS, now)
                .putLong(SyncMetaKeys.LAST_SYNCED_AT_MS, now)
                .apply()

            val request = PutDataMapRequest.create(SyncPaths.ALARM_STATE_PATH).apply {
                state.writeTo(dataMap)
            }.asPutDataRequest().setUrgent()

            Wearable.getDataClient(context).putDataItem(request).await()
            Log.d(TAG, "Published PhoneAlarmState: $state")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to publish PhoneAlarmState", e)
            false
        }
    }

    suspend fun clearAlarmState(
        context: Context,
        prefs: SharedPreferences,
        force: Boolean = false,
    ): Boolean {
        val alreadyCleared = prefs.getLong(SyncMetaKeys.NEXT_ALARM_TRIGGER_MS, 0L) == 0L &&
            prefs.getString(SyncMetaKeys.NEXT_ALARM_LABEL, "").isNullOrEmpty() &&
            prefs.getString(SyncMetaKeys.NEXT_ALARM_PACKAGE, "").isNullOrEmpty()
        if (!force && alreadyCleared) {
            return true
        }

        return try {
            val now = System.currentTimeMillis()
            val localNodeId = resolveLocalNodeId(context)
            val cleared = PhoneAlarmState(
                nextAlarmTriggerAtMs = 0L,
                nextAlarmLabel = "",
                nextAlarmPackage = "",
                updatedAtMs = now,
                originNodeId = localNodeId,
            )

            prefs.edit()
                .putLong(SyncMetaKeys.NEXT_ALARM_TRIGGER_MS, 0L)
                .putString(SyncMetaKeys.NEXT_ALARM_LABEL, "")
                .putString(SyncMetaKeys.NEXT_ALARM_PACKAGE, "")
                .putLong(SyncMetaKeys.LAST_ALARM_UPDATED_AT_MS, now)
                .apply()

            val request = PutDataMapRequest.create(SyncPaths.ALARM_STATE_PATH).apply {
                cleared.writeTo(dataMap)
            }.asPutDataRequest().setUrgent()

            Wearable.getDataClient(context).putDataItem(request).await()
            Log.d(TAG, "Cleared PhoneAlarmState on watch")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear PhoneAlarmState", e)
            false
        }
    }

    suspend fun sendAlarmRing(context: Context, event: AlarmRingEvent): Boolean {
        return sendMessageToPeers(context, SyncPaths.ALARM_RING_PATH, event.toByteArray())
    }

    suspend fun sendAlarmStop(context: Context, event: AlarmStopEvent): Boolean {
        return sendMessageToPeers(context, SyncPaths.ALARM_STOP_PATH, event.toByteArray())
    }

    suspend fun requestPeerSync(context: Context) {
        sendMessageToPeers(context, SyncPaths.SYNC_REQUEST_PATH, byteArrayOf())
    }

    private suspend fun resolveLocalNodeId(context: Context): String {
        return try {
            Wearable.getNodeClient(context).localNode.await().id
        } catch (e: Exception) {
            Log.w(TAG, "Could not resolve local node ID", e)
            ""
        }
    }

    private suspend fun sendMessageToPeers(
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
                Log.w(TAG, "Capability query failed for $path: ${e.message}")
                emptyList()
            }

            val targetNodeIds = capabilityNodes.ifEmpty {
                Wearable.getNodeClient(context).connectedNodes.await().map { it.id }
            }

            if (targetNodeIds.isEmpty()) {
                Log.d(TAG, "No reachable watch nodes for $path")
                return false
            }

            val messageClient = Wearable.getMessageClient(context)
            var sentAny = false
            for (nodeId in targetNodeIds) {
                try {
                    messageClient.sendMessage(nodeId, path, payload).await()
                    sentAny = true
                } catch (e: Exception) {
                    Log.w(TAG, "Failed sending $path to node=$nodeId: ${e.message}")
                }
            }
            sentAny
        } catch (e: Exception) {
            Log.d(TAG, "Peer message $path skipped: ${e.message}")
            false
        }
    }
}
