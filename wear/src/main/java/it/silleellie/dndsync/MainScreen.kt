package it.silleellie.dndsync

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.preference.PreferenceManager
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeSource
import androidx.wear.compose.material.TimeTextDefaults
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.Wearable
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import it.silleellie.dndsync.shared.PreferenceKeys
import it.silleellie.dndsync.shared.SyncMetaKeys
import it.silleellie.dndsync.shared.sync.SyncPaths
import it.silleellie.dndsync.shared.sync.SyncStatusFormatter
import it.silleellie.dndsync.shared.sync.SyncValues
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Date

private val ConnectedContainer = Color(0xFF284777)
private val ConnectedContent = Color(0xFFD7E3FF)
private val OfflineContainer = Color(0xFF4C1D24)
private val OfflineContent = Color(0xFFFFB4AB)
private val GrantedTint = Color(0xFF8FD9A8)
private val GrantedSecondary = Color(0xFFB8DEC4)
private val DeniedTint = Color(0xFFFFB4AB)
private val DeniedSecondary = Color(0xFFF5B8B0)
private val StatusChipBackground = Color(0xFF1F2228)
private val AlarmAccentBlue = Color(0xFFA8C7FA)

data class WatchUiState(
    val phoneName: String = "Paired Phone",
    val isConnected: Boolean = true,
    val isSyncing: Boolean = false,
    val lastSyncedText: String = "Synced just now",
    val liveDndActive: Boolean = false,
    val liveBedtimeActive: Boolean = false,
    val alarmSyncEnabled: Boolean = false,
    val nextAlarmTimeText: String? = null,
    val nextAlarmSubtitle: String = "",
    val dndPermissionGranted: Boolean = true,
    val secureSettingsPermissionGranted: Boolean = true,
    val showNotificationsPermission: Boolean = false,
    val notificationsPermissionGranted: Boolean = true,
    val showFullScreenIntentPermission: Boolean = false,
    val fullScreenIntentGranted: Boolean = true,
    val versionName: String = BuildConfig.VERSION_NAME,
)

@OptIn(ExperimentalHorologistApi::class)
@Composable
fun MainScreen(context: Context) {
    val prefs = remember(context) { PreferenceManager.getDefaultSharedPreferences(context) }
    val defaultPhoneName = stringResource(R.string.default_phone_name)
    val coroutineScope = rememberCoroutineScope()

    var dndPermissionGranted by remember { mutableStateOf(checkDNDPermission(context)) }
    var secureSettingsPermissionGranted by remember { mutableStateOf(checkSecureSettingsPermission(context)) }
    var notificationsPermissionGranted by remember { mutableStateOf(checkNotificationsPermission(context)) }
    var fullScreenIntentGranted by remember { mutableStateOf(checkFullScreenIntentPermission(context)) }
    var isConnected by remember { mutableStateOf(false) }
    var pairedPhoneName by remember {
        mutableStateOf(prefs.getString(SyncMetaKeys.PAIRED_NODE_NAME, null) ?: defaultPhoneName)
    }
    var lastSyncedAtMs by remember { mutableLongStateOf(prefs.getLong(SyncMetaKeys.LAST_SYNCED_AT_MS, 0L)) }
    var liveDndActive by remember { mutableStateOf(readWatchDndActive(context)) }
    var liveBedtimeActive by remember { mutableStateOf(readWatchBedtimeActive(context)) }
    var alarmSyncEnabled by remember {
        mutableStateOf(prefs.getBoolean(PreferenceKeys.AlarmSync.key, PreferenceKeys.AlarmSync.defaultValue))
    }
    var nextAlarmTriggerAtMs by remember {
        mutableLongStateOf(prefs.getLong(SyncMetaKeys.NEXT_ALARM_TRIGGER_MS, 0L))
    }
    var nextAlarmLabel by remember {
        mutableStateOf(prefs.getString(SyncMetaKeys.NEXT_ALARM_LABEL, "") ?: "")
    }
    var isSyncing by remember { mutableStateOf(false) }

    fun refreshLocalStatus() {
        dndPermissionGranted = checkDNDPermission(context)
        secureSettingsPermissionGranted = checkSecureSettingsPermission(context)
        notificationsPermissionGranted = checkNotificationsPermission(context)
        fullScreenIntentGranted = checkFullScreenIntentPermission(context)
        lastSyncedAtMs = prefs.getLong(SyncMetaKeys.LAST_SYNCED_AT_MS, 0L)
        liveDndActive = readWatchDndActive(context)
        liveBedtimeActive = readWatchBedtimeActive(context)
        alarmSyncEnabled = prefs.getBoolean(PreferenceKeys.AlarmSync.key, PreferenceKeys.AlarmSync.defaultValue)
        nextAlarmTriggerAtMs = prefs.getLong(SyncMetaKeys.NEXT_ALARM_TRIGGER_MS, 0L)
        nextAlarmLabel = prefs.getString(SyncMetaKeys.NEXT_ALARM_LABEL, "") ?: ""
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsPermissionGranted = granted
    }

    fun applyCapability(info: CapabilityInfo) {
        val nodes = info.nodes
        isConnected = nodes.isNotEmpty()
        val bestNode = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
        val name = bestNode?.displayName?.takeIf { it.isNotBlank() }
        if (name != null) {
            pairedPhoneName = name
            prefs.edit().putString(SyncMetaKeys.PAIRED_NODE_NAME, name).apply()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    LaunchedEffect(lifecycleState) {
        if (lifecycleState == Lifecycle.State.RESUMED) {
            refreshLocalStatus()
            try {
                val info = Wearable.getCapabilityClient(context)
                    .getCapability(SyncPaths.CAPABILITY_NAME, CapabilityClient.FILTER_REACHABLE)
                    .await()
                applyCapability(info)
            } catch (e: Exception) {
                Log.e("WearMainScreen", "Failed to query phone capability", e)
            }
        }
    }

    DisposableEffect(context) {
        val capabilityClient = Wearable.getCapabilityClient(context)
        val capListener = CapabilityClient.OnCapabilityChangedListener { info ->
            applyCapability(info)
        }
        capabilityClient.addListener(capListener, SyncPaths.CAPABILITY_NAME)

        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                SyncMetaKeys.LAST_SYNCED_AT_MS,
                SyncMetaKeys.NEXT_ALARM_TRIGGER_MS,
                SyncMetaKeys.NEXT_ALARM_LABEL,
                PreferenceKeys.AlarmSync.key,
                -> refreshLocalStatus()
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(prefListener)

        onDispose {
            capabilityClient.removeListener(capListener, SyncPaths.CAPABILITY_NAME)
            prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        }
    }

    val systemTimeFormatter: (Long) -> String = { ts ->
        DateFormat.getTimeFormat(context).format(Date(ts))
    }
    val nowMs = System.currentTimeMillis()
    val hasUpcomingAlarm = nextAlarmTriggerAtMs > nowMs
    val nextAlarmTimeText = if (hasUpcomingAlarm) {
        SyncStatusFormatter.formatNextAlarmShort(
            triggerAtMs = nextAlarmTriggerAtMs,
            nowMs = nowMs,
            timeFormatter = systemTimeFormatter,
        )
    } else {
        null
    }
    val nextAlarmSubtitle = if (hasUpcomingAlarm) {
        val dayAndTime = SyncStatusFormatter.formatNextAlarm(
            triggerAtMs = nextAlarmTriggerAtMs,
            nowMs = nowMs,
            timeFormatter = systemTimeFormatter,
        )
        val dayPrefix = dayAndTime.substringBefore(" · ", "")
        when {
            dayPrefix.isNotBlank() && nextAlarmLabel.isNotBlank() -> "$dayPrefix · $nextAlarmLabel"
            nextAlarmLabel.isNotBlank() -> nextAlarmLabel
            dayPrefix.isNotBlank() -> dayPrefix
            else -> ""
        }
    } else {
        ""
    }

    WatchMainScreenContent(
        state = WatchUiState(
            phoneName = pairedPhoneName,
            isConnected = isConnected,
            isSyncing = isSyncing,
            lastSyncedText = SyncStatusFormatter.formatLastSynced(
                lastSyncedAtMs = lastSyncedAtMs,
                timeFormatter = systemTimeFormatter,
            ),
            liveDndActive = liveDndActive,
            liveBedtimeActive = liveBedtimeActive,
            alarmSyncEnabled = alarmSyncEnabled,
            nextAlarmTimeText = nextAlarmTimeText,
            nextAlarmSubtitle = nextAlarmSubtitle,
            dndPermissionGranted = dndPermissionGranted,
            secureSettingsPermissionGranted = secureSettingsPermissionGranted,
            showNotificationsPermission = alarmSyncEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            notificationsPermissionGranted = notificationsPermissionGranted,
            showFullScreenIntentPermission = alarmSyncEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            fullScreenIntentGranted = fullScreenIntentGranted,
        ),
        onSyncClick = {
            coroutineScope.launch {
                isSyncing = true
                try {
                    WatchSyncClient.requestPhoneSync(context)
                    refreshLocalStatus()
                } finally {
                    isSyncing = false
                }
            }
        },
        onDndPermissionClick = {
            refreshLocalStatus()
            if (!dndPermissionGranted) {
                openSetupGuideOnPhone(coroutineScope, context)
            }
        },
        onSecureSettingsPermissionClick = {
            refreshLocalStatus()
            if (!secureSettingsPermissionGranted) {
                openSetupGuideOnPhone(coroutineScope, context)
            }
        },
        onNotificationsPermissionClick = {
            refreshLocalStatus()
            if (!notificationsPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onFullScreenIntentPermissionClick = {
            refreshLocalStatus()
            if (!fullScreenIntentGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                openFullScreenIntentSettings(coroutineScope, context)
            }
        },
    )
}

@OptIn(ExperimentalHorologistApi::class)
@Composable
fun WatchMainScreenContent(
    state: WatchUiState,
    timeSource: TimeSource = TimeTextDefaults.timeSource(TimeTextDefaults.timeFormat()),
    onSyncClick: () -> Unit = {},
    onDndPermissionClick: () -> Unit = {},
    onSecureSettingsPermissionClick: () -> Unit = {},
    onNotificationsPermissionClick: () -> Unit = {},
    onFullScreenIntentPermissionClick: () -> Unit = {},
) {
    Page(timeSource = timeSource) {
        item {
            Text(
                text = stringResource(R.string.app_title_short),
                style = MaterialTheme.typography.caption2,
                color = Color(0xFFABC7FF),
                fontWeight = FontWeight.SemiBold,
            )
        }
        item {
            WatchHeroStatusCard(
                phoneName = state.phoneName,
                isConnected = state.isConnected,
                isSyncing = state.isSyncing,
                lastSyncedText = state.lastSyncedText,
                dndActive = state.liveDndActive,
                bedtimeActive = state.liveBedtimeActive,
                onSyncClick = onSyncClick,
            )
        }
        if (state.alarmSyncEnabled) {
            item {
                WatchNextAlarmCard(
                    nextAlarmTimeText = state.nextAlarmTimeText,
                    nextAlarmSubtitle = state.nextAlarmSubtitle,
                )
            }
        }
        item {
            Text(
                text = stringResource(R.string.setup_status_header),
                style = MaterialTheme.typography.caption3,
                color = Color(0xFF9AA0A6),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        item {
            PermissionChip(
                title = stringResource(R.string.dnd_permission_title),
                granted = state.dndPermissionGranted,
                iconRes = if (state.dndPermissionGranted) R.drawable.do_not_disturb_on else R.drawable.do_not_disturb_off,
                onClick = onDndPermissionClick,
            )
        }
        item {
            PermissionChip(
                title = stringResource(R.string.secure_settings_permission_title),
                granted = state.secureSettingsPermissionGranted,
                iconRes = if (state.secureSettingsPermissionGranted) R.drawable.lock else R.drawable.no_encryption,
                onClick = onSecureSettingsPermissionClick,
            )
        }
        if (state.showNotificationsPermission) {
            item {
                PermissionChip(
                    title = stringResource(R.string.notifications_permission_title),
                    granted = state.notificationsPermissionGranted,
                    deniedSubtitleRes = R.string.tap_to_grant,
                    iconRes = R.drawable.notifications_active,
                    onClick = onNotificationsPermissionClick,
                )
            }
        }
        if (state.showFullScreenIntentPermission) {
            item {
                PermissionChip(
                    title = stringResource(R.string.fsi_permission_title),
                    granted = state.fullScreenIntentGranted,
                    deniedSubtitleRes = R.string.tap_to_grant,
                    iconRes = R.drawable.alarm,
                    onClick = onFullScreenIntentPermissionClick,
                )
            }
        }
        item {
            Text(
                text = "v${state.versionName}",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF7C8089),
                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
            )
        }
    }
}

@Composable
private fun WatchHeroStatusCard(
    phoneName: String,
    isConnected: Boolean,
    isSyncing: Boolean,
    lastSyncedText: String,
    dndActive: Boolean,
    bedtimeActive: Boolean,
    onSyncClick: () -> Unit,
) {
    val containerColor = if (isConnected) ConnectedContainer else OfflineContainer
    val contentColor = if (isConnected) ConnectedContent else OfflineContent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.2f)),
            ) {
                Icon(
                    painter = painterResource(
                        if (isConnected) R.drawable.mobile_friendly else R.drawable.mobile_off,
                    ),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = phoneName,
                    color = contentColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(),
                )
                val subtitle = when {
                    isSyncing -> stringResource(R.string.status_syncing)
                    isConnected -> lastSyncedText
                    else -> stringResource(R.string.status_offline_queued)
                }
                Text(
                    text = subtitle,
                    color = contentColor.copy(alpha = 0.85f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.2f))
                    .clickable(enabled = !isSyncing, onClick = onSyncClick),
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        indicatorColor = contentColor,
                        trackColor = contentColor.copy(alpha = 0.2f),
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp),
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.sync),
                        contentDescription = stringResource(R.string.action_sync_now),
                        tint = contentColor,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(7.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(contentColor.copy(alpha = 0.18f)),
        )
        Spacer(modifier = Modifier.height(6.dp))

        // Flat, non-interactive read-only status strip matching the Phone Hero Card
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            WatchModeReadout(
                iconRes = R.drawable.do_not_disturb_on,
                label = stringResource(R.string.mode_dnd_label),
                active = dndActive,
                contentColor = contentColor,
            )
            WatchModeReadout(
                iconRes = R.drawable.bedtime,
                label = stringResource(R.string.mode_bedtime_label),
                active = bedtimeActive,
                contentColor = contentColor,
            )
        }
    }
}

@Composable
private fun WatchModeReadout(
    iconRes: Int,
    label: String,
    active: Boolean,
    contentColor: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = contentColor.copy(alpha = 0.8f),
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = label,
            fontSize = 10.sp,
            color = contentColor.copy(alpha = 0.8f),
            maxLines = 1,
        )
        Text(
            text = stringResource(if (active) R.string.state_active else R.string.state_off),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun WatchNextAlarmCard(
    nextAlarmTimeText: String?,
    nextAlarmSubtitle: String,
) {
    val hasUpcoming = !nextAlarmTimeText.isNullOrBlank()
    val primaryText = if (hasUpcoming) {
        stringResource(R.string.next_alarm_title, nextAlarmTimeText!!)
    } else {
        stringResource(R.string.next_alarm_none)
    }
    val secondaryText = if (hasUpcoming) nextAlarmSubtitle else ""

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(StatusChipBackground)
            .border(
                width = 1.dp,
                color = if (hasUpcoming) AlarmAccentBlue.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(50),
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(AlarmAccentBlue.copy(alpha = if (hasUpcoming) 0.18f else 0.08f)),
        ) {
            Icon(
                painter = painterResource(R.drawable.alarm),
                contentDescription = null,
                tint = if (hasUpcoming) AlarmAccentBlue else Color(0xFF9AA0A6),
                modifier = Modifier.size(14.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = primaryText,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (secondaryText.isNotEmpty()) {
                Text(
                    text = secondaryText,
                    color = AlarmAccentBlue,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PermissionChip(
    title: String,
    granted: Boolean,
    iconRes: Int,
    deniedSubtitleRes: Int = R.string.tap_for_adb_guide,
    onClick: () -> Unit,
) {
    Chip(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        label = {
            Text(
                text = title,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        secondaryLabel = {
            Text(
                text = stringResource(if (granted) R.string.granted else deniedSubtitleRes),
                color = if (granted) GrantedSecondary else DeniedSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        icon = {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = title,
                tint = if (granted) GrantedTint else DeniedTint,
            )
        },
        colors = ChipDefaults.chipColors(backgroundColor = StatusChipBackground),
    )
}

fun checkDNDPermission(context: Context): Boolean {
    val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    return notificationManager.isNotificationPolicyAccessGranted
}

fun checkSecureSettingsPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.WRITE_SECURE_SETTINGS,
    ) == PackageManager.PERMISSION_GRANTED
}

fun checkNotificationsPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

fun checkFullScreenIntentPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.canUseFullScreenIntent()
    } else {
        true
    }
}

private fun openFullScreenIntentSettings(coroutineScope: CoroutineScope, context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        try {
            val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return
        } catch (e: Exception) {
            Log.w("WearMainScreen", "Full-screen intent settings screen unavailable on watch; opening phone guide", e)
        }
    }
    openSetupGuideOnPhone(coroutineScope, context)
}

private fun readWatchDndActive(context: Context): Boolean {
    val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    return SyncValues.isDndActive(notificationManager.currentInterruptionFilter)
}

private fun readWatchBedtimeActive(context: Context): Boolean {
    return WatchSyncClient.readBedtimeState(context) == SyncValues.BEDTIME_ON
}

/**
 * Opens the watch ADB setup guide on the paired phone using Jetpack's native RemoteActivityHelper.
 */
private fun openSetupGuideOnPhone(coroutineScope: CoroutineScope, context: Context) {
    coroutineScope.launch(Dispatchers.IO) {
        try {
            val remoteActivityHelper = RemoteActivityHelper(context)
            val intent = Intent(Intent.ACTION_VIEW)
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .setData(Uri.parse(SyncPaths.WATCH_SETUP_GUIDE_URL))

            remoteActivityHelper.startRemoteActivity(intent).await()

            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    context.getString(R.string.link_opened_on_phone),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        } catch (e: Exception) {
            Log.e("WearMainScreen", "Failed to open setup guide on phone", e)
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    context.getString(R.string.link_open_error),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
}
