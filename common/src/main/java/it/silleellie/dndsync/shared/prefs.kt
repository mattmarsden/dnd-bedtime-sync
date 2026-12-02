package it.silleellie.dndsync.shared

enum class PreferenceKeys(val key: String, val defaultValue: Boolean = true) {
    WatchDndSync("watch_dnd_sync_key", false),
    DndAsBedtime("dnd_as_bedtime_key", false),
    BedtimeSync("bedtime_sync_key", true),
    PowerSave("power_save_key", false),
    DndSync("dnd_sync_key", true),
    WatchVibrate("watch_vibrate_key", false),
}

object SyncMetaKeys {
    const val LAST_SYNCED_AT_MS = "meta_last_synced_at_ms"
    const val LAST_PROCESSED_PHONE_DND_TS = "meta_last_processed_phone_dnd_ts"
    const val LAST_PROCESSED_PHONE_BEDTIME_TS = "meta_last_processed_phone_bedtime_ts"
    const val LAST_PROCESSED_WATCH_DND_TS = "meta_last_processed_watch_dnd_ts"
    const val LAST_PHONE_BEDTIME_STATE = "meta_last_phone_bedtime_state"
    const val LAST_PHONE_DND_FILTER = "meta_last_phone_dnd_filter"
    const val LAST_PHONE_DND_TS = "meta_last_phone_dnd_ts"
    const val LAST_PHONE_BEDTIME_TS = "meta_last_phone_bedtime_ts"
    const val PAIRED_NODE_NAME = "meta_paired_node_name"
}
