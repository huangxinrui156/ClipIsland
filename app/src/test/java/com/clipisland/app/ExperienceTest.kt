package com.clipisland.app

import com.clipisland.app.data.media.ScreenshotGate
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
}
