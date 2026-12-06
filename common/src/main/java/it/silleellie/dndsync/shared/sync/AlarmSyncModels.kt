package it.silleellie.dndsync.shared.sync

import com.google.android.gms.wearable.DataMap
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

data class PhoneAlarmState(
    val nextAlarmTriggerAtMs: Long = 0L,
    val nextAlarmLabel: String = "",
    val nextAlarmPackage: String = "",
    val updatedAtMs: Long = 0L,
    val originNodeId: String = "",
) {
    fun hasUpcomingAlarm(nowMs: Long = System.currentTimeMillis()): Boolean {
        return nextAlarmTriggerAtMs > nowMs
    }

    fun toKeyValues(): Map<String, Any> = mapOf(
        KEY_NEXT_ALARM_TRIGGER_MS to nextAlarmTriggerAtMs,
        KEY_NEXT_ALARM_LABEL to nextAlarmLabel,
        KEY_NEXT_ALARM_PACKAGE to nextAlarmPackage,
        KEY_UPDATED_AT_MS to updatedAtMs,
        KEY_ORIGIN_NODE_ID to originNodeId,
    )

    fun writeTo(dataMap: DataMap) {
        dataMap.putLong(KEY_NEXT_ALARM_TRIGGER_MS, nextAlarmTriggerAtMs)
        dataMap.putString(KEY_NEXT_ALARM_LABEL, nextAlarmLabel)
        dataMap.putString(KEY_NEXT_ALARM_PACKAGE, nextAlarmPackage)
        dataMap.putLong(KEY_UPDATED_AT_MS, updatedAtMs)
        dataMap.putString(KEY_ORIGIN_NODE_ID, originNodeId)
    }

    companion object {
        const val KEY_NEXT_ALARM_TRIGGER_MS = "next_alarm_trigger_ms"
        const val KEY_NEXT_ALARM_LABEL = "next_alarm_label"
        const val KEY_NEXT_ALARM_PACKAGE = "next_alarm_package"
        const val KEY_UPDATED_AT_MS = "alarm_updated_at_ms"
        const val KEY_ORIGIN_NODE_ID = "origin_node_id"

        fun fromKeyValues(map: Map<String, Any?>): PhoneAlarmState = PhoneAlarmState(
            nextAlarmTriggerAtMs = (map[KEY_NEXT_ALARM_TRIGGER_MS] as? Number)?.toLong() ?: 0L,
            nextAlarmLabel = map[KEY_NEXT_ALARM_LABEL] as? String ?: "",
            nextAlarmPackage = map[KEY_NEXT_ALARM_PACKAGE] as? String ?: "",
            updatedAtMs = (map[KEY_UPDATED_AT_MS] as? Number)?.toLong() ?: 0L,
            originNodeId = map[KEY_ORIGIN_NODE_ID] as? String ?: "",
        )

        fun fromDataMap(dataMap: DataMap): PhoneAlarmState = PhoneAlarmState(
            nextAlarmTriggerAtMs = dataMap.getLong(KEY_NEXT_ALARM_TRIGGER_MS, 0L),
            nextAlarmLabel = dataMap.getString(KEY_NEXT_ALARM_LABEL, "") ?: "",
            nextAlarmPackage = dataMap.getString(KEY_NEXT_ALARM_PACKAGE, "") ?: "",
            updatedAtMs = dataMap.getLong(KEY_UPDATED_AT_MS, 0L),
            originNodeId = dataMap.getString(KEY_ORIGIN_NODE_ID, "") ?: "",
        )
    }
}

enum class AlarmAction(val wireCode: Byte) {
    SNOOZE(1),
    DISMISS(2),
    ;

    companion object {
        fun fromWireCode(code: Byte): AlarmAction? = entries.firstOrNull { it.wireCode == code }
    }
}

data class AlarmRingEvent(
    val alarmId: String,
    val label: String,
    val triggerTimeMs: Long,
    val canSnooze: Boolean,
    val canDismiss: Boolean,
    val sentAtMs: Long,
) {
    /**
     * Prevents stale ghost rings on Bluetooth reconnect while tolerating minor negative clock skew
     * (e.g. watch clock a few seconds behind phone clock).
     */
    fun isFresh(
        nowMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = DEFAULT_MAX_AGE_MS,
        maxFutureSkewMs: Long = DEFAULT_MAX_FUTURE_SKEW_MS,
    ): Boolean {
        if (sentAtMs <= 0L) return false
        val ageMs = nowMs - sentAtMs
        return ageMs <= maxAgeMs && ageMs >= -maxFutureSkewMs
    }

    fun toByteArray(): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { dos ->
            dos.writeByte(WIRE_VERSION)
            dos.writeUTF(alarmId)
            dos.writeUTF(label)
            dos.writeLong(triggerTimeMs)
            dos.writeBoolean(canSnooze)
            dos.writeBoolean(canDismiss)
            dos.writeLong(sentAtMs)
        }
        return out.toByteArray()
    }

    companion object {
        private const val WIRE_VERSION = 1
        const val DEFAULT_MAX_AGE_MS = 120_000L
        const val DEFAULT_MAX_FUTURE_SKEW_MS = 30_000L

        fun fromByteArray(bytes: ByteArray): AlarmRingEvent? {
            return try {
                DataInputStream(ByteArrayInputStream(bytes)).use { dis ->
                    val version = dis.readByte().toInt()
                    if (version != WIRE_VERSION) return null
                    AlarmRingEvent(
                        alarmId = dis.readUTF(),
                        label = dis.readUTF(),
                        triggerTimeMs = dis.readLong(),
                        canSnooze = dis.readBoolean(),
                        canDismiss = dis.readBoolean(),
                        sentAtMs = dis.readLong(),
                    )
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}

data class AlarmStopEvent(
    val alarmId: String,
    val sentAtMs: Long,
) {
    fun toByteArray(): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { dos ->
            dos.writeByte(WIRE_VERSION)
            dos.writeUTF(alarmId)
            dos.writeLong(sentAtMs)
        }
        return out.toByteArray()
    }

    companion object {
        private const val WIRE_VERSION = 1

        fun fromByteArray(bytes: ByteArray): AlarmStopEvent? {
            return try {
                DataInputStream(ByteArrayInputStream(bytes)).use { dis ->
                    val version = dis.readByte().toInt()
                    if (version != WIRE_VERSION) return null
                    AlarmStopEvent(
                        alarmId = dis.readUTF(),
                        sentAtMs = dis.readLong(),
                    )
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}

data class AlarmActionCommand(
    val alarmId: String,
    val action: AlarmAction,
    val sentAtMs: Long,
) {
    /**
     * Prevents stale snooze/dismiss commands buffered during a Bluetooth disconnect from
     * acting on a later alarm while tolerating minor negative clock skew.
     */
    fun isFresh(
        nowMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = AlarmRingEvent.DEFAULT_MAX_AGE_MS,
        maxFutureSkewMs: Long = AlarmRingEvent.DEFAULT_MAX_FUTURE_SKEW_MS,
    ): Boolean {
        if (sentAtMs <= 0L) return false
        val ageMs = nowMs - sentAtMs
        return ageMs <= maxAgeMs && ageMs >= -maxFutureSkewMs
    }

    fun toByteArray(): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { dos ->
            dos.writeByte(WIRE_VERSION)
            dos.writeUTF(alarmId)
            dos.writeByte(action.wireCode.toInt())
            dos.writeLong(sentAtMs)
        }
        return out.toByteArray()
    }

    companion object {
        private const val WIRE_VERSION = 1

        fun fromByteArray(bytes: ByteArray): AlarmActionCommand? {
            return try {
                DataInputStream(ByteArrayInputStream(bytes)).use { dis ->
                    val version = dis.readByte().toInt()
                    if (version != WIRE_VERSION) return null
                    val alarmId = dis.readUTF()
                    val action = AlarmAction.fromWireCode(dis.readByte()) ?: return null
                    val sentAtMs = dis.readLong()
                    AlarmActionCommand(
                        alarmId = alarmId,
                        action = action,
                        sentAtMs = sentAtMs,
                    )
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
