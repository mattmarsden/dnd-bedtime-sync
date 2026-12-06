package it.silleellie.dndsync

import AppTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-xxhdpi")
class MainScreenScreenshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun mobile_connected_granted_dark() {
        captureState(
            darkTheme = true,
            state = MobileUiState(
                pairedWatchName = "Galaxy Watch6 Classic (7A4F)",
                connectivityState = true,
                permissionsGranted = true,
                lastSyncedText = "Synced just now",
                liveDndActive = false,
                liveBedtimeActive = false,
                dndSync = true,
                bedtimeSync = true,
                dndAsBedtime = false,
                watchSync = false,
                watchVibrate = true,
                versionName = "4.0.0",
            ),
        )
    }

    @Test
    fun mobile_active_modes_dark() {
        captureState(
            darkTheme = true,
            state = MobileUiState(
                pairedWatchName = "Galaxy Watch6 Classic (7A4F)",
                connectivityState = true,
                permissionsGranted = true,
                lastSyncedText = "Synced 9:56 AM",
                liveDndActive = true,
                liveBedtimeActive = true,
                dndSync = true,
                bedtimeSync = true,
                dndAsBedtime = true,
                watchSync = true,
                watchVibrate = true,
                versionName = "4.0.0",
            ),
        )
    }

    @Test
    fun mobile_offline_permission_denied_light() {
        captureState(
            darkTheme = false,
            state = MobileUiState(
                pairedWatchName = "Galaxy Watch6",
                connectivityState = false,
                permissionsGranted = false,
                lastSyncedText = "Not synced yet",
                liveDndActive = false,
                liveBedtimeActive = false,
                dndSync = true,
                bedtimeSync = true,
                dndAsBedtime = false,
                watchSync = false,
                watchVibrate = false,
                versionName = "4.0.0",
            ),
        )
    }

    @Test
    fun mobile_alarm_sync_enabled_dark() {
        captureState(
            darkTheme = true,
            state = MobileUiState(
                pairedWatchName = "Galaxy Watch6 Classic (7A4F)",
                connectivityState = true,
                permissionsGranted = true,
                lastSyncedText = "Synced just now",
                liveDndActive = false,
                liveBedtimeActive = false,
                dndSync = true,
                bedtimeSync = true,
                dndAsBedtime = false,
                alarmSync = true,
                watchSync = false,
                watchVibrate = true,
                watchAlarmVibrate = true,
                watchAlarmSound = false,
                nextAlarmTimeText = "7:00 AM",
                nextAlarmSubtitle = "Tomorrow · Wake up",
                versionName = "4.0.0",
            ),
        )
    }

    @Test
    fun mobile_alarm_sync_no_alarm_light() {
        captureState(
            darkTheme = false,
            state = MobileUiState(
                pairedWatchName = "Galaxy Watch6 Classic (7A4F)",
                connectivityState = true,
                permissionsGranted = true,
                lastSyncedText = "Synced 9:56 AM",
                liveDndActive = false,
                liveBedtimeActive = false,
                dndSync = true,
                bedtimeSync = true,
                dndAsBedtime = false,
                alarmSync = true,
                watchSync = false,
                watchVibrate = true,
                watchAlarmVibrate = true,
                watchAlarmSound = true,
                nextAlarmTimeText = null,
                nextAlarmSubtitle = "",
                versionName = "4.0.0",
            ),
        )
    }

    private fun captureState(darkTheme: Boolean, state: MobileUiState) {
        // Pause main clock so Modifier.basicMarquee() renders deterministically without hanging idle wait
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            AppTheme(darkTheme = darkTheme, dynamicColor = false) {
                MainScreenContent(state = state)
            }
        }
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.onRoot().captureRoboImage()
    }
}
