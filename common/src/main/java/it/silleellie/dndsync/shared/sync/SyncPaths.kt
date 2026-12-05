package it.silleellie.dndsync.shared.sync

object SyncPaths {
    const val CAPABILITY_NAME = "dnd_sync"
    const val PATH_PREFIX = "/dnd-sync"

    /** Owned exclusively by the phone (:mobile). Syncs user preferences to the watch. */
    const val CONFIG_PATH = "/dnd-sync/config"

    /** Owned exclusively by the phone (:mobile). Syncs phone DND and Bedtime state to the watch. */
    const val PHONE_STATE_PATH = "/dnd-sync/state/phone"

    /** Owned exclusively by the watch (:wear). Syncs watch DND state to the phone. */
    const val WATCH_STATE_PATH = "/dnd-sync/state/watch"

    /** Owned exclusively by the phone (:mobile). Syncs next scheduled alarm state to the watch. */
    const val ALARM_STATE_PATH = "/dnd-sync/state/alarm"

    /** Lightweight MessageClient ping asking the peer to re-publish its current state. */
    const val SYNC_REQUEST_PATH = "/dnd-sync/request-sync"

    /** Real-time MessageClient event sent by phone (:mobile) when an alarm starts ringing. */
    const val ALARM_RING_PATH = "/dnd-sync/alarm/ring"

    /** Real-time MessageClient event sent by phone (:mobile) when a ringing alarm stops on phone. */
    const val ALARM_STOP_PATH = "/dnd-sync/alarm/stop"

    /** Real-time MessageClient command sent by watch (:wear) to snooze or dismiss a phone alarm. */
    const val ALARM_ACTION_PATH = "/dnd-sync/alarm/action"

    const val REPO_URL = "https://github.com/mattmarsden/dnd-bedtime-sync"
    const val WATCH_SETUP_GUIDE_URL = "https://github.com/mattmarsden/dnd-bedtime-sync#watch"
}
