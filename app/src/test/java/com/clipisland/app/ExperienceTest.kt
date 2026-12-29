package com.clipisland.app

import com.clipisland.app.data.media.ScreenshotGate
import com.clipisland.app.overlay.placePanel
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
        assertEquals(102, placePanel(20, 800, 50, 48, 300, 4, false).y)
        assertEquals(396, placePanel(20, 800, 700, 48, 300, 4, false).y)
        assertEquals(500, placePanel(20, 800, 50, 48, 300, 4, true).y)
    }
    @Test fun keyboardAndRotation() {
        for (bottom in listOf(300, 620, 890)) for (near in listOf(true, false)) {
            for (anchor in 0..900) {
                val panel = placePanel(40, bottom, anchor, 48, 470, 4, near)
                assertTrue(panel.y >= 40 && panel.y + panel.height <= bottom)
            }
        }
    }
}
