package it.silleellie.dndsync

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.Text
import it.silleellie.dndsync.shared.sync.AlarmAction
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val PixelAccentBlue = Color(0xFFA8C7FA)
private val PixelOnBlue = Color(0xFF062E6F)
private val PixelBlueTrackFill = Color(0xFF284777)
private val PixelBlueLabel = Color(0xFFD3E3FD)
private val PixelDismissCoral = Color(0xFFFFB4AB)
private val PixelOnCoral = Color(0xFF690005)
private val PixelDismissTrackFill = Color(0xFF93000A)
private val PixelTrackSurface = Color(0xFF1C1F26)
private val PixelMutedText = Color(0xFF9AA0A6)

private const val COMMIT_THRESHOLD = 0.72f

@Composable
fun AlarmSwipeScreen(
    uiState: WatchAlarmUiState,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    var dragRatio by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when (uiState) {
            is WatchAlarmUiState.Ringing -> {
                RingingContent(
                    state = uiState,
                    dragRatio = dragRatio,
                    onDragRatioChanged = { dragRatio = it },
                    onSnooze = onSnooze,
                    onDismiss = onDismiss,
                )
            }
            is WatchAlarmUiState.Confirmed -> {
                ConfirmationOverlay(state = uiState)
            }
            WatchAlarmUiState.Idle -> Unit
        }
    }
}

@Composable
private fun RingingContent(
    state: WatchAlarmUiState.Ringing,
    dragRatio: Float,
    onDragRatioChanged: (Float) -> Unit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    val timeParts = remember(nowMs, is24Hour) { formatClockParts(nowMs, is24Hour) }

    val infiniteTransition = rememberInfiniteTransition(label = "alarm_ring_anim")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glow_alpha",
    )
    val bellRotation by infiniteTransition.animateFloat(
        initialValue = -14f,
        targetValue = 14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 280, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bell_wobble",
    )

    val ambientColor = when {
        dragRatio < -0.1f -> PixelAccentBlue
        dragRatio > 0.1f -> PixelDismissCoral
        else -> PixelAccentBlue
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Subtle AMOLED-friendly pulsing radial ambient glow behind the clock
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ambientColor.copy(alpha = glowAlpha),
                        ambientColor.copy(alpha = glowAlpha * 0.35f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width / 2f, size.height * 0.36f),
                    radius = size.minDimension * 0.56f,
                ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top: Animated ringing bell chip + alarm label
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(PixelAccentBlue.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.notifications_active),
                    contentDescription = null,
                    tint = PixelAccentBlue,
                    modifier = Modifier
                        .size(13.dp)
                        .rotate(bellRotation),
                )
                Text(
                    text = state.event.label.ifBlank { stringResource(R.string.alarm_default_label) },
                    color = PixelBlueLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Middle: Large Pixel-style tabular time + dynamic drag feedback prompt
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = timeParts.first,
                        color = Color.White,
                        style = TextStyle(
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                            letterSpacing = (-1).sp,
                        ),
                        maxLines = 1,
                    )
                    if (timeParts.second.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = timeParts.second,
                            color = PixelAccentBlue,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                }

                val statusText = when {
                    dragRatio <= -COMMIT_THRESHOLD -> stringResource(R.string.alarm_release_snooze)
                    dragRatio < -0.1f -> stringResource(R.string.alarm_slide_snooze)
                    dragRatio >= COMMIT_THRESHOLD -> stringResource(R.string.alarm_release_dismiss)
                    dragRatio > 0.1f -> stringResource(R.string.alarm_slide_dismiss)
                    else -> "${state.phoneName} · ${stringResource(R.string.alarm_swipe_hint)}"
                }
                val statusColor = when {
                    dragRatio < -0.1f -> PixelAccentBlue
                    dragRatio > 0.1f -> PixelDismissCoral
                    else -> PixelMutedText
                }
                Text(
                    text = statusText,
                    color = statusColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }

            // Bottom: Pixel Alarm Horizontal Swipe Pill
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
            ) {
                PixelAlarmSwipePill(
                    canSnooze = state.event.canSnooze,
                    canDismiss = state.event.canDismiss,
                    onDragRatioChanged = onDragRatioChanged,
                    onSnooze = onSnooze,
                    onDismiss = onDismiss,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (state.event.canSnooze) stringResource(R.string.alarm_action_snooze) else "",
                        color = if (dragRatio < -0.1f) PixelAccentBlue else Color(0xFF8E9199),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = if (state.event.canDismiss) stringResource(R.string.alarm_action_dismiss) else "",
                        color = if (dragRatio > 0.1f) PixelDismissCoral else Color(0xFF8E9199),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun PixelAlarmSwipePill(
    canSnooze: Boolean,
    canDismiss: Boolean,
    onDragRatioChanged: (Float) -> Unit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val offsetPx = remember { Animatable(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var crossedThreshold by remember { mutableStateOf(false) }

    val infiniteTransition = rememberInfiniteTransition(label = "pill_anim")
    val thumbPulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "thumb_pulse",
    )
    val chevronAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "chevron_alpha",
    )

    val trackHeight = 52.dp
    val thumbSize = 44.dp
    val edgeInset = 4.dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(trackHeight)
            .clip(RoundedCornerShape(50))
            .background(PixelTrackSurface)
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(50)),
        contentAlignment = Alignment.Center,
    ) {
        val maxOffsetPx = remember(maxWidth, density) {
            with(density) {
                ((maxWidth - thumbSize) / 2f - edgeInset).toPx().coerceAtLeast(1f)
            }
        }
        val minOffsetPx = if (canSnooze) -maxOffsetPx else 0f
        val maxRightPx = if (canDismiss) maxOffsetPx else 0f

        val ratio = (offsetPx.value / maxOffsetPx).coerceIn(-1f, 1f)
        val absRatio = abs(ratio)

        // Progressive directional track fill
        if (absRatio > 0.04f) {
            val fillBrush = if (ratio < 0f) {
                Brush.horizontalGradient(
                    colors = listOf(
                        PixelBlueTrackFill.copy(alpha = (absRatio * 0.95f).coerceIn(0f, 0.95f)),
                        PixelBlueTrackFill.copy(alpha = (absRatio * 0.2f).coerceIn(0f, 0.25f)),
                    ),
                )
            } else {
                Brush.horizontalGradient(
                    colors = listOf(
                        PixelDismissTrackFill.copy(alpha = (absRatio * 0.2f).coerceIn(0f, 0.25f)),
                        PixelDismissTrackFill.copy(alpha = (absRatio * 0.92f).coerceIn(0f, 0.92f)),
                    ),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(fillBrush),
            )
        }

        // Left & right targets inside pill
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Left: Snooze target
            if (canSnooze) {
                val leftScale = if (ratio < 0f) 1f + absRatio * 0.16f else 1f - absRatio * 0.12f
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.scale(leftScale),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(PixelAccentBlue.copy(alpha = 0.16f)),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.snooze),
                            contentDescription = stringResource(R.string.alarm_action_snooze),
                            tint = PixelAccentBlue,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = "‹",
                        color = PixelMutedText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .alpha(if (isDragging) 0.15f else chevronAlpha),
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(30.dp))
            }

            // Right: Dismiss target
            if (canDismiss) {
                val rightScale = if (ratio > 0f) 1f + absRatio * 0.16f else 1f - absRatio * 0.12f
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.scale(rightScale),
                ) {
                    Text(
                        text = "›",
                        color = PixelMutedText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .alpha(if (isDragging) 0.15f else chevronAlpha),
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(PixelDismissCoral.copy(alpha = 0.16f)),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = stringResource(R.string.alarm_action_dismiss),
                            tint = PixelDismissCoral,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.size(30.dp))
            }
        }

        // Center draggable Pixel alarm thumb
        val thumbBg = if (ratio > 0.05f) {
            lerp(PixelAccentBlue, PixelDismissCoral, absRatio)
        } else {
            PixelAccentBlue
        }
        val thumbIconTint = if (ratio > 0.4f) PixelOnCoral else PixelOnBlue

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset { IntOffset(offsetPx.value.roundToInt(), 0) }
                .size(thumbSize)
                .scale(if (isDragging) 1f + absRatio * 0.06f else thumbPulseScale)
                .clip(CircleShape)
                .background(thumbBg)
                .pointerInput(canSnooze, canDismiss, maxOffsetPx) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isDragging = true
                            crossedThreshold = false
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = (offsetPx.value + dragAmount).coerceIn(minOffsetPx, maxRightPx)
                            val nextRatio = (next / maxOffsetPx).coerceIn(-1f, 1f)
                            val nowOver = abs(nextRatio) >= COMMIT_THRESHOLD
                            if (nowOver && !crossedThreshold) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            crossedThreshold = nowOver
                            onDragRatioChanged(nextRatio)
                            coroutineScope.launch {
                                offsetPx.snapTo(next)
                            }
                        },
                        onDragEnd = {
                            isDragging = false
                            val finalRatio = (offsetPx.value / maxOffsetPx).coerceIn(-1f, 1f)
                            when {
                                canSnooze && finalRatio <= -COMMIT_THRESHOLD -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDragRatioChanged(0f)
                                    onSnooze()
                                }
                                canDismiss && finalRatio >= COMMIT_THRESHOLD -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDragRatioChanged(0f)
                                    onDismiss()
                                }
                                else -> {
                                    onDragRatioChanged(0f)
                                    coroutineScope.launch {
                                        offsetPx.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                        )
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                            onDragRatioChanged(0f)
                            coroutineScope.launch {
                                offsetPx.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        },
                    )
                },
        ) {
            Icon(
                painter = painterResource(R.drawable.alarm),
                contentDescription = null,
                tint = thumbIconTint,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun ConfirmationOverlay(state: WatchAlarmUiState.Confirmed) {
    val isSnooze = state.action == AlarmAction.SNOOZE
    val badgeBg = if (isSnooze) PixelBlueTrackFill else Color(0xFF4C1D24)
    val badgeTint = if (isSnooze) PixelAccentBlue else PixelDismissCoral
    val iconRes = if (isSnooze) R.drawable.snooze else R.drawable.check
    val title = stringResource(
        if (isSnooze) R.string.alarm_confirmed_snoozed else R.string.alarm_confirmed_dismissed,
    )
    val subtitle = stringResource(
        if (isSnooze) R.string.alarm_confirmed_snoozed_sub else R.string.alarm_confirmed_dismissed_sub,
    )

    AnimatedVisibility(
        visible = true,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(180)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = title,
                    tint = badgeTint,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = PixelMutedText,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatClockParts(nowMs: Long, is24Hour: Boolean): Pair<String, String> {
    val date = Date(nowMs)
    return if (is24Hour) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(date) to ""
    } else {
        val time = SimpleDateFormat("h:mm", Locale.getDefault()).format(date)
        val amPm = SimpleDateFormat("a", Locale.getDefault()).format(date).uppercase(Locale.getDefault())
        time to amPm
    }
}
