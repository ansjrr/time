package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Light Palette (Matches Liquid Glass Reference)
val LightCanvas = Color(0xFFEFF1F5)
val LightTextPrimary = Color(0xFF14161B)
val LightTextSecondary = Color(0xFF5B616E)
val LightTextMuted = Color(0xFF8C93A2)
val LightAccent = Color(0xFFD45F24)
val LightAccentDeep = Color(0xFFB34B16)

// Dark Palette (Matches Liquid Glass Reference)
val DarkCanvas = Color(0xFF090A0D)
val DarkTextPrimary = Color(0xFFF3F4F6)
val DarkTextSecondary = Color(0xFF9CA3AF)
val DarkTextMuted = Color(0xFF646B78)
val DarkAccent = Color(0xFFE57336)
val DarkAccentDeep = Color(0xFFB94E18)

val SuccessEmerald = Color(0xFF10B981)
val DangerRose = Color(0xFFFB7185)

@Immutable
data class GlassPalette(
    val isDark: Boolean,
    val canvas: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentDeep: Color,
    val accentSoft: Color,
    val accentGlow: Color,
    val glassBg: Color,
    val glassBgStrong: Color,
    val glassBgSubtle: Color,
    val glassBorder: Color,
    val glassSpecular: Color,
    val dockBg: Color,
    val dockPill: Color,
    val orbPrimary: Color,
    val orbSecondary: Color,
    val switchOffTrack: Color
)

val LightGlassPalette = GlassPalette(
    isDark = false,
    canvas = LightCanvas,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textMuted = LightTextMuted,
    accent = LightAccent,
    accentDeep = LightAccentDeep,
    accentSoft = LightAccent.copy(alpha = 0.14f),
    accentGlow = LightAccent.copy(alpha = 0.32f),
    glassBg = Color.White.copy(alpha = 0.72f),
    glassBgStrong = Color.White.copy(alpha = 0.88f),
    glassBgSubtle = Color.White.copy(alpha = 0.46f),
    glassBorder = Color.Black.copy(alpha = 0.07f),
    glassSpecular = Color.White.copy(alpha = 0.92f),
    dockBg = Color.White.copy(alpha = 0.80f),
    dockPill = Color(0xFF14161B).copy(alpha = 0.08f),
    orbPrimary = LightAccent.copy(alpha = 0.13f),
    orbSecondary = Color(0xFF94A3B8).copy(alpha = 0.22f),
    switchOffTrack = Color(0xFF14161B).copy(alpha = 0.14f)
)

val DarkGlassPalette = GlassPalette(
    isDark = true,
    canvas = DarkCanvas,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textMuted = DarkTextMuted,
    accent = DarkAccent,
    accentDeep = DarkAccentDeep,
    accentSoft = DarkAccent.copy(alpha = 0.16f),
    accentGlow = DarkAccent.copy(alpha = 0.36f),
    glassBg = Color(0xFF181A20).copy(alpha = 0.66f),
    glassBgStrong = Color(0xFF1C1F26).copy(alpha = 0.86f),
    glassBgSubtle = Color(0xFF181A20).copy(alpha = 0.40f),
    glassBorder = Color.White.copy(alpha = 0.08f),
    glassSpecular = Color.White.copy(alpha = 0.16f),
    dockBg = Color(0xFF14161C).copy(alpha = 0.80f),
    dockPill = Color.White.copy(alpha = 0.11f),
    orbPrimary = DarkAccent.copy(alpha = 0.13f),
    orbSecondary = Color(0xFFB4A591).copy(alpha = 0.08f),
    switchOffTrack = Color.White.copy(alpha = 0.14f)
)
