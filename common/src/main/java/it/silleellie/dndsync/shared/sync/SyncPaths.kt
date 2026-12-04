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

    /** Lightweight MessageClient ping asking the peer to re-publish its current state. */
    const val SYNC_REQUEST_PATH = "/dnd-sync/request-sync"

    const val REPO_URL = "https://github.com/mattmarsden/dnd-bedtime-sync"
    const val WATCH_SETUP_GUIDE_URL = "https://github.com/mattmarsden/dnd-bedtime-sync#watch"
}
