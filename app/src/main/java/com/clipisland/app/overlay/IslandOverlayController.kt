package com.clipisland.app.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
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
import android.view.ViewConfiguration
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.clipisland.app.data.model.ImageCategory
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
import com.clipisland.app.data.model.IslandCapsuleStyle
import com.clipisland.app.data.model.IslandSettings
import com.clipisland.app.data.model.OverlayDragMode
import com.clipisland.app.overlay.ui.IslandOverlayRoot
import com.clipisland.app.ui.MainActivity
import com.clipisland.app.ui.PreviewActivity
import java.util.function.Consumer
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
    val isExpanded: Boolean get() = modeFlow.value == IslandMode.EXPANDED

    private var currentDragItems: List<ImageItem> = emptyList()
    private var peekDismissJob: Job? = null
    private var bannerDismissJob: Job? = null
    private var dragWatchdogJob: Job? = null
    private var baseCutoutYpx: Int = 0

    private val openScreenshots = MutableStateFlow(false)
    private val keyboardVisibleFlow = MutableStateFlow(false)
    private val systemDarkFlow = MutableStateFlow(isNightMode(serviceContext.resources.configuration))
    private val crossWindowBlurEnabledFlow = MutableStateFlow(false)
    private var blurListener: Consumer<Boolean>? = null
    private var bottomInset = 0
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
        systemDarkFlow.value = isNightMode(serviceContext.resources.configuration)
        baseCutoutYpx = computeDefaultCutoutTopPx()
        mediaPermissionFlow.value =
            PermissionHelper.getMediaAccessLevel(serviceContext) != MediaAccessLevel.DENIED
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            crossWindowBlurEnabledFlow.value = runCatching { windowManager.isCrossWindowBlurEnabled }.getOrDefault(false)
            val listener = Consumer<Boolean> { enabled ->
                crossWindowBlurEnabledFlow.value = enabled
                if (isAttached && modeFlow.value == IslandMode.EXPANDED) {
                    refreshWindowLayout(modeFlow.value)
                }
            }
            blurListener = listener
            runCatching { windowManager.addCrossWindowBlurEnabledListener(serviceContext.mainExecutor, listener) }
        }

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
                val fromPeek by openScreenshots.collectAsState()
                val hasMedia by mediaPermissionFlow.collectAsState()
                val keyboardVisible by keyboardVisibleFlow.collectAsState()
                val systemDark by systemDarkFlow.collectAsState()

                IslandOverlayRoot(
                    mode = mode,
                    settings = if (fromPeek) settings.copy(defaultCategory = ImageCategory.SCREENSHOTS) else settings,
                    keyboardVisible = keyboardVisible,
                    systemDark = systemDark,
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
                    onCyclePanelMode = ::cyclePanelMode,
                    onHideTemporarily = {
                        HapticHelper.tick(serviceContext, settingsFlow.value.enableHaptics)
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
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        runCatching {
            windowManager.addView(containerView, params)
            lifecycleOwner = owner
            rootView = containerView
            composeView = compose
            layoutParams = params
            isAttached = true
            ViewCompat.requestApplyInsets(containerView)
            applyEffectiveVisibility()
            container.overlayStatusMessage.value = null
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                blurListener?.let { listener ->
                    runCatching { windowManager.removeCrossWindowBlurEnabledListener(listener) }
                }
                blurListener = null
            }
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blurListener?.let { listener ->
                runCatching { windowManager.removeCrossWindowBlurEnabledListener(listener) }
            }
            blurListener = null
        }
        val view = rootView
        if (isAttached && view != null) {
            runCatching { windowManager.removeViewImmediate(view) }
        }
        isAttached = false
        bottomInset = 0
        keyboardVisibleFlow.value = false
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

    fun onConfigurationChanged(newConfig: Configuration) {
        systemDarkFlow.value = isNightMode(newConfig)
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
        bannerDismissJob?.cancel()
        bannerFlow.value = null
        peekScreenshotFlow.value = item
        modeFlow.value = IslandMode.PEEK_NEW_SCREENSHOT
        refreshWindowLayout(IslandMode.PEEK_NEW_SCREENSHOT)
        HapticHelper.tick(serviceContext, settings.enableHaptics)

        peekDismissJob?.cancel()
        peekDismissJob = scope.launch {
            delay(settings.peekDurationMs.toLong())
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

    private fun cyclePanelMode() {
        val current = settingsFlow.value
        val next = nextPanelMode(current.panelMode)
        HapticHelper.tick(serviceContext, current.enableHaptics)
        settingsFlow.value = current.copy(panelMode = next)
        if (isAttached && modeFlow.value != IslandMode.HIDDEN) {
            refreshWindowLayout(modeFlow.value)
        }
        scope.launch { container.settingsRepository.setPanelMode(next) }
    }

    private fun handleCapsuleTap() {
        val settings = settingsFlow.value
        HapticHelper.tick(serviceContext, settings.enableHaptics)
        mediaPermissionFlow.value =
            PermissionHelper.getMediaAccessLevel(serviceContext) != MediaAccessLevel.DENIED
        container.mediaRepository.refresh()
        openScreenshots.value = modeFlow.value == IslandMode.PEEK_NEW_SCREENSHOT
        peekDismissJob?.cancel()
        peekScreenshotFlow.value = null

        if (settings.overlayDragMode == OverlayDragMode.TRANSPARENT_ACTIVITY_BRIDGE) {
            val intent = Intent(serviceContext, DragBridgeActivity::class.java)
                .putExtra("fromPeek", openScreenshots.value)
                .putExtra("anchorY", layoutParams?.y ?: 0)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            collapse()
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
            currentDragItems = emptyList()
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
            private val slop = ViewConfiguration.get(uiContext).scaledTouchSlop
            private var downX = 0f
            private var downY = 0f
            private var originX = 0
            private var originY = 0
            private var moving = false
            private var tracking = false

            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                val mode = modeFlow.value
                val params = this@IslandOverlayController.layoutParams
                if (params != null && (mode == IslandMode.COLLAPSED || mode == IslandMode.PEEK_NEW_SCREENSHOT)) {
                    when (ev.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            downX = ev.rawX
                            downY = ev.rawY
                            originX = params.x
                            originY = params.y
                            tracking = true
                            moving = false
                        }
                        MotionEvent.ACTION_MOVE -> if (tracking) {
                            val dx = ev.rawX - downX
                            val dy = ev.rawY - downY
                            if (!moving && dx * dx + dy * dy > slop * slop) {
                                moving = true
                                val cancel = MotionEvent.obtain(ev)
                                cancel.action = MotionEvent.ACTION_CANCEL
                                super.dispatchTouchEvent(cancel)
                                cancel.recycle()
                                peekDismissJob?.cancel()
                                bannerDismissJob?.cancel()
                            }
                            if (moving) {
                                val area = screenBounds()
                                val edge = ((area.width() - width) / 2).coerceAtLeast(0)
                                val top = minOf(computeStatusBarHeightPx(), originY)
                                params.x = (originX + dx.roundToInt()).coerceIn(-edge, edge)
                                params.y = (originY + dy.roundToInt())
                                    .coerceIn(top, maxOf(top, area.height() - height - bottomInset))
                                windowManager.updateViewLayout(this, params)
                                return true
                            }
                        }
                        MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP -> {
                            tracking = false
                            if (moving) {
                                moving = false
                                val density = resources.displayMetrics.density
                                val x = params.x / density
                                val y = (params.y - anchorBase(settingsFlow.value, density)) / density
                                if (ev.actionMasked == MotionEvent.ACTION_UP) {
                                    settingsFlow.value = settingsFlow.value.copy(offsetXdp = x, offsetYdp = y)
                                    scope.launch { container.settingsRepository.updateGeometry(x, y) }
                                }
                                modeFlow.value = IslandMode.COLLAPSED
                                peekScreenshotFlow.value = null
                                bannerFlow.value = null
                                refreshWindowLayout(IslandMode.COLLAPSED)
                                return true
                            }
                        }
                    }
                }
                if (ev.action == MotionEvent.ACTION_OUTSIDE && modeFlow.value == IslandMode.EXPANDED) {
                    collapse()
                    return true
                }
                return super.dispatchTouchEvent(ev)
            }
        }.apply {
            ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
                // 根视图的 IME 边距相对窗口计算，随着窗口移动会发生振荡。
                val density = uiContext.resources.displayMetrics.density
                val inset = if (Build.VERSION.SDK_INT >= 30) {
                    systemBottomInset()
                } else {
                    insets.getInsets(WindowInsetsCompat.Type.navigationBars() or
                        WindowInsetsCompat.Type.ime()).bottom
                }
                val keyboard = isKeyboardVisible(density, inset, insets)
                val changed = bottomInset != inset || keyboardVisibleFlow.value != keyboard
                bottomInset = inset
                keyboardVisibleFlow.value = keyboard
                if (changed) {
                    view.post { refreshWindowLayout(modeFlow.value) }
                }
                insets
            }
            setOnDragListener { _, event ->
                when (event.action) {
                    DragEvent.ACTION_DRAG_STARTED -> modeFlow.value == IslandMode.DRAGGING || currentDragItems.isNotEmpty()
                    DragEvent.ACTION_DRAG_ENDED -> {
                        if (currentDragItems.isEmpty()) return@setOnDragListener false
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
        val current = layoutParams
        val blurChanged = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            current != null &&
            current.blurBehindRadius != updated.blurBehindRadius
        if (current != null &&
            current.x == updated.x &&
            current.y == updated.y &&
            current.width == updated.width &&
            current.height == updated.height &&
            current.flags == updated.flags &&
            current.gravity == updated.gravity &&
            !blurChanged
        ) {
            return
        }
        layoutParams = updated
        runCatching { windowManager.updateViewLayout(view, updated) }
            .onFailure { err ->
                container.overlayStatusMessage.value =
                    "悬浮窗布局更新失败: ${err.javaClass.simpleName}: ${err.message}"
            }
    }

    private fun systemBottomInset(): Int {
        if (Build.VERSION.SDK_INT < 30) return bottomInset
        val insets = windowManager.currentWindowMetrics.windowInsets
        return insets.getInsets(WindowInsets.Type.ime() or WindowInsets.Type.navigationBars()).bottom
    }

    private fun isKeyboardVisible(
        density: Float,
        inset: Int,
        insets: WindowInsetsCompat? = rootView?.let(ViewCompat::getRootWindowInsets)
    ): Boolean {
        if (Build.VERSION.SDK_INT >= 30) {
            val wmInsets = windowManager.currentWindowMetrics.windowInsets
            return wmInsets.getInsets(WindowInsets.Type.ime()).bottom > 0 ||
                inset > (100 * density).roundToInt()
        }
        val imeBottom = insets?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
        return imeBottom > 0 || inset > (100 * density).roundToInt()
    }

    private fun screenBounds(): android.graphics.Rect {
        if (Build.VERSION.SDK_INT >= 30) return windowManager.currentWindowMetrics.bounds
        val metrics = uiContext.resources.displayMetrics
        return android.graphics.Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
    }

    private fun anchorBase(s: IslandSettings, density: Float): Int =
        if (s.anchorMode == IslandAnchorMode.BELOW_STATUS_BAR) {
            computeStatusBarHeightPx() + (4 * density).roundToInt()
        } else baseCutoutYpx

    private fun buildLayoutParams(mode: IslandMode, settings: IslandSettings): WindowManager.LayoutParams {
        val density = uiContext.resources.displayMetrics.density
        val bounds = screenBounds()
        val screenWidth = bounds.width()
        val widthPx = when (mode) {
            IslandMode.EXPANDED -> (screenWidth - (8f * density).roundToInt()).coerceAtLeast(300)
            else -> WindowManager.LayoutParams.WRAP_CONTENT
        }


        val useExpandedBlur = mode == IslandMode.EXPANDED &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            crossWindowBlurEnabledFlow.value &&
            settings.capsuleStyle == IslandCapsuleStyle.FROSTED_GLASS

        val baseFlags = if (settings.anchorMode == IslandAnchorMode.INSIDE_STATUS_BAR && mode != IslandMode.EXPANDED) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        } else {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }

        val modeFlags = when (mode) {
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
                    watchOutside or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
                }
            }
            else -> {
                baseFlags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            }
        }
        val flags = if (useExpandedBlur) {
            modeFlags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        } else {
            modeFlags
        }

        val statusBarHeightPx = computeStatusBarHeightPx()
        val expanded = mode == IslandMode.EXPANDED
        bottomInset = systemBottomInset()
        val keyboard = isKeyboardVisible(density, bottomInset)
        keyboardVisibleFlow.value = keyboard
        val hitHeight = (48 * density).roundToInt()
        val anchorBottom = bounds.height() - bottomInset - (PANEL_BOTTOM_MARGIN_DP * density).roundToInt()
        val anchor = (anchorBase(settings, density) + (settings.offsetYdp * density).roundToInt())
            .coerceIn(0, maxOf(0, anchorBottom - hitHeight))
        val panel = placeExpandedPanelForScreen(
            screenHeight = bounds.height(),
            statusBarHeight = statusBarHeightPx,
            bottomInset = bottomInset,
            anchorY = anchor,
            density = density,
            mode = settings.panelMode,
            heightAdjustment = settings.heightAdjustment,
            keyboardVisible = keyboard
        )
        val yPx = if (expanded) panel.y else anchor
        val heightPx = if (expanded) panel.height else WindowManager.LayoutParams.WRAP_CONTENT
        val contentWidth = when {
            bannerFlow.value != null -> 212f
            mode == IslandMode.PEEK_NEW_SCREENSHOT -> 198f
            else -> settings.capsuleWidthDp
        }
        val maxShift = ((screenWidth - (contentWidth * density).roundToInt()) / 2).coerceAtLeast(0)

        return WindowManager.LayoutParams(
            widthPx,
            heightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            if (Build.VERSION.SDK_INT < 30) {
                @Suppress("DEPRECATION")
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            }
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = if (expanded) 0 else (settings.offsetXdp * density).roundToInt().coerceIn(-maxShift, maxShift)
            y = yPx
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                blurBehindRadius = if (useExpandedBlur) 16 else 0
            }
        }
    }

    private fun isNightMode(config: Configuration): Boolean =
        (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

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
        private const val BANNER_DURATION_MS = 3800L
        private const val DRAG_WATCHDOG_MS = 18_000L
    }
}
