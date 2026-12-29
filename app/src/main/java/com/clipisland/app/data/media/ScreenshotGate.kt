package com.clipisland.app.data.media

/** 普通界面刷新不推进此游标。仅监听器能消费新截图，隐藏时也消费，恢复时不补发。 */
internal class ScreenshotGate {
    private var highId: Long? = null

    fun seed(ids: List<Long>) { highId = ids.maxOrNull() ?: 0L }

    fun accept(id: Long, addedSec: Long, observedMs: Long): Boolean {
        val previous = highId ?: return false
        if (id <= previous) return false
        highId = id
        return observedMs > 0 && addedSec in (observedMs / 1000 - 4)..(observedMs / 1000 + 5)
    }

    companion object {
        fun isScreenshotFolder(path: String): Boolean {
            val parts = path.trim('/').lowercase().split('/')
            return parts.first() in setOf("pictures", "dcim", "screenshots", "截图", "截屏") &&
                parts.any { it.replace("_", "").replace(" ", "") in setOf(
                    "screenshot", "screenshots", "screencapture", "longscreenshot", "longscreenshots",
                    "截图", "截屏", "屏幕截图", "长截屏", "长截图"
                ) }
        }
    }
}
