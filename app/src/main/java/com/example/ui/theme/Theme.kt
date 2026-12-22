package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.ThemeMode

val LocalGlassPalette = staticCompositionLocalOf { DarkGlassPalette }

private val SaahDarkColorScheme = darkColorScheme(
    primary = DarkAccent,
    onPrimary = Color.White,
    secondary = DarkTextSecondary,
    onSecondary = DarkCanvas,
    background = DarkCanvas,
    onBackground = DarkTextPrimary,
    surface = Color(0xFF181A20),
    onSurface = DarkTextPrimary,
    surfaceVariant = Color(0xFF1F222B),
    onSurfaceVariant = DarkTextSecondary,
    outline = Color.White.copy(alpha = 0.10f),
    error = DangerRose
)

private val SaahLightColorScheme = lightColorScheme(
    primary = LightAccent,
    onPrimary = Color.White,
    secondary = LightTextSecondary,
    onSecondary = Color.White,
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = Color.White,
    onSurface = LightTextPrimary,
    surfaceVariant = Color(0xFFE5E8EF),
    onSurfaceVariant = LightTextSecondary,
    outline = Color.Black.copy(alpha = 0.08f),
    error = DangerRose
)

@Composable
fun SaahTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val glassPalette = if (useDark) DarkGlassPalette else LightGlassPalette
    val colorScheme = if (useDark) SaahDarkColorScheme else SaahLightColorScheme

    CompositionLocalProvider(
        LocalGlassPalette provides glassPalette,
        LocalLayoutDirection provides LayoutDirection.Rtl
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SaahTypography,
            content = content
        )
    }
}
