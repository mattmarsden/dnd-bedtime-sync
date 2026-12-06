package it.silleellie.dndsync

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.CurvedScope
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyListAnchorType
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.TimeSource
import androidx.wear.compose.material.TimeTextDefaults
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.compose.layout.ResponsiveTimeText
import com.google.android.horologist.compose.layout.ScalingLazyColumn
import com.google.android.horologist.compose.layout.ScalingLazyColumnDefaults
import com.google.android.horologist.compose.layout.ScalingLazyColumnState
import com.google.android.horologist.compose.layout.rememberColumnState
import com.google.android.horologist.compose.layout.scrollAway

@OptIn(ExperimentalHorologistApi::class)
@Composable
fun Page(
    initialCenterIndex: Int = 1,
    rotaryMode: ScalingLazyColumnState.RotaryMode = ScalingLazyColumnState.RotaryMode.Scroll,
    startTimeTextLinear: @Composable (() -> Unit)? = null,
    startTimeTextCurved: (CurvedScope.() -> Unit)? = null,
    timeSource: TimeSource = TimeTextDefaults.timeSource(TimeTextDefaults.timeFormat()),
    content: ScalingLazyListScope.() -> Unit,
) {
    val configuration = LocalConfiguration.current
    val horizontalPadding = remember(configuration.screenWidthDp) {
        (configuration.screenWidthDp * 0.052f).dp
    }
    val scalingParams = remember(configuration.screenWidthDp) {
        ScalingLazyColumnDefaults.responsiveScalingParams(configuration.screenWidthDp.toFloat())
    }

    val columnState = rememberColumnState(
        factory = {
            val homePosition = ScalingLazyColumnState.ScrollPosition(
                index = initialCenterIndex,
                offsetPx = 0,
            )
            ScalingLazyColumnState(
                initialScrollPosition = homePosition,
                timeTextHomeOffset = homePosition,
                autoCentering = AutoCenteringParams(itemIndex = initialCenterIndex),
                anchorType = ScalingLazyListAnchorType.ItemCenter,
                contentPadding = PaddingValues(horizontal = horizontalPadding),
                rotaryMode = rotaryMode,
                hapticsEnabled = true,
                verticalArrangement = Arrangement.spacedBy(
                    space = 5.dp,
                    alignment = Alignment.Top,
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                scalingParams = scalingParams,
            )
        },
    )

    Scaffold(
        timeText = {
            ResponsiveTimeText(
                modifier = Modifier.scrollAway(columnState),
                timeSource = timeSource,
                startCurvedContent = startTimeTextCurved,
                startLinearContent = startTimeTextLinear,
            )
        },
        positionIndicator = {
            PositionIndicator(columnState.state)
        },
        vignette = {
            Vignette(vignettePosition = VignettePosition.TopAndBottom)
        },
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colors.background),
    ) {
        ScalingLazyColumn(
            columnState = columnState,
            content = content,
        )
    }
}
