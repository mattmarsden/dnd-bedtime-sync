package it.silleellie.dndsync

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import it.silleellie.dndsync.shared.PreferenceKeys
import it.silleellie.dndsync.shared.SyncMetaKeys
import it.silleellie.dndsync.shared.sync.AlarmAction
import it.silleellie.dndsync.shared.sync.AlarmRingEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class WatchAlarmUiState {
    data object Idle : WatchAlarmUiState()

    data class Ringing(
        val event: AlarmRingEvent,
        val phoneName: String,
    ) : WatchAlarmUiState()

    data class Confirmed(
        val action: AlarmAction,
        val label: String,
    ) : WatchAlarmUiState()
}

/**
 * Foreground service coordinating watch alarm alerts (bypass-DND full-screen notification,
 * USAGE_ALARM vibration loop, optional watch speaker ringtone, 10-minute safety timeout, and
 * optimistic user Snooze/Dismiss action delivery back to the phone).
 */
class WatchAlarmService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var safetyTimeoutJob: Job? = null
    private var confirmFinishJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var mediaPlayer: MediaPlayer? = null
    private var currentEvent: AlarmRingEvent? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_RINGING -> {
                val payload = intent.getByteArrayExtra(EXTRA_RING_EVENT)
                val event = payload?.let { AlarmRingEvent.fromByteArray(it) }
                if (event == null) {
                    Log.w(TAG, "Missing or invalid AlarmRingEvent payload")
                    satisfyForegroundContractBeforeStopping()
                    stopAndCleanup()
                    return START_NOT_STICKY
                }
                beginRinging(event)
            }
            ACTION_USER_SNOOZE -> handleUserAction(AlarmAction.SNOOZE)
            ACTION_USER_DISMISS -> handleUserAction(AlarmAction.DISMISS)
            ACTION_STOP_FROM_PHONE -> {
                val stopId = intent.getStringExtra(EXTRA_ALARM_ID).orEmpty()
                val activeId = currentEvent?.alarmId.orEmpty()
                if (stopId.isEmpty() || activeId.isEmpty() || stopId == activeId) {
                    // If the user already swiped on the watch and we're displaying the brief
                    // Confirmed overlay for this same alarm, let confirmFinishJob close cleanly
                    // instead of yanking the confirmation off screen when the phone echoes stop.
                    val isConfirmingSameAlarm =
                        _alarmState.value is WatchAlarmUiState.Confirmed &&
                            stopId.isNotEmpty() &&
                            stopId == activeId
                    if (isConfirmingSameAlarm) {
                        Log.d(TAG, "Phone confirmed stop for id=$stopId; letting watch confirmation finish")
                    } else {
                        Log.d(TAG, "Stopping watch alarm from phone stop event (id=$stopId)")
                        stopAndCleanup()
                    }
                }
            }
            else -> stopAndCleanup()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopAlertOutputs()
        releaseWakeLock()
        serviceScope.cancel()
        if (_alarmState.value !is WatchAlarmUiState.Idle) {
            _alarmState.value = WatchAlarmUiState.Idle
        }
        super.onDestroy()
    }

    private fun satisfyForegroundContractBeforeStopping() {
        ensureAlarmChannel(this)
        val placeholder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.alarm)
            .setContentTitle(getString(R.string.alarm_default_label))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .build()
        startForeground(NOTIFICATION_ID, placeholder)
    }

    private fun beginRinging(event: AlarmRingEvent) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        val alarmSync = prefs.getBoolean(
            PreferenceKeys.AlarmSync.key,
            PreferenceKeys.AlarmSync.defaultValue,
        )
        if (!alarmSync) {
            Log.d(TAG, "Alarm sync disabled; ignoring ring start")
            satisfyForegroundContractBeforeStopping()
            stopAndCleanup()
            return
        }

        cancelFallbackTimeout()
        confirmFinishJob?.cancel()
        currentEvent = event

        val phoneName = prefs.getString(SyncMetaKeys.PAIRED_NODE_NAME, null)
            ?: getString(R.string.default_phone_name)
        _alarmState.value = WatchAlarmUiState.Ringing(event = event, phoneName = phoneName)

        ensureAlarmChannel(this)
        val notification = buildAlarmNotification(this, event)
        startForeground(NOTIFICATION_ID, notification)

        acquireWakeLock()

        val vibrateEnabled = prefs.getBoolean(
            PreferenceKeys.WatchAlarmVibrate.key,
            PreferenceKeys.WatchAlarmVibrate.defaultValue,
        )
        val soundEnabled = prefs.getBoolean(
            PreferenceKeys.WatchAlarmSound.key,
            PreferenceKeys.WatchAlarmSound.defaultValue,
        )

        stopAlertOutputs()
        if (vibrateEnabled) {
            startAlarmVibration(this)
        }
        if (soundEnabled) {
            startAlarmRingtone()
        }

        safetyTimeoutJob?.cancel()
        safetyTimeoutJob = serviceScope.launch {
            delay(SAFETY_TIMEOUT_MS)
            Log.w(TAG, "Watch alarm hit safety timeout; stopping cleanly")
            stopAndCleanup()
        }
    }

    private fun handleUserAction(action: AlarmAction) {
        val event = currentEvent
            ?: (_alarmState.value as? WatchAlarmUiState.Ringing)?.event
        if (event == null) {
            stopAndCleanup()
            return
        }
        currentEvent = event

        // Optimistically silence local watch alerts immediately while sending command to phone.
        stopAlertOutputs()
        safetyTimeoutJob?.cancel()

        val label = event.label.ifBlank { getString(R.string.alarm_default_label) }
        _alarmState.value = WatchAlarmUiState.Confirmed(action = action, label = label)

        // Send on process-scoped scope so closing the confirmation UI at 1.35s never cancels
        // in-flight Bluetooth retry attempts back to the phone.
        val appContext = applicationContext
        fallbackScope.launch {
            val sent = WatchSyncClient.sendAlarmAction(
                context = appContext,
                alarmId = event.alarmId,
                action = action,
            )
            Log.d(TAG, "Sent watch alarm action=$action for id=${event.alarmId}, success=$sent")
        }

        confirmFinishJob?.cancel()
        confirmFinishJob = serviceScope.launch {
            delay(CONFIRMATION_DISPLAY_MS)
            stopAndCleanup()
        }
    }

    private fun stopAndCleanup() {
        safetyTimeoutJob?.cancel()
        confirmFinishJob?.cancel()
        stopAlertOutputs()
        releaseWakeLock()
        currentEvent = null
        _alarmState.value = WatchAlarmUiState.Idle
        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(NOTIFICATION_ID)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startAlarmRingtone() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: return
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                setDataSource(this@WatchAlarmService, uri)
                isLooping = true
                prepare()
                start()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.w(TAG, "Could not start optional watch alarm sound", e)
        }
    }

    private fun stopAlertOutputs() {
        stopAlarmVibration(this)
        try {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping alarm MediaPlayer", e)
        } finally {
            mediaPlayer = null
        }
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == true) return
            val powerManager = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "dndsync:WatchAlarmWakeLock",
            ).apply {
                setReferenceCounted(false)
                acquire(SAFETY_TIMEOUT_MS + 15_000L)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not acquire wake lock", e)
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not release wake lock", e)
        } finally {
            wakeLock = null
        }
    }

    companion object {
        private const val TAG = "WatchAlarmService"
        private const val CHANNEL_ID = "phone_alarm_ringing_v1"
        private const val NOTIFICATION_ID = 4301
        private const val REQ_FULL_SCREEN = 4310
        private const val REQ_SNOOZE = 4311
        private const val REQ_DISMISS = 4312

        private const val SAFETY_TIMEOUT_MS = 10 * 60_000L
        private const val CONFIRMATION_DISPLAY_MS = 1_350L

        private const val ACTION_START_RINGING = "it.silleellie.dndsync.action.ALARM_START_RINGING"
        private const val ACTION_STOP_FROM_PHONE = "it.silleellie.dndsync.action.ALARM_STOP_FROM_PHONE"
        private const val ACTION_USER_SNOOZE = "it.silleellie.dndsync.action.ALARM_USER_SNOOZE"
        private const val ACTION_USER_DISMISS = "it.silleellie.dndsync.action.ALARM_USER_DISMISS"

        private const val EXTRA_RING_EVENT = "extra_ring_event"
        private const val EXTRA_ALARM_ID = "extra_alarm_id"

        private val _alarmState = MutableStateFlow<WatchAlarmUiState>(WatchAlarmUiState.Idle)
        val alarmState: StateFlow<WatchAlarmUiState> = _alarmState.asStateFlow()

        private val fallbackScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private var fallbackTimeoutJob: Job? = null

        private fun cancelFallbackTimeout() {
            fallbackTimeoutJob?.cancel()
            fallbackTimeoutJob = null
        }

        fun startRinging(context: Context, event: AlarmRingEvent) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val alarmSync = prefs.getBoolean(
                PreferenceKeys.AlarmSync.key,
                PreferenceKeys.AlarmSync.defaultValue,
            )
            if (!alarmSync) {
                Log.d(TAG, "Ignoring phone ring because alarm sync is disabled")
                return
            }
            if (!event.isFresh()) {
                Log.w(TAG, "Ignoring stale alarm ring event sentAtMs=${event.sentAtMs}")
                return
            }

            val intent = Intent(context, WatchAlarmService::class.java).apply {
                action = ACTION_START_RINGING
                putExtra(EXTRA_RING_EVENT, event.toByteArray())
            }

            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    e is ForegroundServiceStartNotAllowedException
                ) {
                    Log.w(TAG, "Background FGS restricted; posting direct alarm FSI notification fallback", e)
                } else {
                    Log.e(TAG, "Failed to start WatchAlarmService; using direct notification fallback", e)
                }
                postDirectFallbackNotification(context, event, prefs)
            }
        }

        fun stopFromPhone(context: Context, alarmId: String) {
            cancelFallbackTimeout()
            val active = _alarmState.value
            if (active is WatchAlarmUiState.Idle) {
                val nm = context.getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(NOTIFICATION_ID)
                stopAlarmVibration(context)
                return
            }
            val intent = Intent(context, WatchAlarmService::class.java).apply {
                action = ACTION_STOP_FROM_PHONE
                putExtra(EXTRA_ALARM_ID, alarmId)
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Direct stop fallback because startService failed: ${e.message}")
                stopAlarmVibration(context)
                _alarmState.value = WatchAlarmUiState.Idle
                val nm = context.getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(NOTIFICATION_ID)
            }
        }

        fun dispatchUserAction(context: Context, action: AlarmAction) {
            cancelFallbackTimeout()
            val serviceAction = when (action) {
                AlarmAction.SNOOZE -> ACTION_USER_SNOOZE
                AlarmAction.DISMISS -> ACTION_USER_DISMISS
            }
            val intent = Intent(context, WatchAlarmService::class.java).apply {
                this.action = serviceAction
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Fallback user action dispatch because startService failed: ${e.message}")
                val ringing = _alarmState.value as? WatchAlarmUiState.Ringing ?: return
                stopAlarmVibration(context)
                val label = ringing.event.label.ifBlank { context.getString(R.string.alarm_default_label) }
                _alarmState.value = WatchAlarmUiState.Confirmed(action, label)
                val nm = context.getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(NOTIFICATION_ID)
                fallbackScope.launch {
                    WatchSyncClient.sendAlarmAction(context.applicationContext, ringing.event.alarmId, action)
                    delay(CONFIRMATION_DISPLAY_MS)
                    _alarmState.value = WatchAlarmUiState.Idle
                }
            }
        }

        private fun postDirectFallbackNotification(
            context: Context,
            event: AlarmRingEvent,
            prefs: android.content.SharedPreferences,
        ) {
            val appContext = context.applicationContext
            val phoneName = prefs.getString(SyncMetaKeys.PAIRED_NODE_NAME, null)
                ?: appContext.getString(R.string.default_phone_name)
            _alarmState.value = WatchAlarmUiState.Ringing(event = event, phoneName = phoneName)
            ensureAlarmChannel(appContext)
            val nm = appContext.getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, buildAlarmNotification(appContext, event))
            if (prefs.getBoolean(PreferenceKeys.WatchAlarmVibrate.key, PreferenceKeys.WatchAlarmVibrate.defaultValue)) {
                startAlarmVibration(appContext)
            }
            cancelFallbackTimeout()
            fallbackTimeoutJob = fallbackScope.launch {
                delay(SAFETY_TIMEOUT_MS)
                Log.w(TAG, "Direct fallback alarm hit safety timeout; stopping cleanly")
                stopAlarmVibration(appContext)
                _alarmState.value = WatchAlarmUiState.Idle
                nm.cancel(NOTIFICATION_ID)
            }
        }

        fun ensureAlarmChannel(context: Context) {
            val nm = context.getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing != null) return

            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.alarm_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.alarm_channel_desc)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }

        private fun buildAlarmNotification(context: Context, event: AlarmRingEvent): Notification {
            val activityIntent = Intent(context, AlarmRingingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val fullScreenPendingIntent = PendingIntent.getActivity(
                context,
                REQ_FULL_SCREEN,
                activityIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val label = event.label.ifBlank { context.getString(R.string.alarm_default_label) }
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.alarm)
                .setContentTitle(label)
                .setContentText(context.getString(R.string.alarm_channel_name))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(fullScreenPendingIntent)
                .setFullScreenIntent(fullScreenPendingIntent, true)

            if (event.canSnooze) {
                val snoozePendingIntent = PendingIntent.getService(
                    context,
                    REQ_SNOOZE,
                    Intent(context, WatchAlarmService::class.java).apply { action = ACTION_USER_SNOOZE },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                builder.addAction(
                    R.drawable.snooze,
                    context.getString(R.string.alarm_action_snooze),
                    snoozePendingIntent,
                )
            }

            if (event.canDismiss) {
                val dismissPendingIntent = PendingIntent.getService(
                    context,
                    REQ_DISMISS,
                    Intent(context, WatchAlarmService::class.java).apply { action = ACTION_USER_DISMISS },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                builder.addAction(
                    R.drawable.close,
                    context.getString(R.string.alarm_action_dismiss),
                    dismissPendingIntent,
                )
            }

            return builder.build()
        }

        private fun resolveVibrator(context: Context): Vibrator? {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }

        private fun startAlarmVibration(context: Context) {
            val vibrator = resolveVibrator(context) ?: return
            val timings = longArrayOf(0L, 420L, 240L, 420L, 920L)
            val amplitudes = intArrayOf(0, 210, 0, 255, 0)
            val effect = VibrationEffect.createWaveform(timings, amplitudes, 0)

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val attrs = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_ALARM)
                        .build()
                    vibrator.vibrate(effect, attrs)
                } else {
                    @Suppress("DEPRECATION")
                    val audioAttrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(effect, audioAttrs)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to start USAGE_ALARM vibration", e)
            }
        }

        private fun stopAlarmVibration(context: Context) {
            try {
                resolveVibrator(context)?.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to cancel vibration", e)
            }
        }
    }
}
