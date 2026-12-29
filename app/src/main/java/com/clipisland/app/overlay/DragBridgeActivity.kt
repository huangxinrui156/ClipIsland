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
import com.clipisland.app.BuildConfig
import com.clipisland.app.data.model.ImageCategory
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.clipisland.app.ClipIslandApp
import com.clipisland.app.core.DragHelper
import com.clipisland.app.core.HapticHelper
import com.clipisland.app.core.MediaAccessLevel
import com.clipisland.app.core.PermissionHelper
import com.clipisland.app.data.model.DragDiagnosticRecord
import com.clipisland.app.data.model.ImageItem
import com.clipisland.app.data.model.IslandSettings
import com.clipisland.app.data.model.OverlayDragMode
import com.clipisland.app.overlay.ui.ExpandedIslandPanel
import com.clipisland.app.overlay.ui.resolveIsDark
import com.clipisland.app.ui.MainActivity
import com.clipisland.app.ui.PreviewActivity
import kotlinx.coroutines.launch

/**
 * 透明无动画桥接 Activity：
 * 当某些定制 ROM（如特定版本 ColorOS）阻止 `TYPE_APPLICATION_OVERLAY` 发起全局跨应用拖放时，
 * 切换至“透明 Activity 桥接”模式，由真实 Activity 窗口承载面板并调用 `startDragAndDrop`。
 * 拖动开始瞬间立即将窗口置为 `FLAG_NOT_TOUCHABLE` 并隐藏面板，松手后静默退出。
 */
class DragBridgeActivity : ComponentActivity() {

    private var dragging by mutableStateOf(false)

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
                            .systemBarsPadding().imePadding().padding(vertical = 8.dp),
                        contentAlignment = if (BuildConfig.BOTTOM_PANEL) Alignment.BottomCenter else Alignment.TopCenter
                    ) {
                        val density = LocalDensity.current
                        val position = with(density) {
                            placePanel(0, maxHeight.roundToPx(),
                                intent.getIntExtra("anchorY", 0) - WindowInsets.statusBars.getTop(this),
                                48.dp.roundToPx(),
                                ((if (BuildConfig.BOTTOM_PANEL) 416 else 470) + settings.heightAdjustment).dp.roundToPx(),
                                4.dp.roundToPx(), BuildConfig.BOTTOM_PANEL)
                        }
                        Box(
                            modifier = Modifier
                                .offset(y = if (BuildConfig.BOTTOM_PANEL) 0.dp else with(density) { position.y.toDp() })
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
                                onHideTemporarily = {
                                    lifecycleScope.launch {
                                        container.settingsRepository.setTemporarilyHidden(true)
                                    }
                                    finishSilently()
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
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            window.setLayout(1, 1)
            moveTaskToBack(true)
        } else {
            HapticHelper.softError(this, settings.enableHaptics)
            finishSilently()
        }
    }

    private fun finishSilently() {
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
