package com.clipisland.app

import com.clipisland.app.data.media.ScreenshotGate
import com.clipisland.app.data.model.IslandCapsuleStyle
import com.clipisland.app.data.model.IslandCapsuleTone
import com.clipisland.app.data.model.IslandSettings
import com.clipisland.app.data.model.PanelMode
import com.clipisland.app.overlay.nextPanelMode
import com.clipisland.app.overlay.placeExpandedPanelForScreen
import com.clipisland.app.overlay.placePanel
import com.clipisland.app.overlay.preferredPanelHeightDp
import com.clipisland.app.overlay.shouldAutoCopyScreenshot
import com.clipisland.app.overlay.shouldMonitorExcludedApps
import com.clipisland.app.overlay.shouldObserveScreenshots
import com.clipisland.app.overlay.shouldRunService
import com.clipisland.app.overlay.shouldShowOverlay
import com.clipisland.app.overlay.ui.computeCapsuleAlpha
import com.clipisland.app.overlay.ui.resolveCapsuleIsDark
import org.junit.Assert.*
import org.junit.Test

class ExperienceTest {
    @Test fun gateBlocksOldDuplicateAndStaleImages() {
        val g = ScreenshotGate()
        assertFalse(g.accept(1, 100, 100000))
        g.seed(listOf(8, 7))
        assertFalse(g.accept(8, 100, 100000))
        assertTrue(g.accept(9, 100, 100000))
        assertFalse(g.accept(9, 100, 100000))
        assertFalse(g.accept(10, 20, 100000))
        assertTrue(g.accept(11, 100, 100000))
    }
    @Test fun noGalleryOnStart() {
        val g = ScreenshotGate()
        g.seed(emptyList())
        assertTrue(g.accept(1, 10, 10000))
    }
    @Test fun foldersAreRestricted() {
        assertTrue(ScreenshotGate.isScreenshotFolder("DCIM/Screenshots/"))
        assertTrue(ScreenshotGate.isScreenshotFolder("Pictures/长截屏"))
        assertFalse(ScreenshotGate.isScreenshotFolder("Download/Screenshots/"))
        assertFalse(ScreenshotGate.isScreenshotFolder("Pictures/screenshotsBackup"))
    }
    @Test fun nearAndReach() {
        assertEquals(102, placePanel(20, 800, 50, 48, 300, 4, PanelMode.FOLLOW).y)
        assertEquals(396, placePanel(20, 800, 700, 48, 300, 4, PanelMode.FOLLOW).y)
        assertEquals(500, placePanel(20, 800, 50, 48, 300, 4, PanelMode.BOTTOM).y)
        assertEquals(20, placePanel(20, 800, 700, 48, 300, 4, PanelMode.TOP).y)
    }
    @Test fun keyboardAndRotation() {
        val modes = listOf(PanelMode.BOTTOM, PanelMode.FOLLOW, PanelMode.TOP)
        for (bottom in listOf(300, 620, 890)) for (mode in modes) {
            for (anchor in 0..900) {
                val panel = placePanel(40, bottom, anchor, 48, 470, 4, mode)
                assertTrue(panel.y >= 40 && panel.y + panel.height <= bottom)
                if (mode == PanelMode.TOP) assertEquals(40, panel.y)
                if (mode == PanelMode.BOTTOM) assertEquals(bottom - panel.height, panel.y)
            }
        }
    }
    @Test fun threeModesCycleAndHeightRules() {
        assertEquals(PanelMode.FOLLOW, nextPanelMode(PanelMode.BOTTOM))
        assertEquals(PanelMode.TOP, nextPanelMode(PanelMode.FOLLOW))
        assertEquals(PanelMode.BOTTOM, nextPanelMode(PanelMode.TOP))

        assertEquals(456, preferredPanelHeightDp(PanelMode.BOTTOM, 40, keyboardVisible = false))
        assertEquals(510, preferredPanelHeightDp(PanelMode.FOLLOW, 40, keyboardVisible = false))
        assertEquals(510, preferredPanelHeightDp(PanelMode.TOP, 40, keyboardVisible = false))
        assertEquals(386, preferredPanelHeightDp(PanelMode.BOTTOM, -30, keyboardVisible = false))

        for (mode in listOf(PanelMode.BOTTOM, PanelMode.FOLLOW, PanelMode.TOP)) {
            for (adj in listOf(-60, 0, 120)) {
                assertEquals(308, preferredPanelHeightDp(mode, adj, keyboardVisible = true))
            }
        }
    }
    @Test fun keyboardInputBarClearanceBoundary() {
        val screenHeight = 2354
        val density = 3f
        val keyboardTop = 1434
        val statusBar = 120
        val bottomInset = screenHeight - keyboardTop
        val minTop = statusBar + 6 * 3
        val minClearancePx = 116 * 3

        for (mode in listOf(PanelMode.BOTTOM, PanelMode.FOLLOW, PanelMode.TOP)) {
            for (anchor in listOf(120, 400, 900, 1300)) {
                for (adj in listOf(-60, 0, 100)) {
                    val panel = placeExpandedPanelForScreen(
                        screenHeight = screenHeight,
                        statusBarHeight = statusBar,
                        bottomInset = bottomInset,
                        anchorY = anchor,
                        density = density,
                        mode = mode,
                        heightAdjustment = adj,
                        keyboardVisible = true
                    )
                    assertEquals(308 * 3, panel.height)
                    assertTrue(panel.y >= minTop)
                    assertTrue(panel.y + panel.height <= 1090)
                    assertTrue(keyboardTop - (panel.y + panel.height) >= minClearancePx)
                    if (mode == PanelMode.TOP) assertEquals(minTop, panel.y)
                    if (mode == PanelMode.BOTTOM) assertEquals(keyboardTop - minClearancePx, panel.y + panel.height)
                }
            }
        }

        // Tight vertical space: panel height must clamp to remaining space without encroaching input bar.
        val highKeyboardTop = 1000
        val tightPanel = placeExpandedPanelForScreen(
            screenHeight = screenHeight,
            statusBarHeight = statusBar,
            bottomInset = screenHeight - highKeyboardTop,
            anchorY = 300,
            density = density,
            mode = PanelMode.BOTTOM,
            heightAdjustment = 80,
            keyboardVisible = true
        )
        val expectedRemaining = (highKeyboardTop - minClearancePx) - minTop
        assertEquals(minTop, tightPanel.y)
        assertEquals(expectedRemaining, tightPanel.height)
        assertEquals(highKeyboardTop - minClearancePx, tightPanel.y + tightPanel.height)
    }
    @Test fun servicePolicyDecouplesOverlayAndAutoCopy() {
        val hiddenWithAutoCopy = IslandSettings(
            islandEnabled = true,
            temporarilyHidden = true,
            autoCopyScreenshot = true,
            excludedPackages = setOf("com.example.bank")
        )
        assertTrue(shouldRunService(hiddenWithAutoCopy))
        assertTrue(shouldShowOverlay(hiddenWithAutoCopy))
        assertTrue(shouldObserveScreenshots(hiddenWithAutoCopy, hiddenByApp = false))
        assertTrue(shouldAutoCopyScreenshot(hiddenWithAutoCopy, hiddenByApp = false))
        assertTrue(shouldMonitorExcludedApps(hiddenWithAutoCopy))
        assertFalse(shouldObserveScreenshots(hiddenWithAutoCopy, hiddenByApp = true))
        assertFalse(shouldAutoCopyScreenshot(hiddenWithAutoCopy, hiddenByApp = true))

        val closedWithAutoCopy = IslandSettings(
            islandEnabled = false,
            temporarilyHidden = false,
            autoCopyScreenshot = true
        )
        assertTrue(shouldRunService(closedWithAutoCopy))
        assertFalse(shouldShowOverlay(closedWithAutoCopy))
        assertTrue(shouldObserveScreenshots(closedWithAutoCopy, hiddenByApp = false))
        assertTrue(shouldAutoCopyScreenshot(closedWithAutoCopy, hiddenByApp = false))

        val allOff = IslandSettings(
            islandEnabled = false,
            autoCopyScreenshot = false
        )
        assertFalse(shouldRunService(allOff))
        assertFalse(shouldShowOverlay(allOff))
        assertFalse(shouldObserveScreenshots(allOff, hiddenByApp = false))
        assertFalse(shouldAutoCopyScreenshot(allOff, hiddenByApp = false))

        val islandOnly = IslandSettings(
            islandEnabled = true,
            temporarilyHidden = false,
            autoCopyScreenshot = false
        )
        assertTrue(shouldRunService(islandOnly))
        assertTrue(shouldObserveScreenshots(islandOnly, hiddenByApp = false))
        assertFalse(shouldAutoCopyScreenshot(islandOnly, hiddenByApp = false))
    }

    @Test fun capsuleToneAndStyleResolution() {
        assertFalse(resolveCapsuleIsDark(IslandCapsuleStyle.FROSTED_GLASS, IslandCapsuleTone.FOLLOW_THEME, themeIsDark = false))
        assertTrue(resolveCapsuleIsDark(IslandCapsuleStyle.FROSTED_GLASS, IslandCapsuleTone.FOLLOW_THEME, themeIsDark = true))
        assertFalse(resolveCapsuleIsDark(IslandCapsuleStyle.FROSTED_GLASS, IslandCapsuleTone.LIGHT, themeIsDark = true))
        assertTrue(resolveCapsuleIsDark(IslandCapsuleStyle.FROSTED_GLASS, IslandCapsuleTone.DARK, themeIsDark = false))

        assertFalse(resolveCapsuleIsDark(IslandCapsuleStyle.WALLPAPER_DYNAMIC, IslandCapsuleTone.LIGHT, themeIsDark = true))
        assertTrue(resolveCapsuleIsDark(IslandCapsuleStyle.WALLPAPER_DYNAMIC, IslandCapsuleTone.DARK, themeIsDark = false))
        assertTrue(resolveCapsuleIsDark(IslandCapsuleStyle.WALLPAPER_DYNAMIC, IslandCapsuleTone.FOLLOW_THEME, themeIsDark = true))

        assertTrue(resolveCapsuleIsDark(IslandCapsuleStyle.CLASSIC_DARK, IslandCapsuleTone.LIGHT, themeIsDark = false))
        assertTrue(resolveCapsuleIsDark(IslandCapsuleStyle.CLASSIC_DARK, IslandCapsuleTone.FOLLOW_THEME, themeIsDark = false))
    }

    @Test fun capsuleAlphaSupportsLowOpacityAndFrostedTranslucency() {
        val frostedLight92 = computeCapsuleAlpha(
            style = IslandCapsuleStyle.FROSTED_GLASS,
            isDarkSurface = false,
            rawAlpha = 0.92f,
            isEmphasized = false
        )
        assertTrue(frostedLight92 <= 0.78f)

        val frostedDark92 = computeCapsuleAlpha(
            style = IslandCapsuleStyle.FROSTED_GLASS,
            isDarkSurface = true,
            rawAlpha = 0.92f,
            isEmphasized = false
        )
        assertTrue(frostedDark92 <= 0.72f)

        val frostedBoosted = computeCapsuleAlpha(
            style = IslandCapsuleStyle.FROSTED_GLASS,
            isDarkSurface = true,
            rawAlpha = 0.92f,
            isEmphasized = true
        )
        assertTrue(frostedBoosted > frostedDark92)

        val classicLow = computeCapsuleAlpha(
            style = IslandCapsuleStyle.CLASSIC_DARK,
            isDarkSurface = true,
            rawAlpha = 0.35f,
            isEmphasized = false
        )
        assertEquals(0.35f, classicLow, 0.001f)

        val classicClamped = computeCapsuleAlpha(
            style = IslandCapsuleStyle.CLASSIC_DARK,
            isDarkSurface = true,
            rawAlpha = 0.10f,
            isEmphasized = false
        )
        assertEquals(0.35f, classicClamped, 0.001f)
    }

    @Test fun capsuleAlphaStrictlyIncreasesFrom35ToSolid100() {
        val samples = listOf(0.35f, 0.40f, 0.48f, 0.60f, 0.72f, 0.82f, 0.88f, 0.92f, 0.96f, 1.00f)
        for (style in IslandCapsuleStyle.entries) {
            for (isDark in listOf(false, true)) {
                for (emphasized in listOf(false, true)) {
                    var prev = -1f
                    for (raw in samples) {
                        val alpha = computeCapsuleAlpha(style, isDark, raw, emphasized)
                        assertTrue("Expected alpha in [0, 1] for $style/$isDark/$emphasized/$raw, got $alpha", alpha in 0.28f..1.0f)
                        if (prev >= 0f) {
                            assertTrue(
                                "Expected strict increase for $style/$isDark/$emphasized at $raw ($alpha > $prev)",
                                alpha > prev
                            )
                        }
                        prev = alpha
                    }
                    assertEquals(1.0f, computeCapsuleAlpha(style, isDark, 1.00f, emphasized), 0.001f)
                    assertEquals(1.0f, computeCapsuleAlpha(style, isDark, 1.25f, emphasized), 0.001f)
                    assertEquals(
                        computeCapsuleAlpha(style, isDark, 0.35f, emphasized),
                        computeCapsuleAlpha(style, isDark, 0.10f, emphasized),
                        0.001f
                    )
                }
            }
        }
    }

    @Test fun capsuleAlphaPreservesDefaultFrostedFeelAndEmphasizedBounds() {
        val frostedDarkDefault = computeCapsuleAlpha(
            style = IslandCapsuleStyle.FROSTED_GLASS,
            isDarkSurface = true,
            rawAlpha = 0.82f,
            isEmphasized = false
        )
        assertEquals(0.56f, frostedDarkDefault, 0.02f)

        val frostedLightDefault = computeCapsuleAlpha(
            style = IslandCapsuleStyle.FROSTED_GLASS,
            isDarkSurface = false,
            rawAlpha = 0.82f,
            isEmphasized = false
        )
        assertEquals(0.61f, frostedLightDefault, 0.02f)

        for (style in IslandCapsuleStyle.entries) {
            for (isDark in listOf(false, true)) {
                for (raw in listOf(0.35f, 0.60f, 0.82f, 0.92f, 0.98f)) {
                    val base = computeCapsuleAlpha(style, isDark, raw, isEmphasized = false)
                    val boosted = computeCapsuleAlpha(style, isDark, raw, isEmphasized = true)
                    assertTrue("Expected emphasized boost for $style/$isDark at $raw", boosted > base)
                    assertTrue("Expected no overflow for $style/$isDark at $raw", boosted <= 1.0f)
                }
                assertEquals(1.0f, computeCapsuleAlpha(style, isDark, 1.0f, isEmphasized = true), 0.001f)
            }
        }
    }
}
