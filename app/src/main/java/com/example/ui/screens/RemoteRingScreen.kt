package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.NotificationsActive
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.ConnectionItem
import com.example.data.RemoteRingItem
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.SuccessEmerald

@Composable
fun RemoteRingScreen(
    currentUserId: String,
    connection: ConnectionItem,
    rings: List<RemoteRingItem>,
    onBack: () -> Unit,
    onSendRing: () -> Unit,
    onPreviewDisguisedAlarm: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val glass = LocalGlassPalette.current
    val targetUsername = connection.otherUsername(currentUserId)
    val targetUid = connection.otherUid(currentUserId)

    val latestRing = remember(rings, currentUserId, targetUid) {
        rings.filter { it.fromUid == currentUserId && it.toUid == targetUid }
            .maxByOrNull { it.createdAtMillis }
    }

    val isRinging = latestRing?.status == "ringing"
    val isDismissed = latestRing?.status == "dismissed"

    val statusText = when {
        isRinging -> "جاري الرنين الآن..."
        isDismissed -> "تم الإيقاف • ${formatArabicShortTime(latestRing.dismissedAtMillis ?: latestRing.createdAtMillis)}"
        else -> "جاهز للتنبيه"
    }
    val statusColor = when {
        isRinging -> glass.accent
        isDismissed -> SuccessEmerald
        else -> glass.textSecondary
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val buttonScale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "ringBtnPress"
    )

    // Motion: 3 concentric shockwaves + animated ringing bell when ringing
    val infiniteTransition = rememberInfiniteTransition(label = "remoteRingMotion")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shockwavePhase"
    )
    val bellAngle by infiniteTransition.animateFloat(
        initialValue = -12f,
        targetValue = 12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 190, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bellShake"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 120.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassCard(
                    cornerRadius = 999.dp,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("remote_ring_back_button")
                        .clickable { onBack() }
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = "رجوع إلى الأشخاص",
                            tint = glass.textSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = "@$targetUsername",
                            style = MaterialTheme.typography.titleMedium,
                            color = glass.textPrimary
                        )
                    }
                    Text(
                        text = "تنبيه مباشر",
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textMuted
                    )
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(glass.glassBgSubtle)
                        .border(1.dp, glass.glassBorder, CircleShape)
                        .testTag("remote_ring_preview_button")
                        .clickable { onPreviewDisguisedAlarm() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "معاينة",
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textMuted
                    )
                }
            }

            // Live Status Pill
            GlassCard(
                cornerRadius = 999.dp,
                subtle = true,
                borderColorOverride = if (isRinging) glass.accent.copy(alpha = 0.55f) else if (isDismissed) SuccessEmerald.copy(alpha = 0.55f) else null
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = statusColor,
                    modifier = Modifier
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                        .testTag("remote_ring_status_pill")
                )
            }

            // HUGE TACTILE CENTER MOTION RING BUTTON
            Box(
                modifier = Modifier.size(320.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isRinging) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val baseRadius = 96.dp.toPx()
                        val maxExtra = 64.dp.toPx()
                        listOf(0f, 0.33f, 0.66f).forEach { offset ->
                            val progress = (wavePhase + offset) % 1f
                            val radius = baseRadius + progress * maxExtra
                            val alpha = (1f - progress) * 0.62f
                            drawCircle(
                                color = glass.accent.copy(alpha = alpha),
                                radius = radius,
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(196.dp)
                        .scale(buttonScale)
                        .shadow(
                            elevation = 28.dp,
                            shape = CircleShape,
                            ambientColor = glass.accentGlow,
                            spotColor = glass.accentGlow
                        )
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(glass.accent, glass.accentDeep)
                            )
                        )
                        .border(
                            width = 1.5.dp,
                            brush = Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)
                            ),
                            shape = CircleShape
                        )
                        .testTag("big_remote_ring_button")
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(bounded = true, color = Color.White)
                        ) { onSendRing() },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = "إرسال تنبيه رنين فوري",
                            tint = Color.White,
                            modifier = Modifier
                                .size(50.dp)
                                .rotate(if (isRinging) bellAngle else 0f)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (isRinging) "جاري الرنين..." else "اضغط للتنبيه",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                }
            }

            Text(
                text = "يرنّ لدى الطرف الثاني كمنبّه طبيعي تماماً بدون أي اسم أو إشعار خارجي.",
                style = MaterialTheme.typography.labelSmall,
                color = glass.textMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 270.dp)
            )
        }
    }
}
