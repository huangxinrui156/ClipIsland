package com.clipisland.app.data.media

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Bundle
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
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
    private val queryLock = Mutex()
    private var pendingRefresh: Job? = null
    private var session = 0
    private var gate = ScreenshotGate()
    private var eventStart = 0L
    var canObserveScreenshot: () -> Boolean = { true }
    var isPanelExpanded: () -> Boolean = { false }
    private var blocked = false

    private val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            if (!observerRegistered) return
            if (eventStart == 0L) eventStart = System.currentTimeMillis()
            if (!canObserveScreenshot()) blocked = true
            changeSignals.tryEmit(Unit)
        }
    }

    fun startObserving() {
        if (observerRegistered) return
        session++
        gate = ScreenshotGate()
        eventStart = 0L
        blocked = false
        runCatching {
            resolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                contentObserver
            )
            observerRegistered = true
        }.onFailure {
            android.util.Log.w("ClipIsland", "无法监听媒体库", it)
            return
        }
        debounceJob?.cancel()
        val token = session
        val activeGate = gate
        debounceJob = scope.launch(Dispatchers.Main.immediate) {
            changeSignals
                .debounce(200L)
                .collect {
                    val start = eventStart
                    val skip = blocked
                    eventStart = 0L
                    blocked = false
                    queryLock.withLock {
                        val newest = queryLatestScreenshots(limit = 10).firstOrNull()
                        if (token == session && newest != null &&
                            activeGate.accept(newest.id, newest.dateAddedSec, start) &&
                            ScreenshotGate.isScreenshotFolder(newest.relativePath) &&
                            !skip && canObserveScreenshot()
                        ) {
                            prependScreenshot(newest)
                            _newScreenshots.tryEmit(newest)
                        }
                        if (token == session && isPanelExpanded()) {
                            refreshInternal()
                        }
                    }
                }
        }
        scope.launch(Dispatchers.Main.immediate) {
            queryLock.withLock {
                if (session == token) {
                    activeGate.seed(queryLatestScreenshots(limit = 20).map { it.id })
                }
            }
        }
    }

    fun stopObserving() {
        if (!observerRegistered) return
        runCatching { resolver.unregisterContentObserver(contentObserver) }
        session++
        observerRegistered = false
        debounceJob?.cancel()
        debounceJob = null
    }

    @Synchronized
    fun refresh() {
        pendingRefresh?.cancel()
        pendingRefresh = scope.launch {
            delay(80)
            queryLock.withLock { refreshInternal() }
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

    private suspend fun queryLatestScreenshots(limit: Int): List<ImageItem> =
        withContext(Dispatchers.IO) {
            queryImages(limit = limit).filter { it.isScreenshot }
        }

    private fun prependScreenshot(item: ImageItem) {
        val currentScreenshots = _screenshotImages.value
        if (currentScreenshots.none { it.id == item.id }) {
            _screenshotImages.value = (listOf(item) + currentScreenshots).take(MAX_RECENT_ITEMS)
        }
        val currentRecent = _recentImages.value
        if (currentRecent.none { it.id == item.id }) {
            _recentImages.value = (listOf(item) + currentRecent).take(MAX_RECENT_ITEMS)
        }
    }

    private suspend fun refreshInternal(): List<ImageItem> {
        val (allRecent, screenshots, albumSummaries) = withContext(Dispatchers.IO) {
            val recent = queryImages(limit = MAX_RECENT_ITEMS)
            val shots = recent.filter { it.isScreenshot }
            val albumMap = linkedMapOf<Long, MutableList<ImageItem>>()
            for (item in recent) {
                albumMap.getOrPut(item.bucketId) { mutableListOf() }.add(item)
            }
            val summaries = albumMap.values.map { list ->
                val first = list.first()
                AlbumSummary(
                    bucketId = first.bucketId,
                    name = first.bucketName.ifBlank { "未命名相册" },
                    coverUri = first.mediaStoreUri,
                    count = list.size,
                    latestAddedSec = first.dateAddedSec
                )
            }.sortedByDescending { it.latestAddedSec }
            Triple(recent, shots, summaries)
        }

        _recentImages.value = allRecent
        _screenshotImages.value = screenshots
        _albums.value = albumSummaries

        return screenshots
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
            val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val args = Bundle().apply {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                if (extraArgs != null) putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, extraArgs)
                putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sortOrder)
                putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
            }
            val cursorResult = try {
                resolver.query(uri, projection, args, null)
            } catch (_: IllegalArgumentException) {
                resolver.query(uri, projection, selection, extraArgs, sortOrder)
            }
            cursorResult?.use { cursor ->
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
        }.onFailure { android.util.Log.w("ClipIsland", "媒体查询失败", it) }
        return results
    }

    companion object {
        const val MAX_RECENT_ITEMS = 300
    }
}
