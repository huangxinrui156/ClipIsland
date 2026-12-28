package com.clipisland.app.data.media

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 有界缩略图缓存（最多 24 张、最长边约 180px），专用于发起跨应用拖放阴影绘制，
 * 避免在长按瞬间于主线程解码原图，同时严格控制后台内存占用。
 */
class DragThumbnailCache(private val context: Context) {

    private val cache = object : LruCache<Long, Bitmap>(MAX_ENTRIES) {}

    fun getCached(mediaId: Long): Bitmap? = cache.get(mediaId)

    suspend fun preload(mediaId: Long, uri: Uri): Bitmap? {
        cache.get(mediaId)?.let { return it }
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val loaded = context.contentResolver.loadThumbnail(uri, Size(THUMB_PX, THUMB_PX), null)
                if (loaded.config == Bitmap.Config.HARDWARE) {
                    loaded.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    loaded
                }
            }.getOrNull()
        }
        if (bitmap != null) {
            cache.put(mediaId, bitmap)
        }
        return bitmap
    }

    fun clear() {
        cache.evictAll()
    }

    companion object {
        private const val MAX_ENTRIES = 24
        private const val THUMB_PX = 192
    }
}
