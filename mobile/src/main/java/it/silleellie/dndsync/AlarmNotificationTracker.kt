package it.silleellie.dndsync

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import android.service.notification.StatusBarNotification
import android.util.Log
import it.silleellie.dndsync.shared.sync.AlarmAction
import it.silleellie.dndsync.shared.sync.AlarmActionCommand
import it.silleellie.dndsync.shared.sync.AlarmRingEvent
import it.silleellie.dndsync.shared.sync.AlarmStopEvent
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class AlarmNotificationSnapshot(
    val key: String,
    val packageName: String,
    val category: String?,
    val channelId: String?,
    val hasFullScreenIntent: Boolean,
    val isInsistent: Boolean,
    val title: String,
    val text: String,
    val actionTitles: List<String>,
)

sealed class AlarmNotificationClassification {
    data object Ignored : AlarmNotificationClassification()

    data class Upcoming(val label: String) : AlarmNotificationClassification()

    data class Ringing(
        val alarmId: String,
        val label: String,
        val snoozeIndex: Int?,
        val dismissIndex: Int?,
    ) : AlarmNotificationClassification()
}

/**
 * Pure-JVM notification classifier distinguishing actively ringing alarms from
 * pre-alarm "Upcoming" and post-snooze "Snoozing" notifications across any clock app.
 */
object AlarmNotificationClassifier {
    private val KNOWN_CLOCK_PACKAGES = setOf(
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.sec.android.app.clockpackage",
        "com.oneplus.deskclock",
        "com.urbandroid.sleep",
        "com.alarmclock.xtreme",
        "droom.sleepIfUCan",
        "com.amdroidalarmclock.amdroid",
        "com.turbo.alarm",
        "com.better.alarm",
    )

    private val DESKCLOCK_PACKAGES = setOf(
        "com.google.android.deskclock",
        "com.android.deskclock",
    )

    private val FIRING_CHANNEL_HINTS = listOf(
        "firing",
        "alarm_alert",
        "ringing",
    )

    private val NON_RINGING_CHANNEL_HINTS = listOf(
        "upcoming",
        "snooz",
        "lowpriority",
        "low_priority",
        "missed",
    )

    private val SNOOZE_KEYWORDS = listOf(
        "snooze",
        "later",
        "zzz",
        "delay",
        "nap",
        "+5",
        "+10",
    )

    private val DISMISS_KEYWORDS = listOf(
        "dismiss",
        "stop",
        "turn off",
        "off",
        "cancel",
        "close",
        "awake",
        "silence",
    )

    private val GENERIC_TITLES = setOf(
        "alarm",
        "alarms",
        "clock",
        "upcoming alarm",
        "snoozing",
        "snoozed alarm",
    )

    private val TIME_ONLY_REGEX = Regex("^\\d{1,2}:\\d{2}(\\s*[APap][Mm])?$")

    fun classify(snapshot: AlarmNotificationSnapshot): AlarmNotificationClassification {
        if (snapshot.packageName == "it.silleellie.dndsync") {
            return AlarmNotificationClassification.Ignored
        }

        val isKnownClock = snapshot.packageName in KNOWN_CLOCK_PACKAGES
        val isAlarmCategory = snapshot.category == Notification.CATEGORY_ALARM
        if (!isAlarmCategory && !isKnownClock) {
            return AlarmNotificationClassification.Ignored
        }

        val channelLower = snapshot.channelId?.lowercase(Locale.ROOT).orEmpty()
        val titleLower = snapshot.title.lowercase(Locale.ROOT)
        val textLower = snapshot.text.lowercase(Locale.ROOT)

        val isExplicitNonRingingChannel = NON_RINGING_CHANNEL_HINTS.any { channelLower.contains(it) }
        val isSnoozingText = titleLower.contains("snooz") || textLower.contains("snooz")
        val isUpcomingText = titleLower.contains("upcoming") || textLower.contains("upcoming")
        val isFiringChannel = FIRING_CHANNEL_HINTS.any { channelLower.contains(it) }

        val hasRingingSignal = snapshot.hasFullScreenIntent || snapshot.isInsistent || isFiringChannel

        if (hasRingingSignal && !isExplicitNonRingingChannel && !isSnoozingText && !isUpcomingText) {
            val (snoozeIdx, dismissIdx) = matchActions(snapshot.packageName, snapshot.actionTitles)
            val label = extractLabel(snapshot.title, snapshot.text)
            return AlarmNotificationClassification.Ringing(
                alarmId = snapshot.key,
                label = label,
                snoozeIndex = snoozeIdx,
                dismissIndex = dismissIdx,
            )
        }

        if ((isUpcomingText || channelLower.contains("upcoming")) && !isSnoozingText) {
            val label = extractUpcomingLabel(snapshot.title, snapshot.text)
            return AlarmNotificationClassification.Upcoming(label = label)
        }

        return AlarmNotificationClassification.Ignored
    }

    internal fun matchActions(
        packageName: String,
        actionTitles: List<String>,
    ): Pair<Int?, Int?> {
        if (actionTitles.isEmpty()) return null to null

        var snoozeIndex: Int? = null
        var dismissIndex: Int? = null

        actionTitles.forEachIndexed { index, rawTitle ->
            val lower = rawTitle.trim().lowercase(Locale.ROOT)
            if (snoozeIndex == null && SNOOZE_KEYWORDS.any { lower.contains(it) }) {
                snoozeIndex = index
            } else if (dismissIndex == null && DISMISS_KEYWORDS.any { lower.contains(it) }) {
                dismissIndex = index
            }
        }

        if (actionTitles.size == 2) {
            if (snoozeIndex != null && dismissIndex == null) {
                dismissIndex = if (snoozeIndex == 0) 1 else 0
            } else if (dismissIndex != null && snoozeIndex == null) {
                snoozeIndex = if (dismissIndex == 0) 1 else 0
            } else if (snoozeIndex == null && dismissIndex == null && packageName in DESKCLOCK_PACKAGES) {
                // Google Clock & AOSP DeskClock standard order: [Snooze, Dismiss]
                snoozeIndex = 0
                dismissIndex = 1
            }
        } else if (actionTitles.size == 1 && snoozeIndex == null && dismissIndex == null) {
            dismissIndex = 0
        }

        return snoozeIndex to dismissIndex
    }

    internal fun extractLabel(title: String, text: String): String {
        val cleanTitle = title.trim()
        val cleanText = text.trim()

        if (cleanTitle.isNotEmpty() && !isGenericOrTimeOnly(cleanTitle)) {
            return cleanTitle
        }
        if (cleanText.isNotEmpty() && !isGenericOrTimeOnly(cleanText)) {
            return cleanText
        }
        return "Alarm"
    }

    internal fun extractUpcomingLabel(title: String, text: String): String {
        val cleanTitle = title.trim()
        val cleanText = text.trim()

        // Google Clock upcoming notification often formats text as "7:00 AM - Wake up" or "Fri 7:00 AM · Wake up"
        val dashSplit = cleanText.split(" - ", " – ", " · ", limit = 2)
        if (dashSplit.size == 2 && dashSplit[1].trim().isNotEmpty()) {
            return dashSplit[1].trim()
        }
        if (cleanTitle.isNotEmpty() && !isGenericOrTimeOnly(cleanTitle)) {
            return cleanTitle
        }
        return ""
    }

    private fun isGenericOrTimeOnly(value: String): Boolean {
        val lower = value.lowercase(Locale.ROOT)
        return lower in GENERIC_TITLES || TIME_ONLY_REGEX.matches(value)
    }
}

sealed class AlarmTrackerPostedResult {
    data object Ignored : AlarmTrackerPostedResult()
    data class UpcomingLabel(val label: String) : AlarmTrackerPostedResult()
    data class NewRinging(val event: AlarmRingEvent) : AlarmTrackerPostedResult()
    data object UpdatedRinging : AlarmTrackerPostedResult()
    data class StoppedRinging(val event: AlarmStopEvent) : AlarmTrackerPostedResult()
}

/**
 * Process-wide singleton shared by DNDNotificationService and DNDSyncListenerService (:mobile)
 * so cached PendingIntents from active ringing notifications can be invoked immediately when
 * the watch sends Snooze or Dismiss.
 */
object AlarmNotificationTracker {
    private const val TAG = "AlarmNotificationTracker"

    private data class ActiveAlarmEntry(
        val alarmId: String,
        val label: String,
        val triggerTimeMs: Long,
        val snoozeIntent: PendingIntent?,
        val dismissIntent: PendingIntent?,
    )

    private val activeAlarms = ConcurrentHashMap<String, ActiveAlarmEntry>()

    fun onNotificationPosted(
        sbn: StatusBarNotification,
        nowMs: Long = System.currentTimeMillis(),
    ): AlarmTrackerPostedResult {
        val notification = sbn.notification
        val extras = notification.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val actions = notification.actions ?: emptyArray()

        val snapshot = AlarmNotificationSnapshot(
            key = sbn.key,
            packageName = sbn.packageName,
            category = notification.category,
            channelId = notification.channelId,
            hasFullScreenIntent = notification.fullScreenIntent != null,
            isInsistent = (notification.flags and Notification.FLAG_INSISTENT) != 0,
            title = title,
            text = text,
            actionTitles = actions.map { it.title?.toString().orEmpty() },
        )

        return onSnapshotPosted(
            snapshot = snapshot,
            actionIntentProvider = { idx -> actions.getOrNull(idx)?.actionIntent },
            nowMs = nowMs,
        )
    }

    internal fun onSnapshotPosted(
        snapshot: AlarmNotificationSnapshot,
        actionIntentProvider: (Int) -> PendingIntent? = { null },
        nowMs: Long = System.currentTimeMillis(),
    ): AlarmTrackerPostedResult {
        return when (val result = AlarmNotificationClassifier.classify(snapshot)) {
            AlarmNotificationClassification.Ignored -> {
                val stopped = activeAlarms.remove(snapshot.key)
                if (stopped != null) {
                    Log.d(TAG, "Active alarm transitioned in-place to non-ringing: ${stopped.alarmId}")
                    AlarmTrackerPostedResult.StoppedRinging(
                        AlarmStopEvent(alarmId = stopped.alarmId, sentAtMs = nowMs),
                    )
                } else {
                    AlarmTrackerPostedResult.Ignored
                }
            }

            is AlarmNotificationClassification.Upcoming -> {
                val stopped = activeAlarms.remove(snapshot.key)
                if (stopped != null) {
                    Log.d(TAG, "Active alarm transitioned in-place to upcoming: ${stopped.alarmId}")
                    AlarmTrackerPostedResult.StoppedRinging(
                        AlarmStopEvent(alarmId = stopped.alarmId, sentAtMs = nowMs),
                    )
                } else if (result.label.isNotBlank()) {
                    AlarmTrackerPostedResult.UpcomingLabel(result.label)
                } else {
                    AlarmTrackerPostedResult.Ignored
                }
            }

            is AlarmNotificationClassification.Ringing -> {
                val snoozeIntent = result.snoozeIndex?.let(actionIntentProvider)
                val dismissIntent = result.dismissIndex?.let(actionIntentProvider)
                val alreadyActive = activeAlarms.containsKey(result.alarmId)

                val entry = ActiveAlarmEntry(
                    alarmId = result.alarmId,
                    label = result.label,
                    triggerTimeMs = nowMs,
                    snoozeIntent = snoozeIntent,
                    dismissIntent = dismissIntent,
                )
                activeAlarms[result.alarmId] = entry

                if (alreadyActive) {
                    Log.d(TAG, "Updated cached intents for active alarm=${result.alarmId}")
                    AlarmTrackerPostedResult.UpdatedRinging
                } else {
                    Log.d(
                        TAG,
                        "Detected ringing alarm id=${result.alarmId}, pkg=${snapshot.packageName}, " +
                            "label='${result.label}', canSnooze=${snoozeIntent != null}, canDismiss=${dismissIntent != null}",
                    )
                    AlarmTrackerPostedResult.NewRinging(
                        AlarmRingEvent(
                            alarmId = result.alarmId,
                            label = result.label,
                            triggerTimeMs = nowMs,
                            canSnooze = snoozeIntent != null,
                            canDismiss = dismissIntent != null,
                            sentAtMs = nowMs,
                        ),
                    )
                }
            }
        }
    }

    fun onNotificationRemoved(
        key: String,
        nowMs: Long = System.currentTimeMillis(),
    ): AlarmStopEvent? {
        val removed = activeAlarms.remove(key) ?: return null
        Log.d(TAG, "Active ringing alarm notification removed: ${removed.alarmId}")
        return AlarmStopEvent(alarmId = removed.alarmId, sentAtMs = nowMs)
    }

    fun executeAction(context: Context, command: AlarmActionCommand): Boolean {
        val entry = if (command.alarmId.isNotBlank()) {
            activeAlarms[command.alarmId]
        } else {
            activeAlarms.values.firstOrNull()
        }
        if (entry == null) {
            Log.w(TAG, "No matching active ringing alarm cached for action=${command.action}, id=${command.alarmId}")
            return false
        }

        val pendingIntent = when (command.action) {
            AlarmAction.SNOOZE -> entry.snoozeIntent
            AlarmAction.DISMISS -> entry.dismissIntent
        }

        if (pendingIntent == null) {
            Log.w(TAG, "Requested action=${command.action} unavailable for alarm=${entry.alarmId}")
            return false
        }

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val options = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                    )
                    .toBundle()
                pendingIntent.send(context, 0, null, null, null, null, options)
            } else {
                pendingIntent.send()
            }
            Log.d(TAG, "Executed ${command.action} PendingIntent for alarm=${entry.alarmId}")
            true
        } catch (e: PendingIntent.CanceledException) {
            Log.w(TAG, "Alarm PendingIntent was already canceled for alarm=${entry.alarmId}", e)
            activeAlarms.remove(entry.alarmId)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send ${command.action} PendingIntent for alarm=${entry.alarmId}", e)
            false
        }
    }

    fun clear() {
        activeAlarms.clear()
    }
}
