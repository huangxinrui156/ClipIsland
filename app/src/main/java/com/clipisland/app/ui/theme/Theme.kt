package com.clipisland.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.clipisland.app.data.model.AppThemeMode

private val DarkPalette = darkColorScheme(
    primary = Color(0xFF4F8CFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1E2D4D),
    onPrimaryContainer = Color(0xFFDCE8FF),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF042218),
    background = Color(0xFF090A0D),
    onBackground = Color(0xFFF3F4F6),
    surface = Color(0xFF13151B),
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = Color(0xFF1B1E26),
    onSurfaceVariant = Color(0xFF9CA3B2),
    outline = Color(0xFF2B303C)
)

private val LightPalette = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF059669),
    onSecondary = Color.White,
    background = Color(0xFFF3F5F9),
    onBackground = Color(0xFF111318),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111318),
    surfaceVariant = Color(0xFFE9EDF4),
    onSurfaceVariant = Color(0xFF5A6272),
    outline = Color(0xFFD6DCE7)
)

@Composable
fun ClipIslandTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }
    MaterialTheme(
        colorScheme = if (isDark) DarkPalette else LightPalette,
        content = content
    )
}
