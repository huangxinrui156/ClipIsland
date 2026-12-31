package com.clipisland.app.overlay

import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import com.clipisland.app.data.model.ImageCategory
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.clipisland.app.ClipIslandApp
import com.clipisland.app.core.DragHelper
import com.clipisland.app.core.HapticHelper
import com.clipisland.app.core.MediaAccessLevel
import com.clipisland.app.core.PermissionHelper
import com.clipisland.app.data.model.DragDiagnosticRecord
import com.clipisland.app.data.model.ImageItem
import com.clipisland.app.data.model.IslandCapsuleStyle
import com.clipisland.app.data.model.IslandSettings
import com.clipisland.app.data.model.OverlayDragMode
import com.clipisland.app.overlay.ui.ExpandedIslandPanel
import com.clipisland.app.overlay.ui.rememberWallpaperTintColors
import com.clipisland.app.overlay.ui.resolveIsDark
import com.clipisland.app.ui.MainActivity
import com.clipisland.app.ui.PreviewActivity
import java.util.function.Consumer
import kotlinx.coroutines.launch

/**
 * 透明无动画桥接 Activity：
 * 当某些定制 ROM（如特定版本 ColorOS）阻止 `TYPE_APPLICATION_OVERLAY` 发起全局跨应用拖放时，
 * 切换至“透明 Activity 桥接”模式，由真实 Activity 窗口承载面板并调用 `startDragAndDrop`。
 * 拖动开始瞬间立即将窗口置为 `FLAG_NOT_TOUCHABLE` 并隐藏面板，松手后静默退出。
 */
class DragBridgeActivity : ComponentActivity() {

    private var dragging by mutableStateOf(false)
    private var closing by mutableStateOf(false)
    private var crossWindowBlurEnabled by mutableStateOf(false)
    private var blurListener: Consumer<Boolean>? = null
    private var hidingInProgress = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        disableTransitions()

        window.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setGravity(Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            )
            addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            crossWindowBlurEnabled = runCatching { windowManager.isCrossWindowBlurEnabled }.getOrDefault(false)
            val listener = Consumer<Boolean> { enabled ->
                crossWindowBlurEnabled = enabled
            }
            blurListener = listener
            runCatching { windowManager.addCrossWindowBlurEnabledListener(mainExecutor, listener) }
        }

        val app = application as ClipIslandApp
        val container = app.container
        container.mediaRepository.refresh()

        window.decorView.setOnDragListener { _, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENDED -> {
                    val accepted = event.result
                    container.diagnosticsStore.updateLatestDropResult(
                        accepted = accepted,
                        note = if (accepted) {
                            "[Bridge] 目标应用已接收图片 (result=true)"
                        } else {
                            "[Bridge] 未放下或目标应用拒绝接收 (result=false)"
                        }
                    )
                    finishSilently()
                    true
                }
                else -> false
            }
        }

        setContent {
            val settings by container.settingsRepository.settingsFlow.collectAsState(
                initial = IslandSettings()
            )
            val recent by container.mediaRepository.recentImages.collectAsState()
            val screenshots by container.mediaRepository.screenshotImages.collectAsState()
            val albums by container.mediaRepository.albums.collectAsState()
            val hasMedia = PermissionHelper.getMediaAccessLevel(this) != MediaAccessLevel.DENIED
            val isDark = resolveIsDark(settings.themeMode)
            val wallpaperTint = rememberWallpaperTintColors(isDark)
            val shouldBlur = !dragging &&
                !closing &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                crossWindowBlurEnabled &&
                settings.capsuleStyle == IslandCapsuleStyle.FROSTED_GLASS
            LaunchedEffect(shouldBlur) {
                applyWindowBlur(shouldBlur)
            }
            val density = LocalDensity.current
            val systemAndImeInsets = WindowInsets.systemBars.union(WindowInsets.ime)
            val topInsetPx = systemAndImeInsets.getTop(density)
            val keyboardVisible = WindowInsets.ime.getBottom(density) > 0
            val topMarginDp = PANEL_TOP_MARGIN_DP.dp
            val bottomMarginDp = panelBottomMarginDp(keyboardVisible).dp

            MaterialTheme {
                if (!dragging) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Transparent)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = ::finishSilently
                            )
                            .windowInsetsPadding(systemAndImeInsets)
                            .padding(top = topMarginDp, bottom = bottomMarginDp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val position = with(density) {
                            placePanel(
                                top = 0,
                                bottom = maxHeight.roundToPx(),
                                anchorY = intent.getIntExtra("anchorY", 0) - topInsetPx - topMarginDp.roundToPx(),
                                anchorHeight = 48.dp.roundToPx(),
                                preferredHeight = preferredPanelHeightDp(
                                    mode = settings.panelMode,
                                    heightAdjustment = settings.heightAdjustment,
                                    keyboardVisible = keyboardVisible
                                ).dp.roundToPx(),
                                gap = PANEL_GAP_DP.dp.roundToPx(),
                                mode = settings.panelMode
                            )
                        }
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(0, position.y) }
                                .height(with(density) { position.height.toDp() })
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                )
                        ) {
                            ExpandedIslandPanel(
                                settings = if (intent.getBooleanExtra("fromPeek", false))
                                    settings.copy(defaultCategory = ImageCategory.SCREENSHOTS) else settings,
                                isDark = isDark,
                                wallpaperTint = wallpaperTint,
                                keyboardVisible = keyboardVisible,
                                recentImages = recent,
                                screenshotImages = screenshots,
                                albums = albums,
                                hasMediaPermission = hasMedia,
                                loadAlbumImages = { id -> container.mediaRepository.getImagesInAlbum(id) },
                                preloadThumbnail = { item ->
                                    container.dragThumbnailCache.preload(item.id, item.mediaStoreUri)
                                },
                                getCachedThumbnail = { id -> container.dragThumbnailCache.getCached(id) },
                                onCollapse = ::finishSilently,
                                onCyclePanelMode = {
                                    val next = nextPanelMode(settings.panelMode)
                                    HapticHelper.tick(this@DragBridgeActivity, settings.enableHaptics)
                                    lifecycleScope.launch {
                                        container.settingsRepository.setPanelMode(next)
                                    }
                                },
                                onHideTemporarily = {
                                    if (!hidingInProgress && !closing) {
                                        hidingInProgress = true
                                        HapticHelper.tick(this@DragBridgeActivity, settings.enableHaptics)
                                        lifecycleScope.launch {
                                            try {
                                                container.settingsRepository.setTemporarilyHidden(true)
                                            } finally {
                                                finishSilently()
                                            }
                                        }
                                    }
                                },
                                onStartDrag = { view, items, thumb ->
                                    startBridgeDrag(container, settings, view, items, thumb)
                                },
                                onToggleFavorite = { id ->
                                    HapticHelper.tick(this@DragBridgeActivity, settings.enableHaptics)
                                    lifecycleScope.launch {
                                        container.settingsRepository.toggleFavorite(id)
                                    }
                                },
                                onAddFavorites = { ids ->
                                    HapticHelper.confirm(this@DragBridgeActivity, settings.enableHaptics)
                                    lifecycleScope.launch {
                                        container.settingsRepository.addFavorites(ids)
                                    }
                                },
                                onOpenPreview = { item ->
                                    startActivity(PreviewActivity.createIntent(this@DragBridgeActivity, item.id, item.mediaStoreUri))
                                    finishSilently()
                                },
                                onCopyImages = { items ->
                                    DragHelper.copyImagesToClipboard(this@DragBridgeActivity, items, settings.dragUriMode)
                                    finishSilently()
                                },
                                onShareImages = { items ->
                                    DragHelper.shareImages(this@DragBridgeActivity, items, settings.dragUriMode)
                                    finishSilently()
                                },
                                onOpenMainApp = {
                                    startActivity(
                                        Intent(this@DragBridgeActivity, MainActivity::class.java)
                                            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                    )
                                    finishSilently()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun startBridgeDrag(
        container: com.clipisland.app.AppContainer,
        settings: IslandSettings,
        view: View,
        items: List<ImageItem>,
        thumb: Bitmap?
    ) {
        val result = DragHelper.startGlobalImageDrag(view, items, thumb, settings.dragUriMode)
        container.diagnosticsStore.add(
            DragDiagnosticRecord(
                timestampMs = System.currentTimeMillis(),
                itemCount = items.size,
                uriMode = settings.dragUriMode,
                windowMode = OverlayDragMode.TRANSPARENT_ACTIVITY_BRIDGE,
                startSucceeded = result.started,
                dropAccepted = if (result.started) null else false,
                sampleUri = result.sampleUri,
                note = result.errorMessage ?: "[Bridge] 已发起全局拖放"
            )
        )
        if (result.started) {
            HapticHelper.dragStart(this, settings.enableHaptics)
            dragging = true
            applyWindowBlur(false)
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            window.setLayout(1, 1)
            moveTaskToBack(true)
        } else {
            HapticHelper.softError(this, settings.enableHaptics)
            finishSilently()
        }
    }

    override fun onDestroy() {
        closing = true
        applyWindowBlur(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blurListener?.let { listener ->
                runCatching { windowManager.removeCrossWindowBlurEnabledListener(listener) }
            }
            blurListener = null
        }
        super.onDestroy()
    }

    private fun applyWindowBlur(enabled: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val targetRadius = if (enabled) 16 else 0
        val current = window.attributes
        val hasFlag = (current.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0
        if (hasFlag == enabled && current.blurBehindRadius == targetRadius) return
        val updated = WindowManager.LayoutParams().apply {
            copyFrom(current)
            flags = if (enabled) {
                flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            } else {
                flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            }
            blurBehindRadius = targetRadius
        }
        runCatching { window.attributes = updated }
    }

    private fun finishSilently() {
        closing = true
        applyWindowBlur(false)
        finish()
        disableTransitions()
    }

    private fun disableTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
