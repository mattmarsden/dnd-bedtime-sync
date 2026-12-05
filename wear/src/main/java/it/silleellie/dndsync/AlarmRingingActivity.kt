package it.silleellie.dndsync

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme
import it.silleellie.dndsync.shared.sync.AlarmAction

/**
 * Full-screen Wear OS alarm activity displaying the Pixel-style horizontal Snooze/Dismiss swipe UI.
 * Uses Theme.DNDSync.Alarm (windowSwipeToDismiss=false) so horizontal swipes never accidentally
 * trigger Wear OS's system back-swipe gesture.
 */
class AlarmRingingActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            val wearColorPalette = Colors(
                primary = colorResource(R.color.primaryColor),
                primaryVariant = colorResource(R.color.primaryLightColor),
                secondary = colorResource(R.color.secondaryColor),
                secondaryVariant = colorResource(R.color.secondaryLightColor),
                background = Color.Black,
            )

            val alarmState by WatchAlarmService.alarmState.collectAsState()

            LaunchedEffect(alarmState) {
                if (alarmState is WatchAlarmUiState.Idle) {
                    finish()
                }
            }

            MaterialTheme(colors = wearColorPalette) {
                AlarmSwipeScreen(
                    uiState = alarmState,
                    onSnooze = {
                        WatchAlarmService.dispatchUserAction(this@AlarmRingingActivity, AlarmAction.SNOOZE)
                    },
                    onDismiss = {
                        WatchAlarmService.dispatchUserAction(this@AlarmRingingActivity, AlarmAction.DISMISS)
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val current = WatchAlarmService.alarmState.value
        if (current is WatchAlarmUiState.Ringing) {
            when (keyCode) {
                KeyEvent.KEYCODE_STEM_PRIMARY,
                KeyEvent.KEYCODE_STEM_1,
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN,
                -> {
                    if (current.event.canSnooze) {
                        WatchAlarmService.dispatchUserAction(this, AlarmAction.SNOOZE)
                        return true
                    }
                }
                KeyEvent.KEYCODE_BACK -> {
                    // Prevent sleepy back presses from dismissing the alarm screen while still ringing;
                    // snooze if supported, otherwise consume.
                    if (current.event.canSnooze) {
                        WatchAlarmService.dispatchUserAction(this, AlarmAction.SNOOZE)
                    }
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
