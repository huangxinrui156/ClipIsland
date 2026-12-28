package com.clipisland.app.data.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenshotClassifierTest {

    @Test
    fun matchesColorOsStandardScreenshotPath() {
        assertTrue(
            ScreenshotClassifier.isScreenshot(
                relativePath = "Pictures/Screenshots/",
                displayName = "Screenshot_2026-12-28-10-00-00-01_com.openai.chatgpt.jpg",
                bucketName = "Screenshots"
            )
        )
    }

    @Test
    fun matchesDcimScreenshotsAndLongScreenshots() {
        assertTrue(
            ScreenshotClassifier.isScreenshot(
                relativePath = "DCIM/Screenshots/",
                displayName = "longscreenshot_12345.png",
                bucketName = "Screenshots"
            )
        )
        assertTrue(
            ScreenshotClassifier.isScreenshot(
                relativePath = "Pictures/长截屏/",
                displayName = "IMG_001.jpg",
                bucketName = "长截屏"
            )
        )
    }

    @Test
    fun matchesChineseBucketOrPrefix() {
        assertTrue(
            ScreenshotClassifier.isScreenshot(
                relativePath = "DCIM/其他/",
                displayName = "截屏_20261228.png",
                bucketName = "其他"
            )
        )
    }

    @Test
    fun excludesCameraPhotosAndDownloads() {
        assertFalse(
            ScreenshotClassifier.isScreenshot(
                relativePath = "DCIM/Camera/",
                displayName = "IMG20261228100000.jpg",
                bucketName = "Camera"
            )
        )
        assertFalse(
            ScreenshotClassifier.isScreenshot(
                relativePath = "Pictures/WeiXin/",
                displayName = "mmexport1766899200000.jpg",
                bucketName = "WeiXin"
            )
        )
    }
}
