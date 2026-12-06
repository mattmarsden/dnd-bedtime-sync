package it.silleellie.dndsync

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.TimeSource
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = RobolectricDeviceQualifiers.WearOSLargeRound)
class WatchMainScreenScreenshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val fixedTimeSource = object : TimeSource {
        override val currentTime: String
            @Composable get() = "9:56"
    }

    @Test
    fun wear_connected_granted() {
        captureState(
            WatchUiState(
                phoneName = "Google Pixel 11 Pro XL",
                isConnected = true,
                isSyncing = false,
                lastSyncedText = "Synced just now",
                liveDndActive = false,
                liveBedtimeActive = false,
                dndPermissionGranted = true,
                secureSettingsPermissionGranted = true,
                versionName = "4.0.0",
            ),
        )
    }

    @Test
    fun wear_offline_denied() {
        captureState(
            WatchUiState(
                phoneName = "Google Pixel 11 Pro",
                isConnected = false,
                isSyncing = false,
                lastSyncedText = "Not synced yet",
                liveDndActive = true,
                liveBedtimeActive = true,
                dndPermissionGranted = false,
                secureSettingsPermissionGranted = false,
                versionName = "4.0.0",
            ),
        )
    }

    @Test
    fun wear_alarm_sync_enabled() {
        captureState(
            WatchUiState(
                phoneName = "Google Pixel 11 Pro XL",
                isConnected = true,
                isSyncing = false,
                lastSyncedText = "Synced just now",
                liveDndActive = false,
                liveBedtimeActive = false,
                alarmSyncEnabled = true,
                nextAlarmTimeText = "7:00 AM",
                nextAlarmSubtitle = "Tomorrow · Wake up",
                dndPermissionGranted = true,
                secureSettingsPermissionGranted = true,
                showNotificationsPermission = true,
                notificationsPermissionGranted = true,
                showFullScreenIntentPermission = true,
                fullScreenIntentGranted = true,
                versionName = "4.0.0",
            ),
        )
    }

    @Test
    fun wear_alarm_sync_no_alarm() {
        captureState(
            WatchUiState(
                phoneName = "Google Pixel 11 Pro XL",
                isConnected = true,
                isSyncing = false,
                lastSyncedText = "Synced just now",
                liveDndActive = false,
                liveBedtimeActive = false,
                alarmSyncEnabled = true,
                nextAlarmTimeText = null,
                nextAlarmSubtitle = "",
                dndPermissionGranted = true,
                secureSettingsPermissionGranted = true,
                showNotificationsPermission = true,
                notificationsPermissionGranted = false,
                showFullScreenIntentPermission = true,
                fullScreenIntentGranted = false,
                versionName = "4.0.0",
            ),
        )
    }

    private fun captureState(state: WatchUiState) {
        // Pause main clock so Modifier.basicMarquee() renders deterministically without hanging idle wait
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
                WatchMainScreenContent(
                    state = state,
                    timeSource = fixedTimeSource,
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.onRoot().captureRoboImage()
    }
}
