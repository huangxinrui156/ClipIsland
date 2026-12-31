package com.clipisland.app.data.model

import android.net.Uri

data class ImageItem(
    val id: Long,
    val mediaStoreUri: Uri,
    val displayName: String,
    val mimeType: String,
    val relativePath: String,
    val bucketId: Long,
    val bucketName: String,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val isScreenshot: Boolean
)

data class AlbumSummary(
    val bucketId: Long,
    val name: String,
    val coverUri: Uri,
    val count: Int,
    val latestAddedSec: Long
)

enum class ImageCategory(val label: String) {
    RECENT("最近"),
    SCREENSHOTS("截图"),
    ALBUMS("相册"),
    FAVORITES("收藏")
}

enum class DragUriMode(val title: String, val subtitle: String) {
    PROXY_PROVIDER(
        "零拷贝代理 Provider",
        "推荐：通过 ClipIsland 只读代理传递，不复制原图，兼容授权更稳定"
    ),
    DIRECT_MEDIASTORE(
        "直传 MediaStore URI",
        "备选：直接将系统相册 URI 交给目标应用（用于对比测试）"
    )
}

enum class OverlayDragMode(val title: String, val subtitle: String) {
    NON_FOCUSABLE_OVERLAY(
        "无焦点悬浮窗（推荐）",
        "不抢占输入法焦点，不影响微信输入法使用"
    ),
    FOCUSABLE_ON_EXPAND(
        "展开时获焦悬浮窗",
        "部分系统需焦点窗口才能向外部发起全局拖放"
    ),
    TRANSPARENT_ACTIVITY_BRIDGE(
        "透明 Activity 桥接",
        "若 ColorOS 17 拦截悬浮窗拖放，改由无动画透明窗口发起"
    )
}

enum class AppThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    DARK("深色"),
    LIGHT("浅色")
}

enum class IslandAnchorMode(val title: String, val subtitle: String) {
    BELOW_STATUS_BAR(
        "状态栏正下方（推荐）",
        "完全避开时间/VPN/电量图标，便于点击和移动"
    ),
    INSIDE_STATUS_BAR(
        "挖孔内叠放（实验）",
        "贴合摄像头挖孔，但部分系统状态栏会拦截点击或重叠图标"
    )
}

enum class PanelMode(val label: String) {
    BOTTOM("单手"),
    FOLLOW("随行"),
    TOP("顶部")
}

enum class IslandCapsuleStyle(val label: String, val subtitle: String) {
    FROSTED_GLASS(
        "磨砂玻璃",
        "半透明毛玻璃质感，自然融入桌面壁纸"
    ),
    WALLPAPER_DYNAMIC(
        "壁纸取色",
        "自动提取桌面壁纸色调，柔和贴合系统风格"
    ),
    CLASSIC_DARK(
        "经典深色",
        "高对比度深色胶囊，醒目百搭"
    )
}

enum class IslandCapsuleTone(val label: String) {
    FOLLOW_THEME("跟随主题"),
    LIGHT("浅色磨砂"),
    DARK("深色磨砂")
}

data class IslandSettings(
    val islandEnabled: Boolean = false,
    val temporarilyHidden: Boolean = false,
    val offsetXdp: Float = 0f,
    val offsetYdp: Float = 0f,
    val capsuleWidthDp: Float = 86f,
    val capsuleHeightDp: Float = 36f,
    val islandAlpha: Float = 0.82f,
    val capsuleStyle: IslandCapsuleStyle = IslandCapsuleStyle.FROSTED_GLASS,
    val capsuleTone: IslandCapsuleTone = IslandCapsuleTone.FOLLOW_THEME,
    val anchorMode: IslandAnchorMode = IslandAnchorMode.BELOW_STATUS_BAR,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val enableAnimations: Boolean = true,
    val enableHaptics: Boolean = true,
    val autoCopyScreenshot: Boolean = true,
    val privatePreview: Boolean = false,
    val enableScreenshotPeek: Boolean = true,
    val columns: Int = 4,
    val heightAdjustment: Int = 0,
    val peekDurationMs: Int = 2800,
    val defaultCategory: ImageCategory = ImageCategory.SCREENSHOTS,
    val autoHideInLandscape: Boolean = true,
    val autoStartOnBoot: Boolean = false,
    val hideFromRecents: Boolean = false,
    val excludedPackages: Set<String> = emptySet(),
    val favoriteIds: Set<Long> = emptySet(),
    val dragUriMode: DragUriMode = DragUriMode.PROXY_PROVIDER,
    val overlayDragMode: OverlayDragMode = OverlayDragMode.NON_FOCUSABLE_OVERLAY,
    val panelMode: PanelMode = PanelMode.BOTTOM
)

data class DragDiagnosticRecord(
    val timestampMs: Long,
    val itemCount: Int,
    val uriMode: DragUriMode,
    val windowMode: OverlayDragMode,
    val startSucceeded: Boolean,
    val dropAccepted: Boolean?,
    val sampleUri: String,
    val note: String
)

data class LaunchableAppInfo(
    val packageName: String,
    val label: String
)
