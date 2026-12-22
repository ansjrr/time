package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.alarm.AlarmScheduler
import com.example.data.ARABIC_DAY_LETTERS
import com.example.data.ARABIC_DAY_NAMES
import com.example.data.ARABIC_MONTH_NAMES
import com.example.data.AlarmItem
import com.example.data.AlarmTone
import com.example.data.UiState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSwitch
import com.example.ui.theme.DangerRose
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.OutfitNumeralFamily
import kotlinx.coroutines.delay
import java.util.Calendar

@Composable
fun AlarmScreen(
    alarmsState: UiState<List<AlarmItem>>,
    previewingToneId: String?,
    onSaveAlarm: (editingId: String?, time: String, label: String, days: List<Int>, tone: String) -> Unit,
    onToggleAlarm: (AlarmItem) -> Unit,
    onDeleteAlarm: (String) -> Unit,
    onToggleTonePreview: (String) -> Unit,
    onStopTonePreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassPalette.current
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var showEditor by remember { mutableStateOf(false) }
    var editingAlarm by remember { mutableStateOf<AlarmItem?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val cal = remember(nowMillis) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
    val clock12 = remember(cal) {
        val h = cal.get(Calendar.HOUR_OF_DAY) % 12
        val h12 = if (h == 0) 12 else h
        "%02d:%02d".format(h12, cal.get(Calendar.MINUTE))
    }
    val dateArabic = remember(cal) {
        val dayName = ARABIC_DAY_NAMES[(cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
        val dayNum = cal.get(Calendar.DAY_OF_MONTH)
        val monthName = ARABIC_MONTH_NAMES[cal.get(Calendar.MONTH).coerceIn(0, 11)]
        "$dayName، $dayNum $monthName"
    }

    val alarms = (alarmsState as? UiState.Success)?.data ?: emptyList()
    val countdownText = remember(alarms, nowMillis) {
        AlarmScheduler.formatNextAlarmCountdownAr(alarms, nowMillis)
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .align(Alignment.TopCenter)
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 156.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "المنبّه",
                        style = MaterialTheme.typography.titleLarge,
                        color = glass.textPrimary
                    )
                    GlassCard(
                        cornerRadius = 999.dp,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("top_add_alarm_button")
                            .clickable {
                                editingAlarm = null
                                showEditor = true
                            }
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "إضافة منبّه جديد",
                                tint = glass.accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Horological Clock Header
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    GlassCard(cornerRadius = 999.dp, subtle = true) {
                        Text(
                            text = countdownText,
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.textSecondary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = clock12,
                            style = MaterialTheme.typography.displayLarge,
                            color = glass.textPrimary,
                            modifier = Modifier.testTag("live_clock_text")
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = dateArabic,
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textMuted
                    )
                }
            }

            // Alarm List / States
            when (alarmsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = glass.accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                is UiState.Error -> {
                    item {
                        GlassCard(cornerRadius = 28.dp) {
                            Text(
                                text = alarmsState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = DangerRose,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp)
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    if (alarms.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 42.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                GlassCard(
                                    cornerRadius = 20.dp,
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Schedule,
                                            contentDescription = "لا توجد منبّهات",
                                            tint = glass.textMuted,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "لا توجد منبّهات مضافة",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "اضغط على (+) لإضافة أول منبّه لك",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.textMuted
                                )
                            }
                        }
                    } else {
                        items(alarms, key = { it.id }) { alarm ->
                            AlarmCardRow(
                                alarm = alarm,
                                onEdit = {
                                    editingAlarm = alarm
                                    showEditor = true
                                },
                                onToggle = { onToggleAlarm(alarm) },
                                onDelete = { onDeleteAlarm(alarm.id) }
                            )
                        }
                    }
                }
            }
        }

        // Floating Liquid Glass Add Alarm (+) Button above the Floating Dock
        GlassCard(
            cornerRadius = 999.dp,
            strong = true,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 24.dp, bottom = 92.dp)
                .size(58.dp)
                .testTag("fab_add_alarm_button")
                .clickable {
                    editingAlarm = null
                    showEditor = true
                }
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "إضافة منبّه",
                    tint = glass.accent,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }

    if (showEditor) {
        AlarmEditorDialog(
            initialAlarm = editingAlarm,
            previewingToneId = previewingToneId,
            onToggleTonePreview = onToggleTonePreview,
            onDismiss = {
                onStopTonePreview()
                showEditor = false
                editingAlarm = null
            },
            onSave = { time, label, days, tone ->
                onStopTonePreview()
                onSaveAlarm(editingAlarm?.id, time, label, days, tone)
                showEditor = false
                editingAlarm = null
            },
            onDelete = editingAlarm?.let { existing ->
                {
                    onStopTonePreview()
                    onDeleteAlarm(existing.id)
                    showEditor = false
                    editingAlarm = null
                }
            }
        )
    }
}

@Composable
private fun AlarmCardRow(
    alarm: AlarmItem,
    onEdit: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    val glass = LocalGlassPalette.current
    val hour24 = alarm.hour()
    val minute = alarm.minute()
    val period = if (hour24 >= 12) "م" else "ص"
    val h12 = if (hour24 % 12 == 0) 12 else hour24 % 12
    val formatted12 = "%02d:%02d".format(h12, minute)

    val dayList = alarm.dayIndices()
    val daysSummary = if (dayList.size == 7 || dayList.isEmpty()) {
        "يومياً"
    } else {
        dayList.joinToString(" · ") { ARABIC_DAY_LETTERS[it] }
    }
    val toneSuffix = if (alarm.tone != "default") {
        " · ${AlarmTone.fromId(alarm.tone).titleAr}"
    } else ""
    val subtitle = buildString {
        if (alarm.label.isNotBlank()) {
            append(alarm.label)
            append(" · ")
        }
        append(daysSummary)
        append(toneSuffix)
    }

    GlassCard(
        cornerRadius = 28.dp,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (alarm.enabled) 1f else 0.56f)
            .testTag("alarm_card_${alarm.id}")
            .clickable { onEdit() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = formatted12,
                            fontFamily = OutfitNumeralFamily,
                            fontWeight = FontWeight.Light,
                            fontSize = 34.sp,
                            lineHeight = 36.sp,
                            color = glass.textPrimary
                        )
                    }
                    Text(
                        text = period,
                        style = MaterialTheme.typography.labelMedium,
                        color = glass.textMuted,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textMuted,
                    maxLines = 1
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_alarm_${alarm.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "حذف المنبّه",
                        tint = glass.textMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
                GlassSwitch(
                    checked = alarm.enabled,
                    onCheckedChange = { onToggle() },
                    contentDescriptionText = if (alarm.enabled) "إيقاف المنبّه" else "تفعيل المنبّه",
                    testTagName = "toggle_alarm_${alarm.id}"
                )
            }
        }
    }
}

@Composable
private fun AlarmEditorDialog(
    initialAlarm: AlarmItem?,
    previewingToneId: String?,
    onToggleTonePreview: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (time: String, label: String, days: List<Int>, tone: String) -> Unit,
    onDelete: (() -> Unit)?
) {
    val glass = LocalGlassPalette.current
    var hour by remember(initialAlarm) { mutableIntStateOf(initialAlarm?.hour() ?: 7) }
    var minute by remember(initialAlarm) { mutableIntStateOf(initialAlarm?.minute() ?: 30) }
    var label by remember(initialAlarm) { mutableStateOf(initialAlarm?.label ?: "") }
    var selectedDays by remember(initialAlarm) {
        mutableStateOf(
            initialAlarm?.dayIndices()?.toSet() ?: setOf(0, 1, 2, 3, 4, 5, 6)
        )
    }
    var selectedTone by remember(initialAlarm) { mutableStateOf(initialAlarm?.tone ?: "default") }

    val toneChoices = remember {
        listOf("default" to "النغمة الافتراضية") + AlarmTone.entries.map { it.id to it.titleAr }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassCard(
            cornerRadius = 32.dp,
            strong = true,
            modifier = Modifier
                .padding(horizontal = 18.dp, vertical = 24.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (initialAlarm == null) "إضافة منبّه جديد" else "تعديل المنبّه",
                        style = MaterialTheme.typography.titleMedium,
                        color = glass.textPrimary
                    )
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("alarm_modal_cancel_button")
                    ) {
                        Text("إلغاء", color = glass.textMuted)
                    }
                }

                // Precision Horological Time Stepper
                GlassCard(cornerRadius = 24.dp, subtle = true) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp, horizontal = 16.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TimeUnitSpinner(
                                value = hour,
                                label = "ساعة",
                                onIncrement = { hour = (hour + 1) % 24 },
                                onDecrement = { hour = (hour + 23) % 24 },
                                tagPrefix = "alarm_hour"
                            )
                            Text(
                                text = ":",
                                fontFamily = OutfitNumeralFamily,
                                fontSize = 40.sp,
                                fontWeight = FontWeight.Light,
                                color = glass.textMuted,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            )
                            TimeUnitSpinner(
                                value = minute,
                                label = "دقيقة",
                                onIncrement = { minute = (minute + 1) % 60 },
                                onDecrement = { minute = (minute + 59) % 60 },
                                tagPrefix = "alarm_minute"
                            )
                        }
                    }
                }

                // Label Input
                OutlinedTextField(
                    value = label,
                    onValueChange = { if (it.length <= 80) label = it },
                    placeholder = {
                        Text(
                            "التسمية (اختياري، الافتراضي: منبّه)",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textMuted
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = glass.accent,
                        unfocusedBorderColor = glass.glassBorder,
                        focusedContainerColor = glass.glassBgSubtle,
                        unfocusedContainerColor = glass.glassBgSubtle,
                        focusedTextColor = glass.textPrimary,
                        unfocusedTextColor = glass.textPrimary,
                        cursorColor = glass.accent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("alarm_label_input")
                )

                // Days Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "التكرار",
                        style = MaterialTheme.typography.labelMedium,
                        color = glass.textMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ARABIC_DAY_LETTERS.forEachIndexed { idx, letter ->
                            val active = idx in selectedDays
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (active) glass.accent else glass.glassBgSubtle)
                                    .border(
                                        width = 1.dp,
                                        color = if (active) glass.accent else glass.glassBorder,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .testTag("alarm_day_$idx")
                                    .clickable {
                                        selectedDays = if (active) {
                                            selectedDays - idx
                                        } else {
                                            selectedDays + idx
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = letter,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) Color.White else glass.textMuted
                                )
                            }
                        }
                    }
                }

                // Per-Alarm Tone Picker
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "نغمة المنبّه",
                        style = MaterialTheme.typography.labelMedium,
                        color = glass.textMuted
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        toneChoices.forEach { (id, titleAr) ->
                            val isSelected = selectedTone == id
                            val previewId = if (id == "default") AlarmTone.RADAR.id else id
                            val isPlaying = previewingToneId == previewId && id != "default"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isSelected) glass.accentSoft else glass.glassBgSubtle)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) glass.accent else glass.glassBorder,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable { selectedTone = id }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = titleAr,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (isSelected) glass.accent else glass.textPrimary
                                )
                                if (id != "default") {
                                    IconButton(
                                        onClick = { onToggleTonePreview(id) },
                                        modifier = Modifier.testTag("alarm_modal_preview_$id")
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPlaying) "إيقاف المعاينة" else "معاينة النغمة",
                                            tint = if (isPlaying) glass.accent else glass.textSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.height(36.dp))
                                }
                            }
                        }
                    }
                }

                // Save / Delete Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (onDelete != null) {
                        Button(
                            onClick = onDelete,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DangerRose.copy(alpha = 0.14f),
                                contentColor = DangerRose
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("alarm_modal_delete_button")
                        ) {
                            Text("حذف", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Button(
                        onClick = {
                            val formattedTime = "%02d:%02d".format(hour, minute)
                            val finalDays = selectedDays.ifEmpty { setOf(0, 1, 2, 3, 4, 5, 6) }.sorted()
                            onSave(formattedTime, label, finalDays, selectedTone)
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = glass.accent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1.6f)
                            .height(50.dp)
                            .testTag("alarm_modal_save_button")
                    ) {
                        Text("حفظ المنبّه", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeUnitSpinner(
    value: Int,
    label: String,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    tagPrefix: String
) {
    val glass = LocalGlassPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onIncrement,
            modifier = Modifier.testTag("${tagPrefix}_inc")
        ) {
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowUp,
                contentDescription = "زيادة $label",
                tint = glass.accent,
                modifier = Modifier.size(28.dp)
            )
        }
        Text(
            text = "%02d".format(value),
            fontFamily = OutfitNumeralFamily,
            fontWeight = FontWeight.Light,
            fontSize = 44.sp,
            lineHeight = 46.sp,
            color = glass.textPrimary
        )
        IconButton(
            onClick = onDecrement,
            modifier = Modifier.testTag("${tagPrefix}_dec")
        ) {
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = "تقليل $label",
                tint = glass.accent,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
