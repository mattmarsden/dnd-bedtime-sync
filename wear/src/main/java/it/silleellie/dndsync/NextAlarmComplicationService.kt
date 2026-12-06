package it.silleellie.dndsync

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.text.format.DateFormat
import android.util.Log
import androidx.preference.PreferenceManager
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.data.TimeRange
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import it.silleellie.dndsync.shared.PreferenceKeys
import it.silleellie.dndsync.shared.SyncMetaKeys
import it.silleellie.dndsync.shared.sync.SyncStatusFormatter
import java.time.Instant
import java.util.Date

/**
 * Exposes the paired phone's synced next alarm to any Wear OS watch face slot
 * (SHORT_TEXT and LONG_TEXT), with automatic TimeRange expiration if the watch is offline
 * when the alarm time passes.
 */
class NextAlarmComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        val icon = buildAlarmIcon()
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder("7:00 AM").build(),
                contentDescription = PlainComplicationText.Builder(
                    getString(R.string.complication_next_alarm_desc),
                ).build(),
            ).setMonochromaticImage(icon).build()

            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                text = PlainComplicationText.Builder("7:00 AM · Wake up").build(),
                contentDescription = PlainComplicationText.Builder(
                    getString(R.string.complication_next_alarm_desc),
                ).build(),
            ).setMonochromaticImage(icon).build()

            else -> null
        }
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        val alarmSync = prefs.getBoolean(
            PreferenceKeys.AlarmSync.key,
            PreferenceKeys.AlarmSync.defaultValue,
        )
        val triggerAtMs = prefs.getLong(SyncMetaKeys.NEXT_ALARM_TRIGGER_MS, 0L)
        val label = prefs.getString(SyncMetaKeys.NEXT_ALARM_LABEL, "") ?: ""
        val nowMs = System.currentTimeMillis()

        val icon = buildAlarmIcon()
        val tapAction = buildOpenAppTapAction()

        if (!alarmSync || triggerAtMs <= nowMs) {
            return buildEmptyData(request.complicationType, icon, tapAction)
        }

        val timeFormat = DateFormat.getTimeFormat(this)
        val systemTimeFormatter: (Long) -> String = { ts -> timeFormat.format(Date(ts)) }
        val shortTime = SyncStatusFormatter.formatNextAlarmShort(
            triggerAtMs = triggerAtMs,
            nowMs = nowMs,
            timeFormatter = systemTimeFormatter,
        )
        val validRange = TimeRange.before(Instant.ofEpochMilli(triggerAtMs))
        val description = PlainComplicationText.Builder(
            getString(R.string.complication_next_alarm_desc),
        ).build()

        return when (request.complicationType) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder(shortTime).build(),
                contentDescription = description,
            )
                .setMonochromaticImage(icon)
                .setTapAction(tapAction)
                .setValidTimeRange(validRange)
                .build()

            ComplicationType.LONG_TEXT -> {
                val longText = if (label.isNotBlank()) {
                    "$shortTime · $label"
                } else {
                    SyncStatusFormatter.formatNextAlarm(
                        triggerAtMs = triggerAtMs,
                        nowMs = nowMs,
                        timeFormatter = systemTimeFormatter,
                    )
                }
                LongTextComplicationData.Builder(
                    text = PlainComplicationText.Builder(longText).build(),
                    contentDescription = description,
                )
                    .setMonochromaticImage(icon)
                    .setTapAction(tapAction)
                    .setValidTimeRange(validRange)
                    .build()
            }

            else -> null
        }
    }

    private fun buildEmptyData(
        type: ComplicationType,
        icon: MonochromaticImage,
        tapAction: PendingIntent,
    ): ComplicationData? {
        val description = PlainComplicationText.Builder(
            getString(R.string.complication_next_alarm_desc),
        ).build()
        return when (type) {
            ComplicationType.SHORT_TEXT -> NoDataComplicationData(
                ShortTextComplicationData.Builder(
                    text = PlainComplicationText.Builder(
                        getString(R.string.complication_no_alarm_short),
                    ).build(),
                    contentDescription = description,
                )
                    .setMonochromaticImage(icon)
                    .setTapAction(tapAction)
                    .build(),
            )

            ComplicationType.LONG_TEXT -> NoDataComplicationData(
                LongTextComplicationData.Builder(
                    text = PlainComplicationText.Builder(
                        getString(R.string.complication_no_alarm_long),
                    ).build(),
                    contentDescription = description,
                )
                    .setMonochromaticImage(icon)
                    .setTapAction(tapAction)
                    .build(),
            )

            else -> null
        }
    }

    private fun buildAlarmIcon(): MonochromaticImage {
        return MonochromaticImage.Builder(
            Icon.createWithResource(this, R.drawable.alarm),
        ).build()
    }

    private fun buildOpenAppTapAction(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            TAP_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        private const val TAG = "NextAlarmComplication"
        private const val TAP_REQUEST_CODE = 4210

        fun requestUpdate(context: Context) {
            try {
                val component = ComponentName(context, NextAlarmComplicationService::class.java)
                ComplicationDataSourceUpdateRequester.create(context, component).requestUpdateAll()
            } catch (e: Exception) {
                Log.w(TAG, "Failed requesting complication update: ${e.message}")
            }
        }
    }
}
