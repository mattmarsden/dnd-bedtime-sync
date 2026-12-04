package it.silleellie.dndsync.shared.sync

import android.os.SystemClock

/**
 * Suppresses ping-pong sync loops when applying a remote DND or Bedtime change
 * immediately triggers the local OS NotificationListenerService or ContentObserver.
 */
class EchoSuppressionGuard(
    private val ttlMs: Long = DEFAULT_TTL_MS,
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() },
) {
    private var lastRemoteDndFilter: Int? = null
    private var lastRemoteDndAtMs: Long = Long.MIN_VALUE

    private var lastRemoteBedtimeState: Int? = null
    private var lastRemoteBedtimeAtMs: Long = Long.MIN_VALUE

    @Synchronized
    fun recordRemoteDnd(filter: Int) {
        lastRemoteDndFilter = filter
        lastRemoteDndAtMs = clockMs()
    }

    @Synchronized
    fun shouldSuppressDnd(filter: Int): Boolean {
        val expected = lastRemoteDndFilter ?: return false
        val elapsed = clockMs() - lastRemoteDndAtMs
        if (elapsed > ttlMs || elapsed < 0L) {
            lastRemoteDndFilter = null
            return false
        }
        return expected == filter
    }

    @Synchronized
    fun recordRemoteBedtime(state: Int) {
        lastRemoteBedtimeState = state
        lastRemoteBedtimeAtMs = clockMs()
    }

    @Synchronized
    fun shouldSuppressBedtime(state: Int): Boolean {
        val expected = lastRemoteBedtimeState ?: return false
        val elapsed = clockMs() - lastRemoteBedtimeAtMs
        if (elapsed > ttlMs || elapsed < 0L) {
            lastRemoteBedtimeState = null
            return false
        }
        return expected == state
    }

    @Synchronized
    fun clear() {
        lastRemoteDndFilter = null
        lastRemoteDndAtMs = Long.MIN_VALUE
        lastRemoteBedtimeState = null
        lastRemoteBedtimeAtMs = Long.MIN_VALUE
    }

    companion object {
        const val DEFAULT_TTL_MS = 3_000L
    }
}

/**
 * Process-scoped shared guard used between WearableListenerService (incoming)
 * and NotificationListenerService (outgoing) on each device.
 */
object SyncEchoGuard {
    val instance: EchoSuppressionGuard = EchoSuppressionGuard()
}
