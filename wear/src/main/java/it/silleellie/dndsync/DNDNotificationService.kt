package it.silleellie.dndsync

import android.service.notification.NotificationListenerService
import android.util.Log
import androidx.preference.PreferenceManager
import it.silleellie.dndsync.shared.PreferenceKeys
import it.silleellie.dndsync.shared.sync.SyncEchoGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class DNDNotificationService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        Log.d(TAG, "Watch notification listener connected")
        running = true
    }

    override fun onListenerDisconnected() {
        Log.d(TAG, "Watch notification listener disconnected")
        running = false
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onInterruptionFilterChanged(interruptionFilter: Int) {
        Log.d(TAG, "Watch interruption filter changed to $interruptionFilter")

        if (SyncEchoGuard.instance.shouldSuppressDnd(interruptionFilter)) {
            Log.d(TAG, "Suppressing watch DND echo for filter=$interruptionFilter")
            return
        }

        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        val syncToPhone = prefs.getBoolean(
            PreferenceKeys.WatchDndSync.key,
            PreferenceKeys.WatchDndSync.defaultValue,
        )
        if (!syncToPhone) {
            Log.d(TAG, "Watch-to-phone DND sync disabled locally; skipping radio wakeup")
            return
        }

        serviceScope.launch {
            WatchSyncClient.publishWatchDndState(
                context = this@DNDNotificationService,
                prefs = prefs,
                dndFilter = interruptionFilter,
            )
        }
    }

    companion object {
        private const val TAG = "DNDNotificationService"
        var running: Boolean = false
    }
}
