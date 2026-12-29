package com.clipisland.app.core

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.PersistableBundle
import android.os.Build
import android.view.View
import android.widget.Toast
import com.clipisland.app.data.model.DragUriMode
import com.clipisland.app.data.model.ImageItem
import com.clipisland.app.provider.ClipIslandMediaProvider
import kotlin.math.max
import kotlin.math.roundToInt

data class DragStartResult(
    val started: Boolean,
    val sampleUri: String,
    val mimeTypes: List<String>,
    val errorMessage: String? = null
)

object DragHelper {

    fun resolveUri(context: Context, item: ImageItem, uriMode: DragUriMode): Uri =
        when (uriMode) {
            DragUriMode.PROXY_PROVIDER -> ClipIslandMediaProvider.buildProxyUri(
                authority = ClipIslandMediaProvider.authority(context.packageName),
                mediaId = item.id
            )
            DragUriMode.DIRECT_MEDIASTORE -> item.mediaStoreUri
        }

    fun buildImageClipData(
        context: Context,
        items: List<ImageItem>,
        uriMode: DragUriMode
    ): Triple<ClipData, List<String>, String> {
        require(items.isNotEmpty()) { "items must not be empty" }
        val mimeTypes = items
            .map { it.mimeType.ifBlank { "image/*" } }
            .distinct()
            .ifEmpty { listOf("image/*") }

        val label = if (items.size == 1) "ClipIsland Image" else "ClipIsland Images (${items.size})"
        val description = ClipDescription(label, mimeTypes.toTypedArray())

        val uris = items.map { resolveUri(context, it, uriMode) }
        val clipData = ClipData(description, ClipData.Item(uris.first()))
        for (i in 1 until uris.size) {
            clipData.addItem(ClipData.Item(uris[i]))
        }
        return Triple(clipData, mimeTypes, uris.first().toString())
    }

    fun startGlobalImageDrag(
        view: View,
        items: List<ImageItem>,
        thumbnail: Bitmap?,
        uriMode: DragUriMode
    ): DragStartResult {
        if (items.isEmpty()) {
            return DragStartResult(false, "", emptyList(), "未选择图片")
        }
        val (clipData, mimeTypes, sampleUri) = buildImageClipData(view.context, items, uriMode)
        val flags = View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ
        val density = view.resources.displayMetrics.density
        val shadowBuilder = ImageDragShadowBuilder(
            thumbnail = thumbnail,
            count = items.size,
            density = density
        )

        return try {
            val started = view.startDragAndDrop(
                clipData,
                shadowBuilder,
                items.map { it.id },
                flags
            )
            DragStartResult(
                started = started,
                sampleUri = sampleUri,
                mimeTypes = mimeTypes,
                errorMessage = if (started) null else "系统拒绝了 startDragAndDrop 请求"
            )
        } catch (t: Throwable) {
            DragStartResult(
                started = false,
                sampleUri = sampleUri,
                mimeTypes = mimeTypes,
                errorMessage = t.message ?: t.javaClass.simpleName
            )
        }
    }

    fun copyImagesToClipboard(
        context: Context,
        items: List<ImageItem>,
        uriMode: DragUriMode,
        automatic: Boolean = false
    ): Boolean {
        if (items.isEmpty()) return false
        val (clipData, _, _) = buildImageClipData(context, items, uriMode)
        // 敏感标志仅隐藏系统预览，保留输入法读取图片 URI 的能力。
        clipData.description.extras = PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
        return try {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clipData)
            if (!automatic && Build.VERSION.SDK_INT < 33) {
                Toast.makeText(context, "已复制 ${items.size} 张图片", Toast.LENGTH_SHORT).show()
            }
            true
        } catch (e: RuntimeException) {
            android.util.Log.w("ClipIsland", "剪贴板写入失败", e)
            if (!automatic) {
                Toast.makeText(context, "复制失败，请检查照片权限或改用分享", Toast.LENGTH_SHORT).show()
            }
            false
        }
    }

    fun shareImages(
        context: Context,
        items: List<ImageItem>,
        uriMode: DragUriMode
    ) {
        if (items.isEmpty()) return
        val uris = ArrayList(items.map { resolveUri(context, it, uriMode) })
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = items.first().mimeType.ifBlank { "image/*" }
                putExtra(Intent.EXTRA_STREAM, uris.first())
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
        }.apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "分享图片").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(chooser) }
    }
}

/**
 * 精致圆角卡片拖动阴影（支持多选角标）。
 * 保持简洁纯 Canvas 绘制，避免硬件层在 SurfaceFlinger 跨进程合成时闪烁。
 */
class ImageDragShadowBuilder(
    private val thumbnail: Bitmap?,
    private val count: Int,
    private val density: Float
) : View.DragShadowBuilder() {

    private val cardSizePx = (86f * density).roundToInt()
    private val paddingPx = (10f * density).roundToInt()
    private val cornerRadius = 18f * density
    private val totalSizePx = cardSizePx + paddingPx * 2

    override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
        outShadowSize.set(totalSizePx, totalSizePx)
        outShadowTouchPoint.set(totalSizePx / 2, totalSizePx / 2)
    }

    override fun onDrawShadow(canvas: Canvas) {
        val left = paddingPx.toFloat()
        val top = paddingPx.toFloat()
        val cardRect = RectF(left, top, left + cardSizePx, top + cardSizePx)

        // Stacked back card for multi-select depth
        if (count > 1) {
            val backPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(215, 28, 30, 38)
            }
            canvas.save()
            canvas.rotate(6f, cardRect.centerX(), cardRect.centerY())
            canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, backPaint)
            canvas.restore()
        }

        // Outer soft shadow halo
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 0, 0, 0)
            setShadowLayer(8f * density, 0f, 3f * density, Color.argb(150, 0, 0, 0))
        }
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, shadowPaint)

        // Clipped rounded image
        val clipPath = Path().apply {
            addRoundRect(cardRect, cornerRadius, cornerRadius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)
        if (thumbnail != null && !thumbnail.isRecycled) {
            val src = centerCropRect(thumbnail.width, thumbnail.height)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(thumbnail, src, cardRect, paint)
        } else {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(34, 42, 60)
            }
            canvas.drawRect(cardRect, bgPaint)
            val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 26f * density
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText(
                "图",
                cardRect.centerX(),
                cardRect.centerY() + 9f * density,
                iconPaint
            )
        }
        canvas.restore()

        // Specular hairline border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
            color = Color.argb(210, 255, 255, 255)
        }
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, borderPaint)

        // Count badge pill for multi-item drags
        if (count > 1) {
            val badgeText = count.coerceAtMost(99).toString()
            val badgeRadius = 12f * density
            val cx = cardRect.right - 6f * density
            val cy = cardRect.top + 6f * density
            val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(59, 130, 246)
            }
            val badgeRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f * density
                color = Color.WHITE
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 11.5f * density
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawCircle(cx, cy, badgeRadius, badgeBg)
            canvas.drawCircle(cx, cy, badgeRadius, badgeRing)
            val textOffset = (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(badgeText, cx, cy - textOffset, textPaint)
        }
    }

    private fun centerCropRect(width: Int, height: Int): Rect {
        val side = max(1, minOf(width, height))
        val left = (width - side) / 2
        val top = (height - side) / 2
        return Rect(left, top, left + side, top + side)
    }
}
