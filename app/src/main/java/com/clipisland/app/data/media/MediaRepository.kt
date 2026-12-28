package com.clipisland.app.data.media

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.clipisland.app.data.model.AlbumSummary
import com.clipisland.app.data.model.ImageItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(FlowPreview::class)
class MediaRepository(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val resolver: ContentResolver = context.contentResolver

    private val _recentImages = MutableStateFlow<List<ImageItem>>(emptyList())
    val recentImages: StateFlow<List<ImageItem>> = _recentImages.asStateFlow()

    private val _screenshotImages = MutableStateFlow<List<ImageItem>>(emptyList())
    val screenshotImages: StateFlow<List<ImageItem>> = _screenshotImages.asStateFlow()

    private val _albums = MutableStateFlow<List<AlbumSummary>>(emptyList())
    val albums: StateFlow<List<AlbumSummary>> = _albums.asStateFlow()

    private val _newScreenshots = MutableSharedFlow<ImageItem>(extraBufferCapacity = 8)
    val newScreenshots: SharedFlow<ImageItem> = _newScreenshots.asSharedFlow()

    private val changeSignals = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    private var observerRegistered = false
    private var debounceJob: Job? = null
    private var hasCompletedInitialLoad = false
    private var lastMaxScreenshotId = -1L
    private var lastMaxScreenshotAddedSec = -1L

    private val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            changeSignals.tryEmit(Unit)
        }
    }

    fun startObserving() {
        if (observerRegistered) return
        runCatching {
            resolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                contentObserver
            )
            observerRegistered = true
        }
        debounceJob?.cancel()
        debounceJob = scope.launch {
            changeSignals
                .debounce(350L)
                .collect {
                    refreshInternal(emitNewScreenshot = true)
                }
        }
        refresh()
    }

    fun stopObserving() {
        if (!observerRegistered) return
        runCatching { resolver.unregisterContentObserver(contentObserver) }
        observerRegistered = false
        debounceJob?.cancel()
        debounceJob = null
    }

    fun refresh() {
        scope.launch {
            refreshInternal(emitNewScreenshot = false)
        }
    }

    suspend fun getImagesInAlbum(bucketId: Long, limit: Int = 200): List<ImageItem> =
        withContext(Dispatchers.IO) {
            queryImages(
                extraSelection = "${MediaStore.Images.Media.BUCKET_ID} = ?",
                extraArgs = arrayOf(bucketId.toString()),
                limit = limit
            )
        }

    suspend fun getImagesByIds(ids: Set<Long>): List<ImageItem> =
        withContext(Dispatchers.IO) {
            if (ids.isEmpty()) return@withContext emptyList()
            val cached = _recentImages.value.associateBy { it.id }
            val missing = ids.filter { it !in cached }
            val fromCache = ids.mapNotNull { cached[it] }
            if (missing.isEmpty()) {
                return@withContext fromCache.sortedByDescending { it.dateAddedSec }
            }
            val placeholders = missing.joinToString(",") { "?" }
            val fetched = queryImages(
                extraSelection = "${MediaStore.Images.Media._ID} IN ($placeholders)",
                extraArgs = missing.map { it.toString() }.toTypedArray(),
                limit = missing.size
            )
            (fromCache + fetched)
                .distinctBy { it.id }
                .sortedByDescending { it.dateAddedSec }
        }

    private suspend fun refreshInternal(emitNewScreenshot: Boolean) {
        val allRecent = withContext(Dispatchers.IO) {
            queryImages(limit = MAX_RECENT_ITEMS)
        }
        val screenshots = allRecent.filter { it.isScreenshot }

        val albumMap = linkedMapOf<Long, MutableList<ImageItem>>()
        for (item in allRecent) {
            albumMap.getOrPut(item.bucketId) { mutableListOf() }.add(item)
        }
        val albumSummaries = albumMap.values.map { list ->
            val first = list.first()
            AlbumSummary(
                bucketId = first.bucketId,
                name = first.bucketName.ifBlank { "未命名相册" },
                coverUri = first.mediaStoreUri,
                count = list.size,
                latestAddedSec = first.dateAddedSec
            )
        }.sortedByDescending { it.latestAddedSec }

        _recentImages.value = allRecent
        _screenshotImages.value = screenshots
        _albums.value = albumSummaries

        val newestShot = screenshots.firstOrNull()
        if (newestShot != null) {
            val isNewer = hasCompletedInitialLoad && (
                newestShot.id > lastMaxScreenshotId ||
                    newestShot.dateAddedSec > lastMaxScreenshotAddedSec
                )
            if (emitNewScreenshot && isNewer) {
                _newScreenshots.tryEmit(newestShot)
            }
            lastMaxScreenshotId = maxOf(lastMaxScreenshotId, newestShot.id)
            lastMaxScreenshotAddedSec = maxOf(lastMaxScreenshotAddedSec, newestShot.dateAddedSec)
        }
        hasCompletedInitialLoad = true
    }

    private fun queryImages(
        extraSelection: String? = null,
        extraArgs: Array<String>? = null,
        limit: Int = MAX_RECENT_ITEMS
    ): List<ImageItem> {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT
        )

        val baseSelection = "${MediaStore.Images.Media.SIZE} > 0 AND ${MediaStore.Images.Media.IS_PENDING} = 0"
        val selection = if (extraSelection.isNullOrBlank()) {
            baseSelection
        } else {
            "$baseSelection AND ($extraSelection)"
        }
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC"

        val results = ArrayList<ImageItem>(minOf(limit, 128))
        runCatching {
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                extraArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)
                val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)

                while (cursor.moveToNext() && results.size < limit) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol).orEmpty()
                    val mimeType = cursor.getString(mimeCol)?.takeIf { it.isNotBlank() } ?: "image/jpeg"
                    val relativePath = cursor.getString(pathCol).orEmpty()
                    val bucketId = cursor.getLong(bucketIdCol)
                    val bucketName = cursor.getString(bucketNameCol).orEmpty()
                    val dateAdded = cursor.getLong(dateCol)
                    val size = cursor.getLong(sizeCol)
                    val width = if (cursor.isNull(widthCol)) 0 else cursor.getInt(widthCol)
                    val height = if (cursor.isNull(heightCol)) 0 else cursor.getInt(heightCol)
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    results.add(
                        ImageItem(
                            id = id,
                            mediaStoreUri = uri,
                            displayName = displayName,
                            mimeType = mimeType,
                            relativePath = relativePath,
                            bucketId = bucketId,
                            bucketName = bucketName,
                            dateAddedSec = dateAdded,
                            sizeBytes = size,
                            width = width,
                            height = height,
                            isScreenshot = ScreenshotClassifier.isScreenshot(
                                relativePath = relativePath,
                                displayName = displayName,
                                bucketName = bucketName
                            )
                        )
                    )
                }
            }
        }
        return results
    }

    companion object {
        const val MAX_RECENT_ITEMS = 300
    }
}
