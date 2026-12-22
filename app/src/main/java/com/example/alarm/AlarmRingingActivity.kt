package com.example.alarm

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ThemeMode
import com.example.ui.components.DisguisedAlarmContent
import com.example.ui.theme.SaahTheme
import kotlinx.coroutines.delay
import java.util.Calendar

class AlarmRingingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockscreenDisplay()

        val initialLabel = intent.getStringExtra(AlarmPlaybackService.EXTRA_LABEL)?.ifBlank { "منبّه" } ?: "منبّه"

        setContent {
            SaahTheme(themeMode = ThemeMode.DARK) {
                val activeTrigger by AlarmPlaybackService.activeTrigger.collectAsStateWithLifecycle()
                var clockText by remember { mutableStateOf(formatCurrentClock12()) }

                LaunchedEffect(Unit) {
                    while (true) {
                        clockText = formatCurrentClock12()
                        delay(1000L)
                    }
                }

                // Close automatically if stopped from notification action
                LaunchedEffect(activeTrigger) {
                    if (activeTrigger == null) {
                        delay(250L)
                        if (AlarmPlaybackService.activeTrigger.value == null) {
                            finish()
                        }
                    }
                }

                // Prevent accidental back press dismissal without explicitly stopping/snoozing
                BackHandler(enabled = true) { }

                DisguisedAlarmContent(
                    currentTimeDisplay = clockText,
                    label = activeTrigger?.label ?: initialLabel,
                    onStop = {
                        AlarmPlaybackService.stopAlarm(this@AlarmRingingActivity)
                        finish()
                    },
                    onSnooze = {
                        AlarmPlaybackService.snoozeAlarm(this@AlarmRingingActivity)
                        finish()
                    }
                )
            }
        }
    }

    private fun configureLockscreenDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun formatCurrentClock12(): String {
        val cal = Calendar.getInstance()
        val h = cal.get(Calendar.HOUR_OF_DAY) % 12
        val h12 = if (h == 0) 12 else h
        val m = cal.get(Calendar.MINUTE)
        return "%02d:%02d".format(h12, m)
    }
}
