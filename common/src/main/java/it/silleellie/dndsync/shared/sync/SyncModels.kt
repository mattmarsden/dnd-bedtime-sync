package it.silleellie.dndsync.shared.sync

import android.content.SharedPreferences
import com.google.android.gms.wearable.DataMap
import it.silleellie.dndsync.shared.PreferenceKeys

object SyncValues {
    const val UNSET = -1
    const val BEDTIME_OFF = 0
    const val BEDTIME_ON = 1

    // Android NotificationManager.INTERRUPTION_FILTER_* values:
    // 0 = UNKNOWN, 1 = ALL (DND off), 2 = PRIORITY, 3 = NONE, 4 = ALARMS
    const val DND_OFF = 1
    const val DND_PRIORITY = 2

    fun isValidDndFilter(value: Int): Boolean = value in 0..4
    fun isDndActive(filter: Int): Boolean = filter in 2..4
    fun isValidBedtimeState(value: Int): Boolean = value == BEDTIME_OFF || value == BEDTIME_ON
}

data class SyncConfig(
    val dndSync: Boolean = PreferenceKeys.DndSync.defaultValue,
    val dndAsBedtime: Boolean = PreferenceKeys.DndAsBedtime.defaultValue,
    val bedtimeSync: Boolean = PreferenceKeys.BedtimeSync.defaultValue,
    val watchDndSync: Boolean = PreferenceKeys.WatchDndSync.defaultValue,
    val watchVibrate: Boolean = PreferenceKeys.WatchVibrate.defaultValue,
    val alarmSync: Boolean = PreferenceKeys.AlarmSync.defaultValue,
    val watchAlarmVibrate: Boolean = PreferenceKeys.WatchAlarmVibrate.defaultValue,
    val watchAlarmSound: Boolean = PreferenceKeys.WatchAlarmSound.defaultValue,
    val updatedAtMs: Long = 0L,
) {
    fun toKeyValues(): Map<String, Any> = mapOf(
        KEY_DND_SYNC to dndSync,
        KEY_DND_AS_BEDTIME to dndAsBedtime,
        KEY_BEDTIME_SYNC to bedtimeSync,
        KEY_WATCH_DND_SYNC to watchDndSync,
        KEY_WATCH_VIBRATE to watchVibrate,
        KEY_ALARM_SYNC to alarmSync,
        KEY_WATCH_ALARM_VIBRATE to watchAlarmVibrate,
        KEY_WATCH_ALARM_SOUND to watchAlarmSound,
        KEY_UPDATED_AT_MS to updatedAtMs,
    )

    fun writeTo(dataMap: DataMap) {
        dataMap.putBoolean(KEY_DND_SYNC, dndSync)
        dataMap.putBoolean(KEY_DND_AS_BEDTIME, dndAsBedtime)
        dataMap.putBoolean(KEY_BEDTIME_SYNC, bedtimeSync)
        dataMap.putBoolean(KEY_WATCH_DND_SYNC, watchDndSync)
        dataMap.putBoolean(KEY_WATCH_VIBRATE, watchVibrate)
        dataMap.putBoolean(KEY_ALARM_SYNC, alarmSync)
        dataMap.putBoolean(KEY_WATCH_ALARM_VIBRATE, watchAlarmVibrate)
        dataMap.putBoolean(KEY_WATCH_ALARM_SOUND, watchAlarmSound)
        dataMap.putLong(KEY_UPDATED_AT_MS, updatedAtMs)
    }

    fun writeToPreferences(prefs: SharedPreferences) {
        prefs.edit()
            .putBoolean(PreferenceKeys.DndSync.key, dndSync)
            .putBoolean(PreferenceKeys.DndAsBedtime.key, dndAsBedtime)
            .putBoolean(PreferenceKeys.BedtimeSync.key, bedtimeSync)
            .putBoolean(PreferenceKeys.WatchDndSync.key, watchDndSync)
            .putBoolean(PreferenceKeys.WatchVibrate.key, watchVibrate)
            .putBoolean(PreferenceKeys.AlarmSync.key, alarmSync)
            .putBoolean(PreferenceKeys.WatchAlarmVibrate.key, watchAlarmVibrate)
            .putBoolean(PreferenceKeys.WatchAlarmSound.key, watchAlarmSound)
            .apply()
    }

    companion object {
        const val KEY_DND_SYNC = "dnd_sync"
        const val KEY_DND_AS_BEDTIME = "dnd_as_bedtime"
        const val KEY_BEDTIME_SYNC = "bedtime_sync"
        const val KEY_WATCH_DND_SYNC = "watch_dnd_sync"
        const val KEY_WATCH_VIBRATE = "watch_vibrate"
        const val KEY_ALARM_SYNC = "alarm_sync"
        const val KEY_WATCH_ALARM_VIBRATE = "watch_alarm_vibrate"
        const val KEY_WATCH_ALARM_SOUND = "watch_alarm_sound"
        const val KEY_UPDATED_AT_MS = "updated_at_ms"

        fun fromPreferences(prefs: SharedPreferences, updatedAtMs: Long = System.currentTimeMillis()): SyncConfig {
            return SyncConfig(
                dndSync = prefs.getBoolean(PreferenceKeys.DndSync.key, PreferenceKeys.DndSync.defaultValue),
                dndAsBedtime = prefs.getBoolean(PreferenceKeys.DndAsBedtime.key, PreferenceKeys.DndAsBedtime.defaultValue),
                bedtimeSync = prefs.getBoolean(PreferenceKeys.BedtimeSync.key, PreferenceKeys.BedtimeSync.defaultValue),
                watchDndSync = prefs.getBoolean(PreferenceKeys.WatchDndSync.key, PreferenceKeys.WatchDndSync.defaultValue),
                watchVibrate = prefs.getBoolean(PreferenceKeys.WatchVibrate.key, PreferenceKeys.WatchVibrate.defaultValue),
                alarmSync = prefs.getBoolean(PreferenceKeys.AlarmSync.key, PreferenceKeys.AlarmSync.defaultValue),
                watchAlarmVibrate = prefs.getBoolean(
                    PreferenceKeys.WatchAlarmVibrate.key,
                    PreferenceKeys.WatchAlarmVibrate.defaultValue,
                ),
                watchAlarmSound = prefs.getBoolean(
                    PreferenceKeys.WatchAlarmSound.key,
                    PreferenceKeys.WatchAlarmSound.defaultValue,
                ),
                updatedAtMs = updatedAtMs,
            )
        }

        fun fromKeyValues(map: Map<String, Any?>): SyncConfig = SyncConfig(
            dndSync = map[KEY_DND_SYNC] as? Boolean ?: PreferenceKeys.DndSync.defaultValue,
            dndAsBedtime = map[KEY_DND_AS_BEDTIME] as? Boolean ?: PreferenceKeys.DndAsBedtime.defaultValue,
            bedtimeSync = map[KEY_BEDTIME_SYNC] as? Boolean ?: PreferenceKeys.BedtimeSync.defaultValue,
            watchDndSync = map[KEY_WATCH_DND_SYNC] as? Boolean ?: PreferenceKeys.WatchDndSync.defaultValue,
            watchVibrate = map[KEY_WATCH_VIBRATE] as? Boolean ?: PreferenceKeys.WatchVibrate.defaultValue,
            alarmSync = map[KEY_ALARM_SYNC] as? Boolean ?: PreferenceKeys.AlarmSync.defaultValue,
            watchAlarmVibrate = map[KEY_WATCH_ALARM_VIBRATE] as? Boolean
                ?: PreferenceKeys.WatchAlarmVibrate.defaultValue,
            watchAlarmSound = map[KEY_WATCH_ALARM_SOUND] as? Boolean
                ?: PreferenceKeys.WatchAlarmSound.defaultValue,
            updatedAtMs = (map[KEY_UPDATED_AT_MS] as? Number)?.toLong() ?: 0L,
        )

        fun fromDataMap(dataMap: DataMap): SyncConfig = SyncConfig(
            dndSync = dataMap.getBoolean(KEY_DND_SYNC, PreferenceKeys.DndSync.defaultValue),
            dndAsBedtime = dataMap.getBoolean(KEY_DND_AS_BEDTIME, PreferenceKeys.DndAsBedtime.defaultValue),
            bedtimeSync = dataMap.getBoolean(KEY_BEDTIME_SYNC, PreferenceKeys.BedtimeSync.defaultValue),
            watchDndSync = dataMap.getBoolean(KEY_WATCH_DND_SYNC, PreferenceKeys.WatchDndSync.defaultValue),
            watchVibrate = dataMap.getBoolean(KEY_WATCH_VIBRATE, PreferenceKeys.WatchVibrate.defaultValue),
            alarmSync = dataMap.getBoolean(KEY_ALARM_SYNC, PreferenceKeys.AlarmSync.defaultValue),
            watchAlarmVibrate = dataMap.getBoolean(
                KEY_WATCH_ALARM_VIBRATE,
                PreferenceKeys.WatchAlarmVibrate.defaultValue,
            ),
            watchAlarmSound = dataMap.getBoolean(
                KEY_WATCH_ALARM_SOUND,
                PreferenceKeys.WatchAlarmSound.defaultValue,
            ),
            updatedAtMs = dataMap.getLong(KEY_UPDATED_AT_MS, 0L),
        )
    }
}

data class PhoneSyncState(
    val dndFilter: Int = SyncValues.UNSET,
    val dndUpdatedAtMs: Long = 0L,
    val bedtimeState: Int = SyncValues.UNSET,
    val bedtimeUpdatedAtMs: Long = 0L,
    val originNodeId: String = "",
) {
    fun toKeyValues(): Map<String, Any> = mapOf(
        KEY_DND_FILTER to dndFilter,
        KEY_DND_UPDATED_AT_MS to dndUpdatedAtMs,
        KEY_BEDTIME_STATE to bedtimeState,
        KEY_BEDTIME_UPDATED_AT_MS to bedtimeUpdatedAtMs,
        KEY_ORIGIN_NODE_ID to originNodeId,
    )

    fun writeTo(dataMap: DataMap) {
        dataMap.putInt(KEY_DND_FILTER, dndFilter)
        dataMap.putLong(KEY_DND_UPDATED_AT_MS, dndUpdatedAtMs)
        dataMap.putInt(KEY_BEDTIME_STATE, bedtimeState)
        dataMap.putLong(KEY_BEDTIME_UPDATED_AT_MS, bedtimeUpdatedAtMs)
        dataMap.putString(KEY_ORIGIN_NODE_ID, originNodeId)
    }

    companion object {
        const val KEY_DND_FILTER = "dnd_filter"
        const val KEY_DND_UPDATED_AT_MS = "dnd_updated_at_ms"
        const val KEY_BEDTIME_STATE = "bedtime_state"
        const val KEY_BEDTIME_UPDATED_AT_MS = "bedtime_updated_at_ms"
        const val KEY_ORIGIN_NODE_ID = "origin_node_id"

        fun fromKeyValues(map: Map<String, Any?>): PhoneSyncState = PhoneSyncState(
            dndFilter = (map[KEY_DND_FILTER] as? Number)?.toInt() ?: SyncValues.UNSET,
            dndUpdatedAtMs = (map[KEY_DND_UPDATED_AT_MS] as? Number)?.toLong() ?: 0L,
            bedtimeState = (map[KEY_BEDTIME_STATE] as? Number)?.toInt() ?: SyncValues.UNSET,
            bedtimeUpdatedAtMs = (map[KEY_BEDTIME_UPDATED_AT_MS] as? Number)?.toLong() ?: 0L,
            originNodeId = map[KEY_ORIGIN_NODE_ID] as? String ?: "",
        )

        fun fromDataMap(dataMap: DataMap): PhoneSyncState = PhoneSyncState(
            dndFilter = dataMap.getInt(KEY_DND_FILTER, SyncValues.UNSET),
            dndUpdatedAtMs = dataMap.getLong(KEY_DND_UPDATED_AT_MS, 0L),
            bedtimeState = dataMap.getInt(KEY_BEDTIME_STATE, SyncValues.UNSET),
            bedtimeUpdatedAtMs = dataMap.getLong(KEY_BEDTIME_UPDATED_AT_MS, 0L),
            originNodeId = dataMap.getString(KEY_ORIGIN_NODE_ID, "") ?: "",
        )
    }
}

data class WatchSyncState(
    val dndFilter: Int = SyncValues.UNSET,
    val dndUpdatedAtMs: Long = 0L,
    val originNodeId: String = "",
) {
    fun toKeyValues(): Map<String, Any> = mapOf(
        KEY_DND_FILTER to dndFilter,
        KEY_DND_UPDATED_AT_MS to dndUpdatedAtMs,
        KEY_ORIGIN_NODE_ID to originNodeId,
    )

    fun writeTo(dataMap: DataMap) {
        dataMap.putInt(KEY_DND_FILTER, dndFilter)
        dataMap.putLong(KEY_DND_UPDATED_AT_MS, dndUpdatedAtMs)
        dataMap.putString(KEY_ORIGIN_NODE_ID, originNodeId)
    }

    companion object {
        const val KEY_DND_FILTER = "dnd_filter"
        const val KEY_DND_UPDATED_AT_MS = "dnd_updated_at_ms"
        const val KEY_ORIGIN_NODE_ID = "origin_node_id"

        fun fromKeyValues(map: Map<String, Any?>): WatchSyncState = WatchSyncState(
            dndFilter = (map[KEY_DND_FILTER] as? Number)?.toInt() ?: SyncValues.UNSET,
            dndUpdatedAtMs = (map[KEY_DND_UPDATED_AT_MS] as? Number)?.toLong() ?: 0L,
            originNodeId = map[KEY_ORIGIN_NODE_ID] as? String ?: "",
        )

        fun fromDataMap(dataMap: DataMap): WatchSyncState = WatchSyncState(
            dndFilter = dataMap.getInt(KEY_DND_FILTER, SyncValues.UNSET),
            dndUpdatedAtMs = dataMap.getLong(KEY_DND_UPDATED_AT_MS, 0L),
            originNodeId = dataMap.getString(KEY_ORIGIN_NODE_ID, "") ?: "",
        )
    }
}
