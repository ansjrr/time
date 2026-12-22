package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.OutfitNumeralFamily

enum class MainTab(val index: Int, val labelAr: String, val tag: String) {
    ALARM(0, "المنبّه", "dock_tab_alarm"),
    TIMER(1, "المؤقت", "dock_tab_timer"),
    SETTINGS(2, "الإعدادات", "dock_tab_settings")
}

@Composable
fun LiquidGlassBackdrop(modifier: Modifier = Modifier) {
    val glass = LocalGlassPalette.current
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(glass.canvas)
    ) {
        // Warm burnt-amber orb (top-right in visual space)
        val orb1Radius = size.width * 0.72f
        val orb1Center = Offset(x = size.width * 0.88f, y = size.height * 0.06f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glass.orbPrimary, Color.Transparent),
                center = orb1Center,
                radius = orb1Radius
            ),
            radius = orb1Radius,
            center = orb1Center
        )

        // Warm stone / slate ambient orb (bottom-left)
        val orb2Radius = size.width * 0.68f
        val orb2Center = Offset(x = size.width * 0.12f, y = size.height * 0.84f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glass.orbSecondary, Color.Transparent),
                center = orb2Center,
                radius = orb2Radius
            ),
            radius = orb2Radius,
            center = orb2Center
        )
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    strong: Boolean = false,
    subtle: Boolean = false,
    borderColorOverride: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalGlassPalette.current
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val bgColor = when {
        strong -> glass.glassBgStrong
        subtle -> glass.glassBgSubtle
        else -> glass.glassBg
    }
    val borderBrush = if (borderColorOverride != null) {
        Brush.verticalGradient(listOf(borderColorOverride, borderColorOverride.copy(alpha = 0.45f)))
    } else {
        Brush.verticalGradient(
            colors = listOf(glass.glassSpecular, glass.glassBorder, glass.glassBorder)
        )
    }

    val shadowElevation = when {
        subtle -> 0.dp
        strong -> if (glass.isDark) 18.dp else 12.dp
        else -> if (glass.isDark) 10.dp else 6.dp
    }

    Box(
        modifier = modifier
            .then(
                if (shadowElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = shadowElevation,
                        shape = shape,
                        ambientColor = Color.Black.copy(alpha = if (glass.isDark) 0.45f else 0.10f),
                        spotColor = Color.Black.copy(alpha = if (glass.isDark) 0.55f else 0.12f)
                    )
                } else Modifier
            )
            .clip(shape)
            .background(bgColor)
            .border(width = 1.dp, brush = borderBrush, shape = shape),
        content = content
    )
}

@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescriptionText: String,
    modifier: Modifier = Modifier,
    testTagName: String = "glass_switch"
) {
    val glass = LocalGlassPalette.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) glass.accent else glass.switchOffTrack,
        animationSpec = tween(220),
        label = "switchTrack"
    )
    // In LTR inside the switch track, thumb moves smoothly between 3.dp and 23.dp
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 23.dp else 3.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "switchThumb"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
            .semantics { contentDescription = contentDescriptionText }
            .clickable(
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, radius = 28.dp)
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .width(48.dp)
                    .height(28.dp)
                    .clip(CircleShape)
                    .background(trackColor),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .offset(x = thumbOffset)
                        .size(22.dp)
                        .shadow(3.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
        }
    }
}

@Composable
fun FloatingGlassDock(
    selectedTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassPalette.current
    val tabs = remember {
        listOf(
            Triple(MainTab.ALARM, Icons.Rounded.Alarm, Icons.Outlined.Alarm),
            Triple(MainTab.TIMER, Icons.Rounded.Timer, Icons.Outlined.Timer),
            Triple(MainTab.SETTINGS, Icons.Rounded.Settings, Icons.Outlined.Settings)
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = if (glass.isDark) 24.dp else 16.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = if (glass.isDark) 0.55f else 0.14f),
                    spotColor = Color.Black.copy(alpha = if (glass.isDark) 0.65f else 0.16f)
                )
                .clip(CircleShape)
                .background(glass.dockBg)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(glass.glassSpecular, glass.glassBorder, glass.glassBorder)
                    ),
                    shape = CircleShape
                )
                .padding(6.dp)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                val segmentWidth = maxWidth / 3f
                val pillOffset by animateDpAsState(
                    targetValue = segmentWidth * selectedTab.index,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "dockIndicator"
                )

                // Sliding Liquid Glass indicator pill (naturally follows RTL start->end)
                Box(
                    modifier = Modifier
                        .offset(x = pillOffset)
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(glass.dockPill)
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                listOf(glass.glassSpecular.copy(alpha = 0.7f), glass.glassBorder)
                            ),
                            shape = CircleShape
                        )
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEach { (tab, filledIcon, outlinedIcon) ->
                        val isSelected = tab == selectedTab
                        val contentColor by animateColorAsState(
                            targetValue = if (isSelected) glass.accent else glass.textMuted,
                            animationSpec = tween(200),
                            label = "dockColor_${tab.name}"
                        )
                        DockTabButton(
                            label = tab.labelAr,
                            icon = if (isSelected) filledIcon else outlinedIcon,
                            selected = isSelected,
                            color = contentColor,
                            tag = tab.tag,
                            onClick = { onTabSelected(tab) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DockTabButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    color: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .testTag(tag)
            .clip(CircleShape)
            .clickable(
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true)
            ) { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = color,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = color,
            maxLines = 1
        )
    }
}

@Composable
fun FloatingGlassToast(
    message: String?,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassPalette.current
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = fadeIn(tween(180)) + slideInVertically { -it / 2 },
        exit = fadeOut(tween(180)) + slideOutVertically { -it / 2 },
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 12.dp, start = 20.dp, end = 20.dp)
    ) {
        GlassCard(
            cornerRadius = 999.dp,
            strong = true
        ) {
            Text(
                text = message.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = glass.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            )
        }
    }
}

/**
 * 100% Disguised Full-Screen Native Phone Alarm UI.
 * Displays ZERO sender info, ZERO messaging hints — looks strictly like a standard clock alarm.
 */
@Composable
fun DisguisedAlarmContent(
    currentTimeDisplay: String,
    label: String,
    onStop: () -> Unit,
    onSnooze: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "alarmBell")
    val bellRotation by infiniteTransition.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(220, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bellSwing"
    )
    val bellScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bellPulse"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF08090C))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 48.dp)
    ) {
        // Subtle warm ambient glow behind clock
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height * 0.42f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFE57336).copy(alpha = 0.14f), Color.Transparent),
                    center = c,
                    radius = size.width * 0.65f
                ),
                radius = size.width * 0.65f,
                center = c
            )
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "منبّه",
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 2.sp),
                color = Color.White.copy(alpha = 0.45f)
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .scale(bellScale)
                        .rotate(bellRotation)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = "منبّه يعمل",
                        tint = Color(0xFFE57336),
                        modifier = Modifier.size(34.dp)
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = currentTimeDisplay,
                        fontFamily = OutfitNumeralFamily,
                        fontWeight = FontWeight.ExtraLight,
                        fontSize = 84.sp,
                        lineHeight = 88.sp,
                        letterSpacing = (-2).sp,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = label.ifBlank { "منبّه" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.58f)
                )
            }

            Column(
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onStop,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFE57336),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("alarm_overlay_stop_button")
                ) {
                    Text(
                        text = "إيقاف",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }

                Button(
                    onClick = onSnooze,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White.copy(alpha = 0.10f),
                        contentColor = Color.White.copy(alpha = 0.85f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                        .testTag("alarm_overlay_snooze_button")
                ) {
                    Text(
                        text = "غفوة 5 دقائق",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
