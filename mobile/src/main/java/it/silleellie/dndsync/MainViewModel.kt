package it.silleellie.dndsync

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.preference.PreferenceManager
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.Wearable
import it.silleellie.dndsync.shared.PreferenceKeys
import it.silleellie.dndsync.shared.SyncMetaKeys
import it.silleellie.dndsync.shared.sync.SyncPaths
import it.silleellie.dndsync.shared.sync.SyncValues
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class MainViewModel(val app: Application) : AndroidViewModel(app) {
    private val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(app)
    val preferencesHelper = PreferencesHelper(app)
    private val capabilityClient = Wearable.getCapabilityClient(app)

    private val _dndSync = MutableStateFlow(preferencesHelper.getValue(PreferenceKeys.DndSync))
    val dndSync: StateFlow<Boolean> = _dndSync

    private val _dndAsBedtime = MutableStateFlow(preferencesHelper.getValue(PreferenceKeys.DndAsBedtime))
    val dndAsBedtime: StateFlow<Boolean> = _dndAsBedtime

    private val _bedtimeSync = MutableStateFlow(preferencesHelper.getValue(PreferenceKeys.BedtimeSync))
    val bedtimeSync: StateFlow<Boolean> = _bedtimeSync

    private val _watchSync = MutableStateFlow(preferencesHelper.getValue(PreferenceKeys.WatchDndSync))
    val watchSync: StateFlow<Boolean> = _watchSync

    private val _watchVibrate = MutableStateFlow(preferencesHelper.getValue(PreferenceKeys.WatchVibrate))
    val watchVibrate: StateFlow<Boolean> = _watchVibrate

    private val _alarmSync = MutableStateFlow(preferencesHelper.getValue(PreferenceKeys.AlarmSync))
    val alarmSync: StateFlow<Boolean> = _alarmSync

    private val _watchAlarmVibrate = MutableStateFlow(preferencesHelper.getValue(PreferenceKeys.WatchAlarmVibrate))
    val watchAlarmVibrate: StateFlow<Boolean> = _watchAlarmVibrate

    private val _watchAlarmSound = MutableStateFlow(preferencesHelper.getValue(PreferenceKeys.WatchAlarmSound))
    val watchAlarmSound: StateFlow<Boolean> = _watchAlarmSound

    private val _dndPermissionGranted = MutableStateFlow(checkDNDPermission())
    val dndPermissionGranted: StateFlow<Boolean> = _dndPermissionGranted

    private val _notificationState = MutableStateFlow(isNotificationListenerEnabled(app))
    val notificationState: StateFlow<Boolean> = _notificationState

    private val _connectivityState = MutableStateFlow(false)
    val connectivityState: StateFlow<Boolean> = _connectivityState

    private val _pairedWatchName = MutableStateFlow(
        prefs.getString(SyncMetaKeys.PAIRED_NODE_NAME, null) ?: app.getString(R.string.default_watch_name),
    )
    val pairedWatchName: StateFlow<String> = _pairedWatchName

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing

    private val _lastSyncedAtMs = MutableStateFlow(prefs.getLong(SyncMetaKeys.LAST_SYNCED_AT_MS, 0L))
    val lastSyncedAtMs: StateFlow<Long> = _lastSyncedAtMs

    private val _liveDndActive = MutableStateFlow(readCurrentDndActive())
    val liveDndActive: StateFlow<Boolean> = _liveDndActive

    private val _liveBedtimeActive = MutableStateFlow(readCurrentBedtimeActive())
    val liveBedtimeActive: StateFlow<Boolean> = _liveBedtimeActive

    private val _nextAlarmTriggerAtMs = MutableStateFlow(readNextAlarmTriggerAtMs())
    val nextAlarmTriggerAtMs: StateFlow<Long> = _nextAlarmTriggerAtMs

    private val _nextAlarmLabel = MutableStateFlow(prefs.getString(SyncMetaKeys.NEXT_ALARM_LABEL, "") ?: "")
    val nextAlarmLabel: StateFlow<String> = _nextAlarmLabel

    private val capabilityListener = CapabilityClient.OnCapabilityChangedListener { info ->
        applyCapabilityInfo(info)
    }

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            SyncMetaKeys.LAST_SYNCED_AT_MS -> {
                _lastSyncedAtMs.value = prefs.getLong(SyncMetaKeys.LAST_SYNCED_AT_MS, 0L)
            }
            SyncMetaKeys.LAST_PHONE_DND_FILTER -> {
                _liveDndActive.value = readCurrentDndActive()
            }
            SyncMetaKeys.LAST_PHONE_BEDTIME_STATE -> {
                _liveBedtimeActive.value = readCurrentBedtimeActive()
            }
            SyncMetaKeys.NEXT_ALARM_TRIGGER_MS,
            SyncMetaKeys.NEXT_ALARM_LABEL,
            -> {
                _nextAlarmTriggerAtMs.value = readNextAlarmTriggerAtMs()
                _nextAlarmLabel.value = prefs.getString(SyncMetaKeys.NEXT_ALARM_LABEL, "") ?: ""
            }
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
        capabilityClient.addListener(capabilityListener, SyncPaths.CAPABILITY_NAME)
        refreshStates()
        pushConfigToWatch()
    }

    override fun onCleared() {
        capabilityClient.removeListener(capabilityListener, SyncPaths.CAPABILITY_NAME)
        prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        super.onCleared()
    }

    fun refreshStates() {
        _dndSync.value = preferencesHelper.getValue(PreferenceKeys.DndSync)
        _dndAsBedtime.value = preferencesHelper.getValue(PreferenceKeys.DndAsBedtime)
        _bedtimeSync.value = preferencesHelper.getValue(PreferenceKeys.BedtimeSync)
        _watchSync.value = preferencesHelper.getValue(PreferenceKeys.WatchDndSync)
        _watchVibrate.value = preferencesHelper.getValue(PreferenceKeys.WatchVibrate)
        _alarmSync.value = preferencesHelper.getValue(PreferenceKeys.AlarmSync)
        _watchAlarmVibrate.value = preferencesHelper.getValue(PreferenceKeys.WatchAlarmVibrate)
        _watchAlarmSound.value = preferencesHelper.getValue(PreferenceKeys.WatchAlarmSound)

        _dndPermissionGranted.value = checkDNDPermission()
        _notificationState.value = isNotificationListenerEnabled(app)
        _lastSyncedAtMs.value = prefs.getLong(SyncMetaKeys.LAST_SYNCED_AT_MS, 0L)
        _liveDndActive.value = readCurrentDndActive()
        _liveBedtimeActive.value = readCurrentBedtimeActive()
        _nextAlarmTriggerAtMs.value = readNextAlarmTriggerAtMs()
        _nextAlarmLabel.value = prefs.getString(SyncMetaKeys.NEXT_ALARM_LABEL, "") ?: ""

        viewModelScope.launch {
            refreshConnectivity()
            if (_alarmSync.value) {
                PhoneSyncClient.publishAlarmState(app, prefs)
            }
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                refreshConnectivity()
                val notificationManager =
                    app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val currentFilter = notificationManager.currentInterruptionFilter
                _liveDndActive.value = SyncValues.isDndActive(currentFilter)
                _liveBedtimeActive.value = readCurrentBedtimeActive()
                _nextAlarmTriggerAtMs.value = readNextAlarmTriggerAtMs()

                PhoneSyncClient.publishConfig(app, prefs)
                PhoneSyncClient.publishPhoneState(
                    context = app,
                    prefs = prefs,
                    dndFilter = currentFilter,
                    forceTimestamp = true,
                )
                PhoneSyncClient.publishAlarmState(app, prefs)
                PhoneSyncClient.requestPeerSync(app)
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun setDndSync(value: Boolean) {
        _dndSync.value = value
        preferencesHelper.setValue(PreferenceKeys.DndSync, value)
        pushConfigToWatch()
    }

    fun setDndAsBedtime(value: Boolean) {
        _dndAsBedtime.value = value
        preferencesHelper.setValue(PreferenceKeys.DndAsBedtime, value)
        pushConfigToWatch()
    }

    fun setBedtimeSync(value: Boolean) {
        _bedtimeSync.value = value
        preferencesHelper.setValue(PreferenceKeys.BedtimeSync, value)
        pushConfigToWatch()
    }

    fun setWatchSync(value: Boolean) {
        _watchSync.value = value
        preferencesHelper.setValue(PreferenceKeys.WatchDndSync, value)
        pushConfigToWatch()
    }

    fun setWatchVibrate(value: Boolean) {
        _watchVibrate.value = value
        preferencesHelper.setValue(PreferenceKeys.WatchVibrate, value)
        pushConfigToWatch()
    }

    fun setAlarmSync(value: Boolean) {
        _alarmSync.value = value
        preferencesHelper.setValue(PreferenceKeys.AlarmSync, value)
        viewModelScope.launch {
            PhoneSyncClient.publishConfig(app, prefs)
            if (value) {
                PhoneSyncClient.publishAlarmState(app, prefs)
                _nextAlarmTriggerAtMs.value = readNextAlarmTriggerAtMs()
            } else {
                PhoneSyncClient.clearAlarmState(app, prefs, force = true)
                _nextAlarmTriggerAtMs.value = 0L
                _nextAlarmLabel.value = ""
            }
        }
    }

    fun setWatchAlarmVibrate(value: Boolean) {
        _watchAlarmVibrate.value = value
        preferencesHelper.setValue(PreferenceKeys.WatchAlarmVibrate, value)
        pushConfigToWatch()
    }

    fun setWatchAlarmSound(value: Boolean) {
        _watchAlarmSound.value = value
        preferencesHelper.setValue(PreferenceKeys.WatchAlarmSound, value)
        pushConfigToWatch()
    }

    fun resetToDefaults() {
        for (pref in PreferenceKeys.entries) {
            preferencesHelper.setValue(pref, pref.defaultValue)
        }
        _dndSync.value = PreferenceKeys.DndSync.defaultValue
        _dndAsBedtime.value = PreferenceKeys.DndAsBedtime.defaultValue
        _bedtimeSync.value = PreferenceKeys.BedtimeSync.defaultValue
        _watchSync.value = PreferenceKeys.WatchDndSync.defaultValue
        _watchVibrate.value = PreferenceKeys.WatchVibrate.defaultValue
        _alarmSync.value = PreferenceKeys.AlarmSync.defaultValue
        _watchAlarmVibrate.value = PreferenceKeys.WatchAlarmVibrate.defaultValue
        _watchAlarmSound.value = PreferenceKeys.WatchAlarmSound.defaultValue
        _nextAlarmTriggerAtMs.value = 0L
        _nextAlarmLabel.value = ""

        viewModelScope.launch {
            PhoneSyncClient.publishConfig(app, prefs)
            if (PreferenceKeys.AlarmSync.defaultValue) {
                PhoneSyncClient.publishAlarmState(app, prefs)
            } else {
                PhoneSyncClient.clearAlarmState(app, prefs, force = true)
            }
        }
    }

    fun requestNotificationPermission() {
        _notificationState.value = isNotificationListenerEnabled(app)
        if (!_notificationState.value) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            app.startActivity(intent)
        }
    }

    private fun pushConfigToWatch() {
        viewModelScope.launch {
            PhoneSyncClient.publishConfig(app, prefs)
        }
    }

    private fun readNextAlarmTriggerAtMs(): Long {
        val live = PhoneSyncClient.readNextAlarmClock(app).triggerAtMs
        return if (live > 0L) live else prefs.getLong(SyncMetaKeys.NEXT_ALARM_TRIGGER_MS, 0L)
    }

    private suspend fun refreshConnectivity() {
        try {
            val info = capabilityClient.getCapability(
                SyncPaths.CAPABILITY_NAME,
                CapabilityClient.FILTER_REACHABLE,
            ).await()
            applyCapabilityInfo(info)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query watch capability", e)
            _connectivityState.value = false
        }
    }

    private fun applyCapabilityInfo(info: CapabilityInfo) {
        val nodes = info.nodes
        _connectivityState.value = nodes.isNotEmpty()
        val bestNode = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
        val name = bestNode?.displayName?.takeIf { it.isNotBlank() }
        if (name != null) {
            _pairedWatchName.value = name
            prefs.edit().putString(SyncMetaKeys.PAIRED_NODE_NAME, name).apply()
        }
    }

    private fun readCurrentDndActive(): Boolean {
        val notificationManager =
            app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val filter = notificationManager.currentInterruptionFilter
        return SyncValues.isDndActive(filter)
    }

    private fun readCurrentBedtimeActive(): Boolean {
        return prefs.getInt(SyncMetaKeys.LAST_PHONE_BEDTIME_STATE, SyncValues.UNSET) ==
            SyncValues.BEDTIME_ON
    }

    private fun isNotificationListenerEnabled(context: Context): Boolean {
        val packageName = context.packageName
        val enabledListeners =
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        return enabledListeners != null && enabledListeners.contains(packageName)
    }

    private fun checkDNDPermission(): Boolean {
        val notificationManager =
            app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return notificationManager.isNotificationPolicyAccessGranted
    }

    companion object {
        private const val TAG = "MainViewModel"
    }
}
