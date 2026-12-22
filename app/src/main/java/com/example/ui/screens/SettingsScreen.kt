package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AlarmTone
import com.example.data.ThemeMode
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSwitch
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.OutfitNumeralFamily
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    defaultToneId: String,
    volumePercent: Int,
    vibrationEnabled: Boolean,
    previewingToneId: String?,
    isAccountSignedIn: Boolean,
    myUsername: String?,
    hasPeopleBadge: Boolean,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectDefaultTone: (String) -> Unit,
    onVolumeChange: (Int) -> Unit,
    onToggleVibration: (Boolean) -> Unit,
    onToggleTonePreview: (String) -> Unit,
    onStopTonePreview: () -> Unit,
    onPreviewDisguisedAlarm: () -> Unit,
    onOpenPeople: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassPalette.current
    var showToneDialog by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = "الإعدادات",
                style = MaterialTheme.typography.headlineMedium,
                color = glass.textPrimary
            )

            // Group 1: المظهر
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "المظهر",
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.textMuted,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                GlassCard(cornerRadius = 28.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(glass.glassBgSubtle)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val selected = mode == themeMode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (selected) glass.glassBgStrong else Color.Transparent)
                                    .then(
                                        if (selected) {
                                            Modifier.border(
                                                1.dp,
                                                glass.glassSpecular,
                                                RoundedCornerShape(16.dp)
                                            )
                                        } else Modifier
                                    )
                                    .testTag("theme_mode_${mode.key}")
                                    .clickable { onSelectTheme(mode) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.labelAr,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (selected) glass.textPrimary else glass.textMuted
                                )
                            }
                        }
                    }
                }
            }

            // Group 2: الصوت والاهتزاز
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "الصوت والاهتزاز",
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.textMuted,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                GlassCard(cornerRadius = 28.dp) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Tone Picker Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_tone_picker_row")
                                .clickable { showToneDialog = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(glass.glassBgSubtle)
                                        .border(1.dp, glass.glassBorder, RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MusicNote,
                                        contentDescription = null,
                                        tint = glass.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "نغمة المنبّه",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = glass.textPrimary
                                    )
                                    Text(
                                        text = AlarmTone.fromId(defaultToneId).titleAr,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = glass.textMuted
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                contentDescription = "اختيار النغمة",
                                tint = glass.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        HorizontalDivider(color = glass.glassBorder)

                        // Volume Slider
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "مستوى الصوت",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = glass.textPrimary
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = "$volumePercent%",
                                        fontFamily = OutfitNumeralFamily,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = glass.textMuted
                                    )
                                }
                            }
                            Slider(
                                value = volumePercent.toFloat(),
                                onValueChange = { onVolumeChange(it.roundToInt()) },
                                valueRange = 20f..100f,
                                colors = SliderDefaults.colors(
                                    thumbColor = glass.accent,
                                    activeTrackColor = glass.accent,
                                    inactiveTrackColor = glass.glassBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_volume_slider")
                            )
                        }

                        HorizontalDivider(color = glass.glassBorder)

                        // Vibration Toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "الاهتزاز مع الرنين",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = glass.textPrimary
                            )
                            GlassSwitch(
                                checked = vibrationEnabled,
                                onCheckedChange = onToggleVibration,
                                contentDescriptionText = "الاهتزاز مع الرنين",
                                testTagName = "settings_vibration_switch"
                            )
                        }

                        HorizontalDivider(color = glass.glassBorder)

                        // Test Sound Row
                        val isPreviewingDefault = previewingToneId == defaultToneId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_test_sound_button")
                                .clickable { onToggleTonePreview(defaultToneId) }
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isPreviewingDefault) "إيقاف اختبار الصوت" else "اختبار الصوت",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = glass.accent
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                                contentDescription = "اختبار الصوت",
                                tint = glass.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        HorizontalDivider(color = glass.glassBorder)

                        // Preview Disguised Alarm Screen
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_preview_ring_screen_button")
                                .clickable { onPreviewDisguisedAlarm() }
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "معاينة شاشة الرنين",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = glass.textPrimary
                            )
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = "معاينة شاشة الرنين",
                                tint = glass.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Group 3: الأشخاص (Naturally integrated inside Settings, ZERO locks)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "التواصل والمزامنة",
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.textMuted,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                GlassCard(cornerRadius = 28.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_people_row")
                            .clickable { onOpenPeople() }
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(glass.glassBgSubtle)
                                    .border(1.dp, glass.glassBorder, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Group,
                                    contentDescription = null,
                                    tint = glass.textSecondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "الأشخاص",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = glass.textPrimary
                                )
                                Text(
                                    text = if (!myUsername.isNullOrBlank()) "@$myUsername" else "إنشاء حساب أو تسجيل الدخول",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.textMuted
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (hasPeopleBadge) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(glass.accent)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                contentDescription = "فتح قسم الأشخاص",
                                tint = glass.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Group 4: حول التطبيق & Account Sign-Out
            GlassCard(cornerRadius = 28.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 15.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ساعة — الإصدار 2.0",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textMuted
                        )
                        Text(
                            text = if (isAccountSignedIn) "حساب نشط" else "جاهز",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isAccountSignedIn) glass.accent else glass.textMuted
                        )
                    }

                    if (isAccountSignedIn) {
                        HorizontalDivider(color = glass.glassBorder)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_sign_out_button")
                                .clickable { onSignOut() }
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "تسجيل الخروج من الحساب",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = glass.textSecondary
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Logout,
                                contentDescription = "تسجيل الخروج من الحساب",
                                tint = glass.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showToneDialog) {
        TonePickerDialog(
            selectedToneId = defaultToneId,
            previewingToneId = previewingToneId,
            onSelectTone = { id ->
                onSelectDefaultTone(id)
                onToggleTonePreview(id)
            },
            onTogglePreview = onToggleTonePreview,
            onDismiss = {
                onStopTonePreview()
                showToneDialog = false
            }
        )
    }
}

@Composable
private fun TonePickerDialog(
    selectedToneId: String,
    previewingToneId: String?,
    onSelectTone: (String) -> Unit,
    onTogglePreview: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalGlassPalette.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassCard(
            cornerRadius = 32.dp,
            strong = true,
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "اختر نغمة المنبّه",
                        style = MaterialTheme.typography.titleMedium,
                        color = glass.textPrimary
                    )
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("tone_modal_done_button")
                    ) {
                        Text("تم", color = glass.accent, fontWeight = FontWeight.SemiBold)
                    }
                }

                AlarmTone.entries.forEach { tone ->
                    val isSelected = tone.id == selectedToneId
                    val isPlaying = previewingToneId == tone.id

                    GlassCard(
                        cornerRadius = 20.dp,
                        subtle = !isSelected,
                        borderColorOverride = if (isSelected) glass.accent else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tone_option_${tone.id}")
                            .clickable { onSelectTone(tone.id) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tone.titleAr,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = glass.textPrimary
                                )
                                Text(
                                    text = tone.descriptionAr,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.textMuted
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Independent Preview / Stop Pill Button (>= 48dp touch target)
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .background(if (isPlaying) glass.accentSoft else glass.glassBgSubtle)
                                        .border(
                                            1.dp,
                                            if (isPlaying) glass.accent else glass.glassBorder,
                                            CircleShape
                                        )
                                        .testTag("tone_preview_btn_${tone.id}")
                                        .clickable { onTogglePreview(tone.id) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isPlaying) "إيقاف" else "معاينة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isPlaying) glass.accent else glass.textSecondary
                                    )
                                }

                                // Radio selection dot
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = 2.dp,
                                            color = if (isSelected) glass.accent else glass.textMuted,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(glass.accent)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
