package com.clipisland.app.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.ContextThemeWrapper
import android.view.Display
import android.view.DragEvent
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.clipisland.app.AppContainer
import com.clipisland.app.R
import com.clipisland.app.core.DragHelper
import com.clipisland.app.core.HapticHelper
import com.clipisland.app.core.MediaAccessLevel
import com.clipisland.app.core.PermissionHelper
import com.clipisland.app.data.model.DragDiagnosticRecord
import com.clipisland.app.data.model.ImageItem
import com.clipisland.app.data.model.IslandAnchorMode
import com.clipisland.app.data.model.IslandSettings
import com.clipisland.app.data.model.OverlayDragMode
import com.clipisland.app.overlay.ui.IslandOverlayRoot
import com.clipisland.app.ui.MainActivity
import com.clipisland.app.ui.PreviewActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 全局灵动岛悬浮窗控制器。
 *
 * 关键修复与设计：
 * 1. 使用 WindowContext（API 31+）+ ContextThemeWrapper 创建悬浮窗 View 与获取 WindowMetrics。
 * 2. 每次 attach() 创建全新的 OverlayLifecycleOwner，并同时绑定到根窗口 FrameLayout 与子 ComposeView，
 *    避免 Compose `createLifecycleAwareWindowRecomposer` 在窗口根 View 找不到 ViewTreeLifecycleOwner 崩溃。
 * 3. 默认 `FLAG_NOT_FOCUSABLE` 避免抢占微信输入法焦点。
 * 4. `startDragAndDrop` 启动后立即收起并附加 `FLAG_NOT_TOUCHABLE` 穿透，18s 超时看门狗防卡死。
 */
class IslandOverlayController(
    private val serviceContext: Context,
    private val container: AppContainer,
    private val scope: CoroutineScope
) {
    private val uiContext: Context = createOverlayUiContext(serviceContext)
    private val windowManager: WindowManager =
        uiContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var lifecycleOwner: OverlayLifecycleOwner? = null

    private val modeFlow = MutableStateFlow(IslandMode.COLLAPSED)
    private val settingsFlow = MutableStateFlow(IslandSettings())
    private val peekScreenshotFlow = MutableStateFlow<ImageItem?>(null)
    private val bannerFlow = MutableStateFlow<DragFeedbackBanner?>(null)
    private val mediaPermissionFlow = MutableStateFlow(true)

    private var rootView: FrameLayout? = null
    private var composeView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var isAttached = false

    private var currentDragItems: List<ImageItem> = emptyList()
    private var peekDismissJob: Job? = null
    private var bannerDismissJob: Job? = null
    private var dragWatchdogJob: Job? = null
    private var baseCutoutYpx: Int = 0

    private var hiddenByApp = false
    private var hiddenByLandscape = false

    fun attach(initialSettings: IslandSettings) {
        if (isAttached) return
        if (!PermissionHelper.canDrawOverlays(serviceContext)) {
            container.overlayStatusMessage.value = "悬浮窗挂载跳过：未获得悬浮窗权限"
            return
        }

        // 先同步设置状态，确保 applyEffectiveVisibility() 看到最新的 islandEnabled
        settingsFlow.value = initialSettings
        baseCutoutYpx = computeDefaultCutoutTopPx()
        mediaPermissionFlow.value =
            PermissionHelper.getMediaAccessLevel(serviceContext) != MediaAccessLevel.DENIED

        val owner = OverlayLifecycleOwner()
        owner.attach()

        val params = buildLayoutParams(IslandMode.COLLAPSED, initialSettings)
        val containerView = createRootContainer().apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
        }

        val compose = ComposeView(uiContext).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val mode by modeFlow.collectAsState()
                val settings by settingsFlow.collectAsState()
                val recent by container.mediaRepository.recentImages.collectAsState()
                val screenshots by container.mediaRepository.screenshotImages.collectAsState()
                val albums by container.mediaRepository.albums.collectAsState()
                val peek by peekScreenshotFlow.collectAsState()
                val banner by bannerFlow.collectAsState()
                val hasMedia by mediaPermissionFlow.collectAsState()

                IslandOverlayRoot(
                    mode = mode,
                    settings = settings,
                    recentImages = recent,
                    screenshotImages = screenshots,
                    albums = albums,
                    peekScreenshot = peek,
                    feedbackBanner = banner,
                    hasMediaPermission = hasMedia,
                    loadAlbumImages = { bucketId -> container.mediaRepository.getImagesInAlbum(bucketId) },
                    preloadThumbnail = { item -> container.dragThumbnailCache.preload(item.id, item.mediaStoreUri) },
                    getCachedThumbnail = { id -> container.dragThumbnailCache.getCached(id) },
                    onExpand = ::handleCapsuleTap,
                    onCollapse = ::collapse,
                    onHideTemporarily = {
                        scope.launch { container.settingsRepository.setTemporarilyHidden(true) }
                    },
                    onStartDrag = ::initiateDrag,
                    onToggleFavorite = { id ->
                        HapticHelper.tick(serviceContext, settingsFlow.value.enableHaptics)
                        scope.launch { container.settingsRepository.toggleFavorite(id) }
                    },
                    onAddFavorites = { ids ->
                        HapticHelper.confirm(serviceContext, settingsFlow.value.enableHaptics)
                        scope.launch { container.settingsRepository.addFavorites(ids) }
                        showBanner(DragFeedbackBanner("已加入收藏"))
                    },
                    onOpenPreview = { item ->
                        collapse()
                        val intent = PreviewActivity.createIntent(serviceContext, item.id, item.mediaStoreUri)
                        runCatching { serviceContext.startActivity(intent) }
                    },
                    onCopyImages = { items ->
                        DragHelper.copyImagesToClipboard(serviceContext, items, settingsFlow.value.dragUriMode)
                        HapticHelper.confirm(serviceContext, settingsFlow.value.enableHaptics)
                        collapse()
                    },
                    onShareImages = { items ->
                        collapse()
                        DragHelper.shareImages(serviceContext, items, settingsFlow.value.dragUriMode)
                    },
                    onOpenMainApp = {
                        collapse()
                        val intent = Intent(serviceContext, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        runCatching { serviceContext.startActivity(intent) }
                    },
                    onDismissBanner = {
                        bannerDismissJob?.cancel()
                        bannerFlow.value = null
                    }
                )
            }
        }

        containerView.addView(
            compose,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        runCatching {
            windowManager.addView(containerView, params)
            lifecycleOwner = owner
            rootView = containerView
            composeView = compose
            layoutParams = params
            isAttached = true
            applyEffectiveVisibility()
            val anchorLabel = if (initialSettings.anchorMode == IslandAnchorMode.BELOW_STATUS_BAR) {
                "状态栏下方"
            } else {
                "挖孔内"
            }
            container.overlayStatusMessage.value =
                "悬浮窗已挂载 ($anchorLabel · y=${params.y}px)"
        }.onFailure { err ->
            val msg = "悬浮窗挂载失败: ${err.javaClass.simpleName}: ${err.message}"
            container.overlayStatusMessage.value = msg
            container.diagnosticsStore.add(
                DragDiagnosticRecord(
                    timestampMs = System.currentTimeMillis(),
                    itemCount = 0,
                    uriMode = initialSettings.dragUriMode,
                    windowMode = initialSettings.overlayDragMode,
                    startSucceeded = false,
                    dropAccepted = false,
                    sampleUri = "window://overlay",
                    note = msg
                )
            )
            owner.detach()
            lifecycleOwner = null
            rootView = null
            composeView = null
            layoutParams = null
            isAttached = false
        }
    }

    fun detach() {
        peekDismissJob?.cancel()
        bannerDismissJob?.cancel()
        dragWatchdogJob?.cancel()
        val view = rootView
        if (isAttached && view != null) {
            runCatching { windowManager.removeViewImmediate(view) }
        }
        isAttached = false
        rootView = null
        composeView = null
        layoutParams = null
        lifecycleOwner?.detach()
        lifecycleOwner = null
        container.overlayStatusMessage.value = null
    }

    fun updateSettings(settings: IslandSettings) {
        settingsFlow.value = settings
        mediaPermissionFlow.value =
            PermissionHelper.getMediaAccessLevel(serviceContext) != MediaAccessLevel.DENIED
        baseCutoutYpx = computeDefaultCutoutTopPx()
        applyEffectiveVisibility()
        if (isAttached && modeFlow.value != IslandMode.HIDDEN) {
            refreshWindowLayout(modeFlow.value)
        }
    }

    fun setHiddenByApp(hidden: Boolean) {
        if (hiddenByApp == hidden) return
        hiddenByApp = hidden
        applyEffectiveVisibility()
    }

    fun setHiddenByLandscape(hidden: Boolean) {
        if (hiddenByLandscape == hidden) return
        hiddenByLandscape = hidden
        applyEffectiveVisibility()
    }

    fun onNewScreenshot(item: ImageItem) {
        val settings = settingsFlow.value
        if (!settings.enableScreenshotPeek) return
        if (modeFlow.value == IslandMode.HIDDEN ||
            modeFlow.value == IslandMode.EXPANDED ||
            modeFlow.value == IslandMode.DRAGGING
        ) {
            return
        }
        scope.launch { container.dragThumbnailCache.preload(item.id, item.mediaStoreUri) }
        peekScreenshotFlow.value = item
        modeFlow.value = IslandMode.PEEK_NEW_SCREENSHOT
        refreshWindowLayout(IslandMode.PEEK_NEW_SCREENSHOT)
        HapticHelper.tick(serviceContext, settings.enableHaptics)

        peekDismissJob?.cancel()
        peekDismissJob = scope.launch {
            delay(PEEK_DURATION_MS)
            if (modeFlow.value == IslandMode.PEEK_NEW_SCREENSHOT) {
                peekScreenshotFlow.value = null
                modeFlow.value = IslandMode.COLLAPSED
                refreshWindowLayout(IslandMode.COLLAPSED)
            }
        }
    }

    fun collapse() {
        if (modeFlow.value == IslandMode.HIDDEN || modeFlow.value == IslandMode.COLLAPSED) return
        modeFlow.value = IslandMode.COLLAPSED
        peekScreenshotFlow.value = null
        refreshWindowLayout(IslandMode.COLLAPSED)
    }

    private fun handleCapsuleTap() {
        val settings = settingsFlow.value
        HapticHelper.tick(serviceContext, settings.enableHaptics)
        mediaPermissionFlow.value =
            PermissionHelper.getMediaAccessLevel(serviceContext) != MediaAccessLevel.DENIED
        container.mediaRepository.refresh()
        peekDismissJob?.cancel()
        peekScreenshotFlow.value = null

        if (settings.overlayDragMode == OverlayDragMode.TRANSPARENT_ACTIVITY_BRIDGE) {
            val intent = Intent(serviceContext, DragBridgeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            runCatching { serviceContext.startActivity(intent) }
            return
        }

        modeFlow.value = IslandMode.EXPANDED
        refreshWindowLayout(IslandMode.EXPANDED)
    }

    private fun initiateDrag(view: View, items: List<ImageItem>, thumbnail: Bitmap?) {
        val settings = settingsFlow.value
        currentDragItems = items

        val result = DragHelper.startGlobalImageDrag(
            view = view,
            items = items,
            thumbnail = thumbnail,
            uriMode = settings.dragUriMode
        )

        container.diagnosticsStore.add(
            DragDiagnosticRecord(
                timestampMs = System.currentTimeMillis(),
                itemCount = items.size,
                uriMode = settings.dragUriMode,
                windowMode = settings.overlayDragMode,
                startSucceeded = result.started,
                dropAccepted = if (result.started) null else false,
                sampleUri = result.sampleUri,
                note = result.errorMessage ?: "已发起全局拖放 (${result.mimeTypes.joinToString()})"
            )
        )

        if (result.started) {
            HapticHelper.dragStart(serviceContext, settings.enableHaptics)
            enterDraggingPassthrough()
        } else {
            HapticHelper.softError(serviceContext, settings.enableHaptics)
            collapse()
            showBanner(
                DragFeedbackBanner(
                    text = "拖放受限 · 点此复制",
                    fallbackItems = items,
                    isError = true
                )
            )
        }
    }

    private fun enterDraggingPassthrough() {
        modeFlow.value = IslandMode.DRAGGING
        refreshWindowLayout(IslandMode.DRAGGING)
        dragWatchdogJob?.cancel()
        dragWatchdogJob = scope.launch {
            delay(DRAG_WATCHDOG_MS)
            if (modeFlow.value == IslandMode.DRAGGING) {
                container.diagnosticsStore.updateLatestDropResult(
                    accepted = false,
                    note = "未收到 ACTION_DRAG_ENDED，看门狗已自动恢复悬浮窗"
                )
                restoreAfterDrag(accepted = null)
            }
        }
    }

    private fun restoreAfterDrag(accepted: Boolean?) {
        dragWatchdogJob?.cancel()
        dragWatchdogJob = null
        val fallback = currentDragItems
        currentDragItems = emptyList()

        val targetMode = if (shouldBeHidden()) IslandMode.HIDDEN else IslandMode.COLLAPSED
        modeFlow.value = targetMode
        applyEffectiveVisibility()
        if (targetMode != IslandMode.HIDDEN) {
            refreshWindowLayout(targetMode)
        }

        if (accepted == true) {
            HapticHelper.confirm(serviceContext, settingsFlow.value.enableHaptics)
            showBanner(DragFeedbackBanner("已拖入目标应用"))
        } else if (accepted == false && fallback.isNotEmpty()) {
            HapticHelper.softError(serviceContext, settingsFlow.value.enableHaptics)
            showBanner(
                DragFeedbackBanner(
                    text = "未接收 · 点此复制",
                    fallbackItems = fallback,
                    isError = true
                )
            )
        }
    }

    private fun showBanner(banner: DragFeedbackBanner) {
        bannerDismissJob?.cancel()
        bannerFlow.value = banner
        if (isAttached && modeFlow.value == IslandMode.COLLAPSED) {
            refreshWindowLayout(IslandMode.COLLAPSED)
        }
        bannerDismissJob = scope.launch {
            delay(BANNER_DURATION_MS)
            bannerFlow.value = null
            if (isAttached && modeFlow.value == IslandMode.COLLAPSED) {
                refreshWindowLayout(IslandMode.COLLAPSED)
            }
        }
    }

    private fun shouldBeHidden(): Boolean {
        val s = settingsFlow.value
        return !s.islandEnabled || s.temporarilyHidden || hiddenByApp || hiddenByLandscape
    }

    private fun applyEffectiveVisibility() {
        val view = rootView ?: return
        if (shouldBeHidden()) {
            modeFlow.value = IslandMode.HIDDEN
            view.visibility = View.GONE
        } else {
            view.visibility = View.VISIBLE
            if (modeFlow.value == IslandMode.HIDDEN) {
                modeFlow.value = IslandMode.COLLAPSED
                refreshWindowLayout(IslandMode.COLLAPSED)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createRootContainer(): FrameLayout {
        return object : FrameLayout(uiContext) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (ev.action == MotionEvent.ACTION_OUTSIDE && modeFlow.value == IslandMode.EXPANDED) {
                    collapse()
                    return true
                }
                return super.dispatchTouchEvent(ev)
            }
        }.apply {
            setOnDragListener { _, event ->
                when (event.action) {
                    DragEvent.ACTION_DRAG_STARTED -> true
                    DragEvent.ACTION_DRAG_ENDED -> {
                        val accepted = event.result
                        container.diagnosticsStore.updateLatestDropResult(
                            accepted = accepted,
                            note = if (accepted) {
                                "目标应用已接收图片 (ACTION_DRAG_ENDED result=true)"
                            } else {
                                "未放下或目标应用拒绝接收 (result=false)"
                            }
                        )
                        restoreAfterDrag(accepted)
                        true
                    }
                    else -> false
                }
            }
        }
    }

    private fun refreshWindowLayout(mode: IslandMode) {
        val view = rootView ?: return
        if (!isAttached) return
        val updated = buildLayoutParams(mode, settingsFlow.value)
        layoutParams = updated
        runCatching { windowManager.updateViewLayout(view, updated) }
            .onFailure { err ->
                container.overlayStatusMessage.value =
                    "悬浮窗布局更新失败: ${err.javaClass.simpleName}: ${err.message}"
            }
    }

    private fun buildLayoutParams(mode: IslandMode, settings: IslandSettings): WindowManager.LayoutParams {
        val density = uiContext.resources.displayMetrics.density
        val fallbackWidth = uiContext.resources.displayMetrics.widthPixels
        val screenWidth = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                windowManager.currentWindowMetrics.bounds.width()
            } else {
                fallbackWidth
            }
        }.getOrDefault(fallbackWidth).coerceAtLeast(320)

        val widthPx = when (mode) {
            IslandMode.EXPANDED -> (screenWidth - (8f * density).roundToInt()).coerceAtLeast(300)
            else -> WindowManager.LayoutParams.WRAP_CONTENT
        }
        val heightPx = WindowManager.LayoutParams.WRAP_CONTENT

        val baseFlags = if (settings.anchorMode == IslandAnchorMode.INSIDE_STATUS_BAR && mode != IslandMode.EXPANDED) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        } else {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }

        val flags = when (mode) {
            IslandMode.DRAGGING -> {
                baseFlags or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
            IslandMode.EXPANDED -> {
                val watchOutside = baseFlags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                if (settings.overlayDragMode == OverlayDragMode.FOCUSABLE_ON_EXPAND) {
                    watchOutside
                } else {
                    watchOutside or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                }
            }
            else -> {
                baseFlags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            }
        }

        val statusBarHeightPx = computeStatusBarHeightPx()
        val yPx = when {
            mode == IslandMode.EXPANDED -> {
                (statusBarHeightPx + (6f * density).roundToInt() +
                    (settings.offsetYdp * density).roundToInt().coerceAtLeast(0))
            }
            settings.anchorMode == IslandAnchorMode.BELOW_STATUS_BAR -> {
                (statusBarHeightPx + (4f * density).roundToInt() +
                    (settings.offsetYdp * density).roundToInt()).coerceAtLeast(0)
            }
            else -> {
                (baseCutoutYpx + (settings.offsetYdp * density).roundToInt()).coerceAtLeast(0)
            }
        }

        return WindowManager.LayoutParams(
            widthPx,
            heightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = (settings.offsetXdp * density).roundToInt()
            y = yPx
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
        }
    }

    private fun computeStatusBarHeightPx(): Int {
        val density = uiContext.resources.displayMetrics.density
        val fallback = (38f * density).roundToInt()
        val resHeight = runCatching {
            val resId = uiContext.resources.getIdentifier("status_bar_height", "dimen", "android")
            if (resId > 0) uiContext.resources.getDimensionPixelSize(resId) else 0
        }.getOrDefault(0)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return if (resHeight > 0) resHeight else fallback
        }
        val insetHeight = runCatching {
            val insets = windowManager.currentWindowMetrics.windowInsets
            val barTop = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
            val cutoutTop = insets.displayCutout?.safeInsetTop ?: 0
            maxOf(barTop, cutoutTop)
        }.getOrDefault(0)
        return maxOf(insetHeight, resHeight).takeIf { it > 0 } ?: fallback
    }

    private fun computeDefaultCutoutTopPx(): Int {
        val density = uiContext.resources.displayMetrics.density
        val fallback = (10f * density).roundToInt()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return fallback
        return runCatching {
            val cutout = windowManager.currentWindowMetrics.windowInsets.displayCutout
                ?: return fallback
            val topRect = cutout.boundingRects.minByOrNull { it.top } ?: return fallback
            (topRect.top - (2f * density).roundToInt()).coerceAtLeast((6f * density).roundToInt())
        }.getOrDefault(fallback)
    }

    private fun createOverlayUiContext(context: Context): Context {
        val windowContext = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
                val display = dm.getDisplay(Display.DEFAULT_DISPLAY)
                if (display != null) {
                    context.createWindowContext(
                        display,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        null
                    )
                } else {
                    context
                }
            }.getOrDefault(context)
        } else {
            context
        }
        return ContextThemeWrapper(windowContext, R.style.Theme_ClipIsland)
    }

    companion object {
        private const val PEEK_DURATION_MS = 2800L
        private const val BANNER_DURATION_MS = 3800L
        private const val DRAG_WATCHDOG_MS = 18_000L
    }
}
