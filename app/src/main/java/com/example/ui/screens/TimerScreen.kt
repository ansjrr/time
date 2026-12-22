package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.OutfitNumeralFamily
import com.example.viewmodel.TimerRunState
import com.example.viewmodel.TimerUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimerScreen(
    timerState: TimerUiState,
    onSelectPreset: (Int) -> Unit,
    onUpdateInputs: (hours: Int, minutes: Int, seconds: Int) -> Unit,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassPalette.current
    val isRunning = timerState.runState == TimerRunState.RUNNING

    val targetRatio = if (timerState.totalSeconds > 0) {
        (timerState.remainingSeconds.toFloat() / timerState.totalSeconds.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = targetRatio,
        animationSpec = tween(240),
        label = "timerArc"
    )

    val displayHours = timerState.remainingSeconds / 3600
    val displayMinutes = (timerState.remainingSeconds % 3600) / 60
    val displaySeconds = timerState.remainingSeconds % 60
    val formattedCountdown = "%02d:%02d:%02d".format(displayHours, displayMinutes, displaySeconds)

    val presets = listOf(
        60 to "1 د",
        300 to "5 د",
        600 to "10 د",
        900 to "15 د",
        1800 to "30 د"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 140.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "المؤقت",
                    style = MaterialTheme.typography.headlineMedium,
                    color = glass.textPrimary
                )
                Text(
                    text = timerState.runState.labelAr,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isRunning) glass.accent else glass.textMuted,
                    modifier = Modifier.testTag("timer_status_badge")
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Circular Liquid Glass Dial
            GlassCard(
                cornerRadius = 999.dp,
                modifier = Modifier.size(258.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.size(234.dp)) {
                        val strokePx = 6.dp.toPx()
                        val pad = strokePx / 2f
                        val arcSize = Size(size.width - strokePx, size.height - strokePx)
                        val topLeft = Offset(pad, pad)

                        drawArc(
                            color = glass.glassBorder,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )

                        drawArc(
                            color = glass.accent,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedProgress,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx + 1.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = formattedCountdown,
                                style = MaterialTheme.typography.displayMedium,
                                color = glass.textPrimary,
                                modifier = Modifier.testTag("timer_display_text")
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isRunning) "المتبقي" else "دقائق",
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.textMuted
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Quick Presets Row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (isRunning) 0.45f else 1f)
            ) {
                presets.forEach { (sec, label) ->
                    val isSelected = !isRunning && timerState.totalSeconds == sec
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(if (isSelected) glass.accentSoft else glass.glassBgSubtle)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) glass.accent else glass.glassBorder,
                                shape = CircleShape
                            )
                            .testTag("timer_preset_$sec")
                            .clickable(enabled = !isRunning) { onSelectPreset(sec) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) glass.accent else glass.textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Custom H / M / S Steppers
            GlassCard(
                cornerRadius = 28.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (isRunning) 0.5f else 1f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TimerUnitColumn(
                        title = "ساعة",
                        value = timerState.hoursInput,
                        enabled = !isRunning,
                        onInc = {
                            onUpdateInputs(
                                (timerState.hoursInput + 1) % 24,
                                timerState.minutesInput,
                                timerState.secondsInput
                            )
                        },
                        onDec = {
                            onUpdateInputs(
                                (timerState.hoursInput + 23) % 24,
                                timerState.minutesInput,
                                timerState.secondsInput
                            )
                        },
                        tagPrefix = "timer_h",
                        modifier = Modifier.weight(1f)
                    )
                    TimerUnitColumn(
                        title = "دقيقة",
                        value = timerState.minutesInput,
                        enabled = !isRunning,
                        onInc = {
                            onUpdateInputs(
                                timerState.hoursInput,
                                (timerState.minutesInput + 1) % 60,
                                timerState.secondsInput
                            )
                        },
                        onDec = {
                            onUpdateInputs(
                                timerState.hoursInput,
                                (timerState.minutesInput + 59) % 60,
                                timerState.secondsInput
                            )
                        },
                        tagPrefix = "timer_m",
                        modifier = Modifier.weight(1f)
                    )
                    TimerUnitColumn(
                        title = "ثانية",
                        value = timerState.secondsInput,
                        enabled = !isRunning,
                        onInc = {
                            onUpdateInputs(
                                timerState.hoursInput,
                                timerState.minutesInput,
                                (timerState.secondsInput + 5) % 60
                            )
                        },
                        onDec = {
                            onUpdateInputs(
                                timerState.hoursInput,
                                timerState.minutesInput,
                                (timerState.secondsInput + 55) % 60
                            )
                        },
                        tagPrefix = "timer_s",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Primary Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassCard(
                    cornerRadius = 999.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("timer_reset_button")
                        .clickable { onResetTimer() }
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "إعادة تعيين",
                            style = MaterialTheme.typography.labelLarge,
                            color = glass.textSecondary
                        )
                    }
                }

                val actionText = when (timerState.runState) {
                    TimerRunState.RUNNING -> "إيقاف مؤقت"
                    TimerRunState.PAUSED -> "استئناف"
                    else -> "بدء"
                }
                Button(
                    onClick = onToggleTimer,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = glass.accent,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.5f)
                        .height(54.dp)
                        .testTag("timer_start_pause_button")
                ) {
                    Text(
                        text = actionText,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}

@Composable
private fun TimerUnitColumn(
    title: String,
    value: Int,
    enabled: Boolean,
    onInc: () -> Unit,
    onDec: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(glass.glassBgSubtle)
            .border(1.dp, glass.glassBorder, RoundedCornerShape(20.dp))
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = glass.textMuted
        )
        IconButton(
            onClick = onInc,
            enabled = enabled,
            modifier = Modifier.testTag("${tagPrefix}_inc")
        ) {
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowUp,
                contentDescription = "زيادة $title",
                tint = glass.accent,
                modifier = Modifier.size(22.dp)
            )
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = "%02d".format(value),
                fontFamily = OutfitNumeralFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 22.sp,
                color = glass.textPrimary
            )
        }
        IconButton(
            onClick = onDec,
            enabled = enabled,
            modifier = Modifier.testTag("${tagPrefix}_dec")
        ) {
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = "تقليل $title",
                tint = glass.accent,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
