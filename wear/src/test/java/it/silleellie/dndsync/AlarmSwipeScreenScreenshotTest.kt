package it.silleellie.dndsync

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import it.silleellie.dndsync.shared.sync.AlarmAction
import it.silleellie.dndsync.shared.sync.AlarmRingEvent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = RobolectricDeviceQualifiers.WearOSLargeRound)
class AlarmSwipeScreenScreenshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleRingEvent = AlarmRingEvent(
        alarmId = "test-alarm-1",
        label = "Wake up",
        triggerTimeMs = 1_765_000_000_000L,
        canSnooze = true,
        canDismiss = true,
        sentAtMs = 1_765_000_000_000L,
    )

    @Test
    fun wear_alarm_ringing_large_round() {
        captureState(
            WatchAlarmUiState.Ringing(
                event = sampleRingEvent,
                phoneName = "Google Pixel 11 Pro XL",
            ),
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = RobolectricDeviceQualifiers.WearOSSmallRound)
    fun wear_alarm_ringing_small_round() {
        captureState(
            WatchAlarmUiState.Ringing(
                event = sampleRingEvent,
                phoneName = "Google Pixel 11 Pro XL",
            ),
        )
    }

    @Test
    fun wear_alarm_confirmed_snoozed() {
        captureState(
            WatchAlarmUiState.Confirmed(
                action = AlarmAction.SNOOZE,
                label = "Wake up",
            ),
        )
    }

    @Test
    fun wear_alarm_confirmed_dismissed() {
        captureState(
            WatchAlarmUiState.Confirmed(
                action = AlarmAction.DISMISS,
                label = "Wake up",
            ),
        )
    }

    private fun captureState(uiState: WatchAlarmUiState) {
        // Pause main clock so infinite pulsing/wobble animations render deterministically
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            val wearColorPalette = Colors(
                primary = colorResource(R.color.primaryColor),
                primaryVariant = colorResource(R.color.primaryLightColor),
                secondary = colorResource(R.color.secondaryColor),
                secondaryVariant = colorResource(R.color.secondaryLightColor),
                background = Color.Black,
            )
            MaterialTheme(colors = wearColorPalette) {
                AlarmSwipeScreen(
                    uiState = uiState,
                    onSnooze = {},
                    onDismiss = {},
                    fixedClockParts = "7:00" to "AM",
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.onRoot().captureRoboImage()
    }
}
