package com.clipisland.app.data.media

/**
 * 纯 Kotlin 截图分类规则，便于单元测试覆盖 ColorOS 及主流安卓机型路径。
 */
object ScreenshotClassifier {

    private val folderKeywords = listOf(
        "screenshots",
        "screenshot",
        "screen_capture",
        "screencapture",
        "longscreenshot",
        "long_screenshot",
        "截屏",
        "长截屏",
        "截图"
    )

    private val fileNamePrefixes = listOf(
        "screenshot_",
        "screenshot-",
        "screenshot ",
        "screencapture",
        "longscreenshot",
        "截屏",
        "长截屏",
        "截图"
    )

    fun isScreenshot(
        relativePath: String?,
        displayName: String?,
        bucketName: String?
    ): Boolean {
        val normPath = relativePath.orEmpty().lowercase()
        val normBucket = bucketName.orEmpty().lowercase()
        val normName = displayName.orEmpty().lowercase()

        if (folderKeywords.any { normPath.contains(it) || normBucket.contains(it) }) {
            return true
        }
        return fileNamePrefixes.any { normName.startsWith(it) || normName.contains("screenshot") }
    }
}
