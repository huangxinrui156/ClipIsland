package com.clipisland.app.overlay.ui

import android.app.WallpaperManager
import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.clipisland.app.data.model.IslandCapsuleStyle
import com.clipisland.app.data.model.IslandCapsuleTone
import com.clipisland.app.data.model.IslandSettings

data class WallpaperTintColors(
    val surfaceTint: Color,
    val accent: Color
)

data class CapsuleVisualPalette(
    val backgroundBrush: Brush,
    val borderBrush: Brush,
    val contentColor: Color,
    val secondaryContentColor: Color,
    val accentColor: Color,
    val successTint: Color,
    val warningTint: Color,
    val shadowColor: Color,
    val shadowElevationDp: Float,
    val isDarkSurface: Boolean
)

data class ExpandedPanelVisualPalette(
    val surfaceColor: Color,
    val borderBrush: Brush,
    val textPrimary: Color,
    val textSecondary: Color,
    val chipContainer: Color,
    val actionBarBg: Color,
    val accentColor: Color,
    val isDark: Boolean
)

fun resolveCapsuleIsDark(
    style: IslandCapsuleStyle,
    tone: IslandCapsuleTone,
    themeIsDark: Boolean
): Boolean = when {
    style == IslandCapsuleStyle.CLASSIC_DARK -> true
    tone == IslandCapsuleTone.LIGHT -> false
    tone == IslandCapsuleTone.DARK -> true
    else -> themeIsDark
}

private fun piecewiseLinear(
    x: Float,
    x0: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float
): Float = if (x <= x1) {
    y0 + (y1 - y0) * ((x - x0) / (x1 - x0))
} else {
    y1 + (y2 - y1) * ((x - x1) / (x2 - x1))
}

private fun piecewiseLinear(
    x: Float,
    x0: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    x3: Float,
    y3: Float
): Float = when {
    x <= x1 -> y0 + (y1 - y0) * ((x - x0) / (x1 - x0))
    x <= x2 -> y1 + (y2 - y1) * ((x - x1) / (x2 - x1))
    else -> y2 + (y3 - y2) * ((x - x2) / (x3 - x2))
}

fun computeCapsuleAlpha(
    style: IslandCapsuleStyle,
    isDarkSurface: Boolean,
    rawAlpha: Float,
    isEmphasized: Boolean
): Float {
    val raw = rawAlpha.coerceIn(0.35f, 1.0f)
    val base = when (style) {
        IslandCapsuleStyle.FROSTED_GLASS -> {
            if (isDarkSurface) {
                piecewiseLinear(
                    raw,
                    0.35f, 0.28f,
                    0.82f, 0.56f,
                    0.92f, 0.70f,
                    1.00f, 1.00f
                )
            } else {
                piecewiseLinear(
                    raw,
                    0.35f, 0.30f,
                    0.82f, 0.61f,
                    0.92f, 0.75f,
                    1.00f, 1.00f
                )
            }
        }
        IslandCapsuleStyle.WALLPAPER_DYNAMIC -> {
            piecewiseLinear(
                raw,
                0.35f, 0.35f,
                0.82f, 0.71f,
                1.00f, 1.00f
            )
        }
        IslandCapsuleStyle.CLASSIC_DARK -> raw
    }
    if (!isEmphasized) return base.coerceIn(0.28f, 1.0f)
    val boostFactor = when (style) {
        IslandCapsuleStyle.FROSTED_GLASS -> 0.35f
        IslandCapsuleStyle.WALLPAPER_DYNAMIC -> 0.28f
        IslandCapsuleStyle.CLASSIC_DARK -> 0.40f
    }
    return (base + (1.0f - base) * boostFactor).coerceIn(0.28f, 1.0f)
}

private fun readWallpaperTintColors(context: Context, isDark: Boolean): WallpaperTintColors? =
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val scheme = if (isDark) {
                dynamicDarkColorScheme(context)
            } else {
                dynamicLightColorScheme(context)
            }
            WallpaperTintColors(
                surfaceTint = scheme.surfaceContainerHigh,
                accent = scheme.primary
            )
        } else {
            val primary = WallpaperManager.getInstance(context)
                .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                ?.primaryColor
                ?.toArgb()
                ?: return@runCatching null
            val baseColor = Color(primary)
            val surface = if (isDark) {
                lerp(Color(0xFF1E222B), baseColor, 0.28f)
            } else {
                lerp(Color(0xFFF3F6FB), baseColor, 0.22f)
            }
            WallpaperTintColors(
                surfaceTint = surface,
                accent = baseColor
            )
        }
    }.getOrNull()

@Composable
fun rememberWallpaperTintColors(isDark: Boolean): WallpaperTintColors? {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    var cacheVersion by remember(context) { mutableIntStateOf(0) }

    DisposableEffect(context) {
        val appContext = context.applicationContext ?: context
        val mainHandler = Handler(Looper.getMainLooper())
        val wallpaperManager = runCatching { WallpaperManager.getInstance(appContext) }.getOrNull()
        val colorsListener = WallpaperManager.OnColorsChangedListener { _, which ->
            if ((which and WallpaperManager.FLAG_SYSTEM) != 0) {
                cacheVersion += 1
            }
        }
        val componentCallbacks = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            object : ComponentCallbacks {
                override fun onConfigurationChanged(newConfig: Configuration) {
                    cacheVersion += 1
                }

                override fun onLowMemory() = Unit
            }
        } else {
            null
        }

        if (wallpaperManager != null) {
            runCatching { wallpaperManager.addOnColorsChangedListener(colorsListener, mainHandler) }
        }
        if (componentCallbacks != null) {
            runCatching { appContext.registerComponentCallbacks(componentCallbacks) }
        }

        onDispose {
            if (wallpaperManager != null) {
                runCatching { wallpaperManager.removeOnColorsChangedListener(colorsListener) }
            }
            if (componentCallbacks != null) {
                runCatching { appContext.unregisterComponentCallbacks(componentCallbacks) }
            }
        }
    }

    val dynamicConfigKey = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) configuration else Unit
    return remember(context, isDark, cacheVersion, dynamicConfigKey) {
        readWallpaperTintColors(context, isDark)
    }
}

fun buildCapsuleVisualPalette(
    settings: IslandSettings,
    themeIsDark: Boolean,
    isEmphasized: Boolean,
    wallpaperTint: WallpaperTintColors?
): CapsuleVisualPalette {
    val isDarkSurface = resolveCapsuleIsDark(settings.capsuleStyle, settings.capsuleTone, themeIsDark)
    val fillAlpha = computeCapsuleAlpha(settings.capsuleStyle, isDarkSurface, settings.islandAlpha, isEmphasized)

    return when (settings.capsuleStyle) {
        IslandCapsuleStyle.FROSTED_GLASS -> {
            val solidBlend = ((fillAlpha - 0.88f) / 0.12f).coerceIn(0f, 1f)
            if (isDarkSurface) {
                val topBase = wallpaperTint?.let { lerp(Color(0xFF2C313D), it.surfaceTint, 0.12f) }
                    ?: Color(0xFF2C313D)
                val bottomBase = wallpaperTint?.let { lerp(Color(0xFF1B1F29), it.surfaceTint, 0.12f) }
                    ?: Color(0xFF1B1F29)
                val bottomBaseAlpha = (fillAlpha * 0.94f).coerceAtLeast(0.24f)
                val bottomAlpha = bottomBaseAlpha + (1f - bottomBaseAlpha) * solidBlend
                CapsuleVisualPalette(
                    backgroundBrush = Brush.verticalGradient(
                        listOf(
                            topBase.copy(alpha = fillAlpha),
                            bottomBase.copy(alpha = bottomAlpha)
                        )
                    ),
                    borderBrush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.36f),
                            Color.White.copy(alpha = 0.10f)
                        )
                    ),
                    contentColor = Color(0xFFF4F6FA),
                    secondaryContentColor = Color(0xFFB5BDCC),
                    accentColor = wallpaperTint?.accent ?: Color(0xFF60A5FA),
                    successTint = Color(0xFF34D399),
                    warningTint = Color(0xFFFBBF24),
                    shadowColor = Color.Black.copy(alpha = 0.30f),
                    shadowElevationDp = if (isEmphasized) 10f else 4f,
                    isDarkSurface = true
                )
            } else {
                val topBase = wallpaperTint?.let { lerp(Color(0xFFFFFFFF), it.surfaceTint, 0.10f) }
                    ?: Color(0xFFFFFFFF)
                val bottomBase = wallpaperTint?.let { lerp(Color(0xFFEEF2F8), it.surfaceTint, 0.16f) }
                    ?: Color(0xFFEEF2F8)
                val bottomBaseAlpha = (fillAlpha * 0.92f).coerceAtLeast(0.24f)
                val bottomAlpha = bottomBaseAlpha + (1f - bottomBaseAlpha) * solidBlend
                CapsuleVisualPalette(
                    backgroundBrush = Brush.verticalGradient(
                        listOf(
                            topBase.copy(alpha = fillAlpha),
                            bottomBase.copy(alpha = bottomAlpha)
                        )
                    ),
                    borderBrush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.88f),
                            Color.White.copy(alpha = 0.32f)
                        )
                    ),
                    contentColor = Color(0xFF151922),
                    secondaryContentColor = Color(0xFF475063),
                    accentColor = wallpaperTint?.accent ?: Color(0xFF2563EB),
                    successTint = Color(0xFF059669),
                    warningTint = Color(0xFFD97706),
                    shadowColor = Color.Black.copy(alpha = 0.16f),
                    shadowElevationDp = if (isEmphasized) 10f else 4f,
                    isDarkSurface = false
                )
            }
        }
        IslandCapsuleStyle.WALLPAPER_DYNAMIC -> {
            if (isDarkSurface) {
                val tintBase = wallpaperTint?.surfaceTint ?: Color(0xFF1E2636)
                val topBase = lerp(tintBase, Color.White, 0.06f)
                val bottomBase = lerp(tintBase, Color(0xFF0E121A), 0.18f)
                CapsuleVisualPalette(
                    backgroundBrush = Brush.verticalGradient(
                        listOf(
                            topBase.copy(alpha = fillAlpha),
                            bottomBase.copy(alpha = fillAlpha)
                        )
                    ),
                    borderBrush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.08f)
                        )
                    ),
                    contentColor = Color(0xFFF3F6FC),
                    secondaryContentColor = Color(0xFFB8C2D4),
                    accentColor = wallpaperTint?.accent ?: Color(0xFF60A5FA),
                    successTint = Color(0xFF34D399),
                    warningTint = Color(0xFFFBBF24),
                    shadowColor = Color.Black.copy(alpha = 0.28f),
                    shadowElevationDp = if (isEmphasized) 10f else 4f,
                    isDarkSurface = true
                )
            } else {
                val tintBase = wallpaperTint?.surfaceTint ?: Color(0xFFE7EEF9)
                val topBase = lerp(tintBase, Color.White, 0.28f)
                val bottomBase = lerp(tintBase, Color(0xFFD8E1F0), 0.12f)
                CapsuleVisualPalette(
                    backgroundBrush = Brush.verticalGradient(
                        listOf(
                            topBase.copy(alpha = fillAlpha),
                            bottomBase.copy(alpha = fillAlpha)
                        )
                    ),
                    borderBrush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.85f),
                            Color.Black.copy(alpha = 0.08f)
                        )
                    ),
                    contentColor = Color(0xFF141822),
                    secondaryContentColor = Color(0xFF4B5568),
                    accentColor = wallpaperTint?.accent ?: Color(0xFF2563EB),
                    successTint = Color(0xFF059669),
                    warningTint = Color(0xFFD97706),
                    shadowColor = Color.Black.copy(alpha = 0.16f),
                    shadowElevationDp = if (isEmphasized) 10f else 4f,
                    isDarkSurface = false
                )
            }
        }
        IslandCapsuleStyle.CLASSIC_DARK -> {
            CapsuleVisualPalette(
                backgroundBrush = Brush.verticalGradient(
                    listOf(
                        Color(0xFF181A20).copy(alpha = fillAlpha),
                        Color(0xFF14161B).copy(alpha = fillAlpha)
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.08f)
                    )
                ),
                contentColor = Color.White.copy(alpha = 0.94f),
                secondaryContentColor = Color.White.copy(alpha = 0.72f),
                accentColor = Color(0xFF4F8CFF),
                successTint = Color(0xFF34D399),
                warningTint = Color(0xFFFBBF24),
                shadowColor = Color.Black.copy(alpha = 0.35f),
                shadowElevationDp = if (isEmphasized) 10f else 3f,
                isDarkSurface = true
            )
        }
    }
}

fun buildExpandedPanelPalette(
    settings: IslandSettings,
    isDark: Boolean,
    wallpaperTint: WallpaperTintColors?
): ExpandedPanelVisualPalette {
    val harmonizeWithWallpaper = settings.capsuleStyle != IslandCapsuleStyle.CLASSIC_DARK && wallpaperTint != null
    val panelAlpha = if (isDark) {
        settings.islandAlpha.coerceIn(0.94f, 0.99f)
    } else {
        settings.islandAlpha.coerceIn(0.96f, 0.99f)
    }
    val baseSurface = if (isDark) Color(0xFF111216) else Color(0xFFF6F7FB)
    val tintedSurface = if (harmonizeWithWallpaper) {
        val factor = if (settings.capsuleStyle == IslandCapsuleStyle.WALLPAPER_DYNAMIC) 0.14f else 0.09f
        lerp(baseSurface, wallpaperTint.surfaceTint, factor)
    } else {
        baseSurface
    }
    val baseActionBar = if (isDark) Color(0xFF1D2230) else Color(0xFFE9EFFA)
    val tintedActionBar = if (harmonizeWithWallpaper) {
        lerp(baseActionBar, wallpaperTint.surfaceTint, 0.18f)
    } else {
        baseActionBar
    }
    val accent = if (harmonizeWithWallpaper) {
        wallpaperTint.accent
    } else {
        Color(0xFF4F8CFF)
    }
    val borderBrush = Brush.verticalGradient(
        if (isDark) {
            listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.07f))
        } else {
            listOf(Color.White.copy(alpha = 0.92f), Color.Black.copy(alpha = 0.09f))
        }
    )

    return ExpandedPanelVisualPalette(
        surfaceColor = tintedSurface.copy(alpha = panelAlpha),
        borderBrush = borderBrush,
        textPrimary = if (isDark) Color(0xFFF5F6F8) else Color(0xFF12141A),
        textSecondary = if (isDark) Color(0xFF9EA4B0) else Color(0xFF636B7A),
        chipContainer = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f),
        actionBarBg = tintedActionBar,
        accentColor = accent,
        isDark = isDark
    )
}
