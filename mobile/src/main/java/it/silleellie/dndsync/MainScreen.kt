package it.silleellie.dndsync

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import it.silleellie.dndsync.shared.sync.SyncPaths
import it.silleellie.dndsync.shared.sync.SyncStatusFormatter

data class MobileUiState(
    val dndSync: Boolean = true,
    val dndAsBedtime: Boolean = false,
    val bedtimeSync: Boolean = true,
    val watchSync: Boolean = false,
    val watchVibrate: Boolean = false,
    val permissionsGranted: Boolean = true,
    val connectivityState: Boolean = true,
    val pairedWatchName: String = "Wear OS Watch",
    val isSyncing: Boolean = false,
    val lastSyncedText: String = "Synced just now",
    val liveDndActive: Boolean = false,
    val liveBedtimeActive: Boolean = false,
    val versionName: String = BuildConfig.VERSION_NAME,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(context: Context) {
    val viewModel = viewModel<MainViewModel>()
    val dndSync by viewModel.dndSync.collectAsState()
    val dndAsBedtime by viewModel.dndAsBedtime.collectAsState()
    val bedtimeSync by viewModel.bedtimeSync.collectAsState()
    val watchSync by viewModel.watchSync.collectAsState()
    val watchVibrate by viewModel.watchVibrate.collectAsState()
    val dndPermissionGranted by viewModel.dndPermissionGranted.collectAsState()
    val notificationState by viewModel.notificationState.collectAsState()
    val connectivityState by viewModel.connectivityState.collectAsState()
    val pairedWatchName by viewModel.pairedWatchName.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val lastSyncedAtMs by viewModel.lastSyncedAtMs.collectAsState()
    val liveDndActive by viewModel.liveDndActive.collectAsState()
    val liveBedtimeActive by viewModel.liveBedtimeActive.collectAsState()

    val permissionsGranted = dndPermissionGranted && notificationState
    var isDialogOpen by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    LaunchedEffect(lifecycleState) {
        if (lifecycleState == Lifecycle.State.RESUMED) {
            viewModel.refreshStates()
        }
    }

    if (isDialogOpen) {
        AlertDialog(
            icon = {
                Icon(Icons.Rounded.Notifications, contentDescription = null)
            },
            title = {
                Text(
                    text = stringResource(R.string.notifications_permission_title),
                    textAlign = TextAlign.Center,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.about_notification_permission_desc),
                    textAlign = TextAlign.Center,
                )
            },
            onDismissRequest = { isDialogOpen = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        isDialogOpen = false
                        viewModel.requestNotificationPermission()
                    },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { isDialogOpen = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    MainScreenContent(
        state = MobileUiState(
            dndSync = dndSync,
            dndAsBedtime = dndAsBedtime,
            bedtimeSync = bedtimeSync,
            watchSync = watchSync,
            watchVibrate = watchVibrate,
            permissionsGranted = permissionsGranted,
            connectivityState = connectivityState,
            pairedWatchName = pairedWatchName,
            isSyncing = isSyncing,
            lastSyncedText = SyncStatusFormatter.formatLastSynced(lastSyncedAtMs),
            liveDndActive = liveDndActive,
            liveBedtimeActive = liveBedtimeActive,
        ),
        onOpenRepo = {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(SyncPaths.REPO_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        },
        onSyncClick = { viewModel.syncNow() },
        onOpenPermissionDialog = { isDialogOpen = true },
        onDndSyncChange = { viewModel.setDndSync(it) },
        onBedtimeSyncChange = { viewModel.setBedtimeSync(it) },
        onDndAsBedtimeChange = { viewModel.setDndAsBedtime(it) },
        onWatchSyncChange = { viewModel.setWatchSync(it) },
        onWatchVibrateChange = { viewModel.setWatchVibrate(it) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreenContent(
    state: MobileUiState,
    onOpenRepo: () -> Unit = {},
    onSyncClick: () -> Unit = {},
    onOpenPermissionDialog: () -> Unit = {},
    onDndSyncChange: (Boolean) -> Unit = {},
    onBedtimeSyncChange: (Boolean) -> Unit = {},
    onDndAsBedtimeChange: (Boolean) -> Unit = {},
    onWatchSyncChange: (Boolean) -> Unit = {},
    onWatchVibrateChange: (Boolean) -> Unit = {},
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onOpenRepo) {
                        Icon(
                            painterResource(R.drawable.github),
                            tint = MaterialTheme.colorScheme.onSurface,
                            contentDescription = "GitHub",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
            )
        },
        content = { padding ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 20.dp),
            ) {
                HeroStatusCard(
                    deviceName = state.pairedWatchName,
                    isConnected = state.connectivityState,
                    isSyncing = state.isSyncing,
                    lastSyncedText = state.lastSyncedText,
                    dndActive = state.liveDndActive,
                    bedtimeActive = state.liveBedtimeActive,
                    onSyncClick = onSyncClick,
                )

                if (!state.permissionsGranted) {
                    PermissionWarningBanner(onClick = onOpenPermissionDialog)
                }

                // Phone -> Watch
                ConfigurationGroup(R.string.phone_to_watch_header) {
                    item(
                        leadingText = R.string.sync_dnd_title,
                        supportingText = R.string.sync_dnd_desc,
                        icon = {
                            Icon(
                                painterResource(R.drawable.do_not_disturb_on),
                                contentDescription = null,
                            )
                        },
                        checked = state.dndSync,
                        onCheckedChange = onDndSyncChange,
                        enabled = state.permissionsGranted,
                    )
                    item(
                        leadingText = R.string.sync_bedtime_title,
                        supportingText = R.string.sync_bedtime_desc,
                        icon = {
                            Icon(
                                painterResource(R.drawable.bedtime),
                                contentDescription = null,
                            )
                        },
                        checked = state.bedtimeSync,
                        onCheckedChange = onBedtimeSyncChange,
                        enabled = state.permissionsGranted,
                    )
                    item(
                        leadingText = R.string.sync_dnd_as_bedtime_title,
                        supportingText = R.string.sync_dnd_as_bedtime_desc,
                        icon = {
                            Icon(
                                painterResource(R.drawable.rule_settings),
                                contentDescription = null,
                            )
                        },
                        checked = state.dndAsBedtime,
                        onCheckedChange = onDndAsBedtimeChange,
                        enabled = state.dndSync && state.permissionsGranted,
                    )
                }

                // Watch -> Phone
                ConfigurationGroup(R.string.watch_to_phone_header) {
                    item(
                        leadingText = R.string.watch_sync_dnd_title,
                        supportingText = if (state.watchSync) {
                            R.string.watch_sync_dnd_active_desc
                        } else {
                            R.string.watch_sync_dnd_idle_desc
                        },
                        icon = {
                            Icon(
                                painterResource(R.drawable.do_not_disturb_on),
                                contentDescription = null,
                            )
                        },
                        checked = state.watchSync,
                        onCheckedChange = onWatchSyncChange,
                        enabled = state.permissionsGranted,
                    )
                }

                // Feedback
                ConfigurationGroup(R.string.feedback_header) {
                    item(
                        leadingText = R.string.watch_vibrate_title,
                        supportingText = R.string.watch_vibrate_desc,
                        icon = {
                            Icon(
                                painterResource(R.drawable.watch_vibration),
                                contentDescription = null,
                            )
                        },
                        checked = state.watchVibrate,
                        onCheckedChange = onWatchVibrateChange,
                        enabled = true,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Footer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val statusTint = if (state.permissionsGranted) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !state.permissionsGranted, onClick = onOpenPermissionDialog)
                            .padding(vertical = 2.dp),
                    ) {
                        Icon(
                            imageVector = if (state.permissionsGranted) Icons.Rounded.Check else Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = statusTint,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (state.permissionsGranted) {
                                    R.string.footer_permission_active
                                } else {
                                    R.string.footer_permission_needed
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = statusTint,
                        )
                    }

                    Text(
                        text = "v${state.versionName}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
    )
}

@Composable
private fun HeroStatusCard(
    deviceName: String,
    isConnected: Boolean,
    isSyncing: Boolean,
    lastSyncedText: String,
    dndActive: Boolean,
    bedtimeActive: Boolean,
    onSyncClick: () -> Unit,
) {
    val containerColor = if (isConnected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = if (isConnected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(contentColor.copy(alpha = 0.14f)),
                ) {
                    Icon(
                        painter = painterResource(
                            if (isConnected) R.drawable.watch_check else R.drawable.watch,
                        ),
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = deviceName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(),
                    )
                    val subtitle = when {
                        isSyncing -> stringResource(R.string.status_syncing)
                        isConnected -> stringResource(R.string.status_connected_with_time, lastSyncedText)
                        else -> stringResource(R.string.status_offline_queued)
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = onSyncClick,
                    enabled = !isSyncing,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(contentColor.copy(alpha = 0.14f)),
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            color = contentColor,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = stringResource(R.string.action_sync_now),
                            tint = contentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = contentColor.copy(alpha = 0.16f))
            Spacer(modifier = Modifier.height(10.dp))

            // Flat, non-interactive read-only status strip (Arrangement.SpaceEvenly)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ModeReadoutItem(
                    iconRes = R.drawable.do_not_disturb_on,
                    label = stringResource(R.string.mode_dnd_label),
                    active = dndActive,
                    contentColor = contentColor,
                )
                ModeReadoutItem(
                    iconRes = R.drawable.bedtime,
                    label = stringResource(R.string.mode_bedtime_label),
                    active = bedtimeActive,
                    contentColor = contentColor,
                )
            }
        }
    }
}

@Composable
private fun ModeReadoutItem(
    iconRes: Int,
    label: String,
    active: Boolean,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = contentColor.copy(alpha = 0.8f),
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = contentColor.copy(alpha = 0.8f),
        )
        Text(
            text = stringResource(if (active) R.string.state_active else R.string.state_off),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
        )
    }
}

@Composable
private fun PermissionWarningBanner(onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.permission_banner_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.permission_banner_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f),
                )
            }
        }
    }
}

@Composable
fun ConfigurationGroup(
    title: Int,
    content: ConfigurationGroupScopeImpl.() -> Unit,
) {
    val items = mutableListOf<@Composable (Int, Int) -> Unit>()

    CategoryTitle(title)
    ConfigurationGroupScopeImpl(items).content()
    items.forEachIndexed { i, item -> item(i, items.size) }
}

class ConfigurationGroupScopeImpl(
    private val items: MutableList<@Composable (Int, Int) -> Unit>,
) {
    fun item(
        checked: Boolean? = null,
        onCheckedChange: (Boolean) -> Unit,
        leadingText: Int,
        supportingText: Int? = null,
        icon: @Composable (() -> Unit)? = null,
        enabled: Boolean = true,
    ) {
        items.add { index, total ->
            ConfigurationItem(
                checked,
                onCheckedChange,
                leadingText,
                supportingText,
                icon,
                enabled,
                index,
                total,
            )
        }
    }
}

@Composable
fun ConfigurationItem(
    checked: Boolean? = null,
    onCheckedChange: (Boolean) -> Unit,
    leadingText: Int,
    supportingText: Int? = null,
    icon: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    index: Int = 0,
    total: Int = 1,
) {
    val large = MaterialTheme.shapes.large.topStart
    val small = MaterialTheme.shapes.small.topStart
    val clip = if (total <= 1) {
        RoundedCornerShape(large)
    } else {
        RoundedCornerShape(
            topStart = if (index == 0) large else small,
            topEnd = if (index == 0) large else small,
            bottomStart = if (index == total - 1) large else small,
            bottomEnd = if (index == total - 1) large else small,
        )
    }

    val interactionSource = remember { MutableInteractionSource() }
    val modifier = Modifier
        .padding(vertical = 2.dp, horizontal = 12.dp)
        .clip(clip)
        .clickable(
            enabled = enabled,
            onClick = { onCheckedChange(checked != true) },
            interactionSource = interactionSource,
            indication = ripple(),
        )

    ListItem(
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        headlineContent = { Text(stringResource(leadingText)) },
        supportingContent = {
            if (supportingText != null) {
                Text(stringResource(supportingText))
            }
        },
        trailingContent = {
            if (checked != null) {
                Switch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    enabled = enabled,
                    interactionSource = interactionSource,
                )
            }
        },
        leadingContent = {
            if (icon != null) {
                icon()
            }
        },
        modifier = modifier,
    )
}

@Composable
fun CategoryTitle(title: Int) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.labelLarge.copy(
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
        ),
        textAlign = TextAlign.Start,
        modifier = Modifier
            .padding(top = 12.dp, bottom = 6.dp, start = 16.dp, end = 16.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium),
    )
}
