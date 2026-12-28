package com.clipisland.app.provider

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.FileNotFoundException

/**
 * 零拷贝只读代理 ContentProvider。
 *
 * 将 MediaStore 图片以 `content://${applicationId}.media/image/{mediaId}` 的形式
 * 暴露给跨应用拖放目标（如 ChatGPT），通过 `grantUriPermissions` 授予临时只读权限，
 * 避免重复复制原图到私有缓存目录，同时绕开部分系统对直接授权 `content://media/...` 的限制。
 */
class ClipIslandMediaProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String {
        val mediaId = parseMediaId(uri) ?: return "image/*"
        val ctx = context ?: return "image/*"
        val targetUri = ContentUris.withAppendedId(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            mediaId
        )
        return runCatching {
            ctx.contentResolver.query(
                targetUri,
                arrayOf(MediaStore.Images.Media.MIME_TYPE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.startsWith("image/") } ?: "image/*"
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val mediaId = parseMediaId(uri) ?: return null
        val ctx = context ?: return null
        val targetUri = ContentUris.withAppendedId(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            mediaId
        )

        var displayName = "image_$mediaId.jpg"
        var size = 0L
        var mimeType = "image/jpeg"

        runCatching {
            ctx.contentResolver.query(
                targetUri,
                arrayOf(
                    MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.SIZE,
                    MediaStore.Images.Media.MIME_TYPE
                ),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    if (!cursor.isNull(1)) size = cursor.getLong(1)
                    cursor.getString(2)?.takeIf { it.isNotBlank() }?.let { mimeType = it }
                }
            }
        }

        val cols = projection ?: arrayOf(
            OpenableColumns.DISPLAY_NAME,
            OpenableColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE
        )
        val matrix = MatrixCursor(cols, 1)
        val row = arrayOfNulls<Any>(cols.size)
        for (i in cols.indices) {
            row[i] = when (cols[i]) {
                OpenableColumns.DISPLAY_NAME -> displayName
                OpenableColumns.SIZE -> size
                MediaStore.MediaColumns.MIME_TYPE -> mimeType
                else -> null
            }
        }
        matrix.addRow(row)
        return matrix
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r" && mode != "rt") {
            throw SecurityException("ClipIslandMediaProvider is read-only (mode=$mode)")
        }
        val mediaId = parseMediaId(uri)
            ?: throw FileNotFoundException("Invalid media uri: $uri")
        val ctx = context
            ?: throw FileNotFoundException("Provider context unavailable")
        val targetUri = ContentUris.withAppendedId(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            mediaId
        )
        return ctx.contentResolver.openFileDescriptor(targetUri, "r")
            ?: throw FileNotFoundException("Unable to open MediaStore item $mediaId")
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("Read-only provider")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Read-only provider")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = throw UnsupportedOperationException("Read-only provider")

    companion object {
        const val PATH_SEGMENT_IMAGE = "image"

        fun authority(packageName: String): String = "$packageName.media"

        fun buildProxyUri(authority: String, mediaId: Long): Uri =
            Uri.Builder()
                .scheme("content")
                .authority(authority)
                .appendPath(PATH_SEGMENT_IMAGE)
                .appendPath(mediaId.toString())
                .build()

        /**
         * 严格解析 `content://<authority>/image/<positiveLong>`，拒绝路径穿越与非法参数。
         */
        fun parseMediaId(uri: Uri, expectedAuthority: String? = null): Long? =
            parseMediaIdParts(
                scheme = uri.scheme,
                authority = uri.authority,
                segments = uri.pathSegments,
                expectedAuthority = expectedAuthority
            )

        internal fun parseMediaIdParts(
            scheme: String?,
            authority: String?,
            segments: List<String>,
            expectedAuthority: String? = null
        ): Long? {
            if (scheme != "content") return null
            if (expectedAuthority != null && authority != expectedAuthority) return null
            if (segments.size != 2) return null
            if (segments[0] != PATH_SEGMENT_IMAGE) return null
            val rawId = segments[1]
            if (rawId.isEmpty() || !rawId.all { it in '0'..'9' }) return null
            return rawId.toLongOrNull()?.takeIf { it > 0L }
        }
    }
}
