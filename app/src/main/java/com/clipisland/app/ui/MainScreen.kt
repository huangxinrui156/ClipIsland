package com.clipisland.app.ui

import android.app.Activity
import com.clipisland.app.BuildConfig
import com.clipisland.app.R
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.DragEvent
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.clipisland.app.AppContainer
import com.clipisland.app.core.CrashGuard
import com.clipisland.app.core.MediaAccessLevel
import com.clipisland.app.core.PermissionHelper
import com.clipisland.app.core.PermissionSnapshot
import com.clipisland.app.core.RecentsHelper
import com.clipisland.app.data.model.AppThemeMode
import com.clipisland.app.data.model.DragDiagnosticRecord
import com.clipisland.app.data.model.DragUriMode
import com.clipisland.app.data.model.ImageCategory
import com.clipisland.app.data.model.IslandAnchorMode
import com.clipisland.app.data.model.IslandCapsuleStyle
import com.clipisland.app.data.model.IslandCapsuleTone
import com.clipisland.app.data.model.IslandSettings
import com.clipisland.app.data.model.LaunchableAppInfo
import com.clipisland.app.data.model.OverlayDragMode
import com.clipisland.app.data.model.PanelMode
import com.clipisland.app.overlay.ClipIslandService
import com.clipisland.app.overlay.IslandMode
import com.clipisland.app.overlay.ui.IslandCollapsedCapsule
import com.clipisland.app.overlay.ui.buildCapsuleVisualPalette
import com.clipisland.app.overlay.ui.rememberWallpaperTintColors
import com.clipisland.app.overlay.ui.resolveCapsuleIsDark
import com.clipisland.app.overlay.ui.resolveIsDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("首页", Icons.Rounded.Home),
    SETTINGS("外观与设置", Icons.Rounded.Tune),
    DIAGNOSTICS("兼容与诊断", Icons.Rounded.BugReport)
}

@Composable
fun MainScreen(
    container: AppContainer,
    settings: IslandSettings,
    permissions: PermissionSnapshot,
    isServiceRunning: Boolean,
    onRequestMediaPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRefreshStatus: () -> Unit
) {
    var activeTab by remember { mutableStateOf(MainTab.HOME) }
    val diagnostics by container.diagnosticsStore.records.collectAsState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                MainTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, fontSize = 11.5.sp) }
                    )
                }
            }
        }
    ) { innerPadding ->
        when (activeTab) {
            MainTab.HOME -> HomeTab(
                modifier = Modifier.padding(innerPadding),
                container = container,
                settings = settings,
                permissions = permissions,
                isServiceRunning = isServiceRunning,
                onRequestMediaPermission = onRequestMediaPermission,
                onRequestNotificationPermission = onRequestNotificationPermission,
                onRefreshStatus = onRefreshStatus
            )
            MainTab.SETTINGS -> SettingsTab(
                modifier = Modifier.padding(innerPadding),
                container = container,
                settings = settings,
                permissions = permissions
            )
            MainTab.DIAGNOSTICS -> DiagnosticsTab(
                modifier = Modifier.padding(innerPadding),
                container = container,
                settings = settings,
                diagnostics = diagnostics
            )
        }
    }
}

@Composable
private fun HomeTab(
    modifier: Modifier,
    container: AppContainer,
    settings: IslandSettings,
    permissions: PermissionSnapshot,
    isServiceRunning: Boolean,
    onRequestMediaPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRefreshStatus: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val islandActive = isServiceRunning && settings.islandEnabled
    val backgroundCopyOnly = isServiceRunning && !settings.islandEnabled && settings.autoCopyScreenshot
    val overlayStatus by container.overlayStatusMessage.collectAsState()
    var lastCrash by remember { mutableStateOf(CrashGuard.readLastCrash(context)) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = context.getString(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                val panelModeSummary = when (settings.panelMode) {
                    PanelMode.BOTTOM -> "面板靠下展开"
                    PanelMode.FOLLOW -> "面板跟随胶囊展开"
                    PanelMode.TOP -> "面板靠上展开"
                }
                Text(
                    text = "当前：${settings.panelMode.label}模式（$panelModeSummary） · v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (lastCrash != null) {
            item {
                val crashText = lastCrash.orEmpty()
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF2D161A),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = Color(0xFFFCA5A5),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "检测到上次异常崩溃（已自动保护避免闪退循环）",
                                color = Color(0xFFFECACA),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = crashText.take(600),
                            color = Color(0xFFFEE2E2),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            maxLines = 8,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("ClipIsland Crash", crashText))
                                    Toast.makeText(context, "已复制崩溃堆栈", Toast.LENGTH_SHORT).show()
                                },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("复制堆栈", fontSize = 12.sp, color = Color(0xFFFECACA))
                            }
                            TextButton(
                                onClick = {
                                    CrashGuard.clearLastCrash(context)
                                    lastCrash = null
                                }
                            ) {
                                Text("清除提示", fontSize = 12.sp, color = Color(0xFFFCA5A5))
                            }
                        }
                    }
                }
            }
        }

        // Hero Toggle Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (islandActive || backgroundCopyOnly) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Layers,
                                    contentDescription = null,
                                    tint = if (islandActive || backgroundCopyOnly) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column {
                                Text(
                                    text = when {
                                        islandActive && settings.temporarilyHidden -> "灵动岛已临时隐藏"
                                        islandActive -> "灵动岛已开启"
                                        backgroundCopyOnly -> "后台自动复制运行中"
                                        else -> "灵动岛未开启"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = when {
                                        backgroundCopyOnly -> "灵动岛已关闭，新截图仍会自动复制到剪贴板"
                                        islandActive && settings.temporarilyHidden ->
                                            if (settings.autoCopyScreenshot) "后台自动复制仍运行中 · 点按钮随时恢复" else "拖动胶囊换位置 · 轻点选图 · 长按拖放"
                                        islandActive -> "拖动胶囊换位置 · 轻点选图 · 长按拖放"
                                        else -> "先完成下方必要权限授权，再点击下方按钮"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!overlayStatus.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = overlayStatus.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (overlayStatus.orEmpty().contains("失败") || overlayStatus.orEmpty().contains("崩溃") || overlayStatus.orEmpty().contains("缺少")) {
                                            Color(0xFFF59E0B)
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (islandActive) {
                                    scope.launch {
                                        container.settingsRepository.setIslandEnabled(false)
                                        container.settingsRepository.setTemporarilyHidden(false)
                                    }
                                    if (!settings.autoCopyScreenshot) {
                                        ClipIslandService.stop(context)
                                    }
                                } else {
                                    if (!permissions.canDrawOverlays) {
                                        Toast.makeText(context, "请先授予悬浮窗权限", Toast.LENGTH_SHORT).show()
                                        PermissionHelper.openOverlaySettings(context)
                                        return@Button
                                    }
                                    scope.launch {
                                        container.settingsRepository.setIslandEnabled(true)
                                        container.settingsRepository.setTemporarilyHidden(false)
                                        ClipIslandService.start(context)
                                        onRefreshStatus()
                                    }
                                }
                                onRefreshStatus()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(if (islandActive) "关闭灵动岛" else "开启灵动岛")
                        }

                        if (islandActive) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        container.settingsRepository.setTemporarilyHidden(!settings.temporarilyHidden)
                                    }
                                },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(if (settings.temporarilyHidden) "恢复显示" else "临时隐藏")
                            }
                        } else if (backgroundCopyOnly) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        container.settingsRepository.setAutoCopy(false)
                                    }
                                    ClipIslandService.stop(context)
                                    onRefreshStatus()
                                },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("停止后台")
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionCard(title = "截图与剪贴板") {
                SwitchRow(
                    title = "自动复制最新截图",
                    subtitle = "隐藏或关闭灵动岛时仍可在后台自动复制最新截图，会覆盖系统剪贴板；进入排除应用时暂停，需要完整照片权限。",
                    checked = settings.autoCopyScreenshot,
                    onCheckedChange = { enabled ->
                        scope.launch {
                            container.settingsRepository.setAutoCopy(enabled)
                            if (enabled && !isServiceRunning) {
                                runCatching { ClipIslandService.start(context) }
                            }
                            onRefreshStatus()
                        }
                    }
                )
                HorizontalDividerSoft()
                SwitchRow(
                    title = "隐藏截图缩略图",
                    subtitle = "胶囊只显示文字提示，不影响自动复制",
                    checked = settings.privatePreview,
                    onCheckedChange = { scope.launch { container.settingsRepository.setPrivatePreview(it) } }
                )
            }
        }

        // Permission Readiness Checklist
        item {
            SectionCard(title = "权限与后台运行") {
                PermissionRow(
                    title = "显示在其他应用上层（悬浮窗）",
                    subtitle = "必需：用于渲染灵动岛悬浮胶囊",
                    granted = permissions.canDrawOverlays,
                    warning = false,
                    actionLabel = "去开启",
                    onClick = { PermissionHelper.openOverlaySettings(context) }
                )
                HorizontalDividerSoft()
                PermissionRow(
                    title = "照片访问权限",
                    subtitle = when (permissions.mediaAccess) {
                        MediaAccessLevel.FULL -> "已授予完整权限，可自动捕获新截图"
                        MediaAccessLevel.PARTIAL_ONLY -> "可重新选择照片。自动复制新截图需允许访问全部照片。"
                        MediaAccessLevel.DENIED -> "必需：用于读取最近图片、截图与相册分类"
                    },
                    granted = permissions.mediaAccess == MediaAccessLevel.FULL,
                    warning = permissions.mediaAccess == MediaAccessLevel.PARTIAL_ONLY,
                    actionLabel = if (permissions.mediaAccess == MediaAccessLevel.PARTIAL_ONLY) "重新选择" else "授权",
                    onClick = onRequestMediaPermission
                )
                HorizontalDividerSoft()
                PermissionRow(
                    title = "通知权限（静默前台服务）",
                    subtitle = "建议：用于在状态栏一键恢复临时隐藏的灵动岛",
                    granted = permissions.notificationsGranted,
                    warning = false,
                    actionLabel = "开启",
                    onClick = {
                        if (permissions.notificationsGranted) {
                            PermissionHelper.openNotificationSettings(context)
                        } else {
                            onRequestNotificationPermission()
                        }
                    }
                )
                HorizontalDividerSoft()
                PermissionRow(
                    title = "忽略电池优化（后台保活）",
                    subtitle = "ColorOS 建议：避免切换应用后悬浮服务被系统冻结",
                    granted = permissions.ignoringBatteryOptimizations,
                    warning = false,
                    actionLabel = "去设置",
                    onClick = { PermissionHelper.openBatteryOptimizationSettings(context) }
                )
                HorizontalDividerSoft()
                PermissionRow(
                    title = "允许自启动与后台运行（防杀后台）",
                    subtitle = "ColorOS / 澎湃 OS 建议开启「允许自启动」「允许完全后台行为」并在多任务页锁定卡片",
                    granted = false,
                    warning = false,
                    actionLabel = "去设置",
                    onClick = { PermissionHelper.openOemAutoStartSettings(context) }
                )
                HorizontalDividerSoft()
                PermissionRow(
                    title = "使用情况访问权限（可选）",
                    subtitle = "仅当需要“在指定游戏/视频应用中自动隐藏”时开启",
                    granted = permissions.usageStatsGranted,
                    warning = false,
                    actionLabel = "去授权",
                    onClick = { PermissionHelper.openUsageAccessSettings(context) }
                )
            }
        }

        // Quick workflow guide
        item {
            SectionCard(title = "标准使用流程") {
                Text(
                    text = "轻点胶囊展开，直接拖动胶囊可换位置。\n" +
                        "按顺序选图，点蓝色按钮复制，长按可拖放。点下方缩略图可移除已选图片。\n" +
                        "自动复制只写入系统剪贴板，发送需在输入法中确认。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
private fun DropTestPadCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var droppedUris by remember { mutableStateOf<List<android.graphics.Bitmap>>(emptyList()) }
    var dropStatus by remember { mutableStateOf("开启灵动岛后，展开并按住任意图片拖到此虚线框内，验证 URI 零拷贝读取是否正常。") }
    var isHovering by remember { mutableStateOf(false) }

    SectionCard(title = "本机拖放验证靶区") {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (isHovering) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
                .border(
                    width = 1.5.dp,
                    color = if (isHovering) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        val placeholder = TextView(ctx).apply {
                            text = ""
                            gravity = Gravity.CENTER
                        }
                        addView(placeholder)
                        setOnDragListener { _, event ->
                            when (event.action) {
                                DragEvent.ACTION_DRAG_STARTED -> {
                                    isHovering = false
                                    true
                                }
                                DragEvent.ACTION_DRAG_ENTERED -> {
                                    isHovering = true
                                    true
                                }
                                DragEvent.ACTION_DRAG_EXITED -> {
                                    isHovering = false
                                    true
                                }
                                DragEvent.ACTION_DROP -> {
                                    isHovering = false
                                    val activity = ctx as? Activity
                                    val perm = activity?.requestDragAndDropPermissions(event)
                                    val uris = mutableListOf<Uri>()
                                    val clip = event.clipData
                                    if (clip != null) {
                                        for (i in 0 until clip.itemCount) {
                                            clip.getItemAt(i).uri?.let { uris.add(it) }
                                        }
                                    }
                                    val images = uris.filter { it.scheme == "content" }
                                    droppedUris = emptyList()
                                    dropStatus = if (images.isEmpty()) "未收到有效图片" else "正在检查读取权限…"
                                    scope.launch {
                                        try {
                                            val previews = mutableListOf<android.graphics.Bitmap>()
                                            val count = withContext(Dispatchers.IO) {
                                                images.count { uri ->
                                                    runCatching {
                                                        val resolver = ctx.contentResolver
                                                        val ok = resolver.getType(uri)?.startsWith("image/") == true &&
                                                            (resolver.openInputStream(uri)?.use { it.read() } ?: -1) >= 0
                                                        if (ok && previews.size < 4) {
                                                            runCatching {
                                                                previews.add(resolver.loadThumbnail(uri, android.util.Size(180, 180), null))
                                                            }
                                                        }
                                                        ok
                                                    }.getOrDefault(false)
                                                }
                                            }
                                            droppedUris = previews
                                            dropStatus = when {
                                                images.isEmpty() -> "未收到有效图片"
                                                count == 0 -> "读取失败，共 " + uris.size + " 项"
                                                count < uris.size -> "部分可读，成功 " + count + " / " + uris.size
                                                else -> "全部可读，共 " + count + " 张"
                                            }
                                        } finally {
                                            perm?.release()
                                        }
                                    }
                                    images.isNotEmpty()
                                }
                                DragEvent.ACTION_DRAG_ENDED -> {
                                    isHovering = false
                                    true
                                }
                                else -> false
                            }
                        }
                    }
                }
            )

            if (droppedUris.isEmpty()) {
                Text(
                    text = "把灵动岛里的图片拖放到这里",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(12.dp)
                ) {
                    droppedUris.take(4).forEach { uri ->
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(uri)
                                .crossfade(true)
                                .build(),
                            contentDescription = "已拖入图片",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                        )
                    }
                    if (droppedUris.size > 4) {
                        Text(
                            text = "+${droppedUris.size - 4}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = dropStatus,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsTab(
    modifier: Modifier,
    container: AppContainer,
    settings: IslandSettings,
    permissions: PermissionSnapshot
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var showAppPicker by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "外观与个性化",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            SectionCard(title = "灵动岛胶囊风格") {
                var previewAlpha by remember(settings.islandAlpha) { mutableStateOf(settings.islandAlpha) }
                val previewSettings = if (previewAlpha == settings.islandAlpha) {
                    settings
                } else {
                    settings.copy(islandAlpha = previewAlpha)
                }
                val themeIsDark = resolveIsDark(previewSettings.themeMode)
                val capsuleIsDark = resolveCapsuleIsDark(
                    style = previewSettings.capsuleStyle,
                    tone = previewSettings.capsuleTone,
                    themeIsDark = themeIsDark
                )
                val wallpaperTint = rememberWallpaperTintColors(capsuleIsDark)
                val previewPalette = buildCapsuleVisualPalette(
                    settings = previewSettings,
                    themeIsDark = themeIsDark,
                    isEmphasized = false,
                    wallpaperTint = wallpaperTint
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(
                            BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                            RoundedCornerShape(18.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(modifier = Modifier.matchParentSize()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFFF7E7D4),
                                            Color(0xFFF0D5BA)
                                        )
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFF1D3557),
                                            Color(0xFF10203A)
                                        )
                                    )
                                )
                        )
                    }
                    IslandCollapsedCapsule(
                        mode = IslandMode.COLLAPSED,
                        settings = previewSettings,
                        palette = previewPalette,
                        peekScreenshot = null,
                        feedbackBanner = null,
                        useSpring = false,
                        onClick = {}
                    )
                }
                LabeledSlider(
                    label = "透明度",
                    valueText = "${(settings.islandAlpha * 100).toInt()}%",
                    value = settings.islandAlpha,
                    valueRange = 0.35f..1.0f,
                    onValueChange = { scope.launch { container.settingsRepository.updateGeometry(alpha = it) } },
                    onDraftChange = { previewAlpha = it }
                )
                Text(
                    text = "胶囊样式",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IslandCapsuleStyle.entries.forEach { style ->
                        FilterChip(
                            selected = settings.capsuleStyle == style,
                            onClick = { scope.launch { container.settingsRepository.setCapsuleStyle(style) } },
                            label = { Text(style.label, fontSize = 12.sp) }
                        )
                    }
                }
                Text(
                    text = settings.capsuleStyle.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (settings.capsuleStyle != IslandCapsuleStyle.CLASSIC_DARK) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "胶囊明暗色调",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IslandCapsuleTone.entries.forEach { tone ->
                            FilterChip(
                                selected = settings.capsuleTone == tone,
                                onClick = { scope.launch { container.settingsRepository.setCapsuleTone(tone) } },
                                label = { Text(tone.label, fontSize = 12.sp) }
                            )
                        }
                    }
                    Text(
                        text = "深色主题搭配浅色壁纸时，可选「浅色磨砂」更好融合桌面",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            SectionCard(title = "灵动岛位置与尺寸（松手保存）") {
                Text(
                    text = "停靠位置",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                IslandAnchorMode.entries.forEach { anchor ->
                    RadioRow(
                        selected = settings.anchorMode == anchor,
                        title = anchor.title,
                        subtitle = anchor.subtitle,
                        onClick = { scope.launch { container.settingsRepository.setAnchorMode(anchor) } }
                    )
                }
                HorizontalDividerSoft()
                LabeledSlider(
                    label = "水平偏移",
                    valueText = "${settings.offsetXdp.toInt()} dp",
                    value = settings.offsetXdp,
                    valueRange = -220f..220f,
                    onValueChange = { scope.launch { container.settingsRepository.updateGeometry(offsetXdp = it) } }
                )
                LabeledSlider(
                    label = "垂直偏移",
                    valueText = "${settings.offsetYdp.toInt()} dp",
                    value = settings.offsetYdp,
                    valueRange = -40f..1000f,
                    onValueChange = { scope.launch { container.settingsRepository.updateGeometry(offsetYdp = it) } }
                )
                LabeledSlider(
                    label = "胶囊宽度",
                    valueText = "${settings.capsuleWidthDp.toInt()} dp",
                    value = settings.capsuleWidthDp,
                    valueRange = 44f..160f,
                    onValueChange = { scope.launch { container.settingsRepository.updateGeometry(widthDp = it) } }
                )
                LabeledSlider(
                    label = "胶囊高度",
                    valueText = "${settings.capsuleHeightDp.toInt()} dp",
                    value = settings.capsuleHeightDp,
                    valueRange = 20f..42f,
                    onValueChange = { scope.launch { container.settingsRepository.updateGeometry(heightDp = it) } }
                )
                TextButton(
                    onClick = {
                        scope.launch {
                            container.settingsRepository.setAnchorMode(IslandAnchorMode.BELOW_STATUS_BAR)
                            container.settingsRepository.updateGeometry(
                                offsetXdp = 0f,
                                offsetYdp = 0f,
                                widthDp = 86f,
                                heightDp = 36f,
                                alpha = 0.82f
                            )
                        }
                    }
                ) {
                    Text("恢复默认（状态栏下方居中 · 不挡图标）")
                }
            }
        }

        item {
            SectionCard(title = "主题与默认分类") {
                Text(
                    text = "深色 / 浅色模式",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { scope.launch { container.settingsRepository.setThemeMode(mode) } },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "默认展开分类",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ImageCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = settings.defaultCategory == cat,
                            onClick = { scope.launch { container.settingsRepository.setDefaultCategory(cat) } },
                            label = { Text(cat.label, fontSize = 12.sp) }
                        )
                    }
                }
            }
        }

        item {
            SectionCard(title = "面板与截图提示") {
                val panelModes = listOf(PanelMode.BOTTOM, PanelMode.FOLLOW, PanelMode.TOP)
                OptionRow(
                    title = "面板位置",
                    current = settings.panelMode,
                    options = panelModes,
                    labels = panelModes.map { it.label }
                ) {
                    scope.launch { container.settingsRepository.setPanelMode(it) }
                }
                Text(
                    text = "键盘弹出时仅显示两行，预留输入框位置",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OptionRow("每行图片", settings.columns, listOf(3, 4, 5), listOf("3 张", "4 张", "5 张")) {
                    scope.launch { container.settingsRepository.setPanelOptions(columns = it) }
                }
                OptionRow("展开高度", settings.heightAdjustment, listOf(-48, 0, 48), listOf("紧凑", "标准", "加高")) {
                    scope.launch { container.settingsRepository.setPanelOptions(height = it) }
                }
                OptionRow("提示时长", settings.peekDurationMs, listOf(1500, 2800, 5000), listOf("1.5 秒", "2.8 秒", "5 秒")) {
                    scope.launch { container.settingsRepository.setPanelOptions(peekMs = it) }
                }
            }
        }
        item {
            SectionCard(title = "动画、触觉与行为") {
                SwitchRow(
                    title = "弹性展开与收起动画",
                    subtitle = "关闭后使用极速淡入淡出以进一步降低耗电",
                    checked = settings.enableAnimations,
                    onCheckedChange = { scope.launch { container.settingsRepository.setEnableAnimations(it) } }
                )
                HorizontalDividerSoft()
                SwitchRow(
                    title = "触觉反馈",
                    subtitle = "点击胶囊、新截图弹出与拖放起手时给予轻量震动",
                    checked = settings.enableHaptics,
                    onCheckedChange = { scope.launch { container.settingsRepository.setEnableHaptics(it) } }
                )
                HorizontalDividerSoft()
                SwitchRow(
                    title = "新截图动态提示",
                    subtitle = "轻点提示直达截图分类，不改变默认分类",
                    checked = settings.enableScreenshotPeek,
                    onCheckedChange = { scope.launch { container.settingsRepository.setEnableScreenshotPeek(it) } }
                )
                HorizontalDividerSoft()
                SwitchRow(
                    title = "横屏时自动隐藏",
                    subtitle = "竖屏全屏应用可通过下方指定应用列表单独隐藏",
                    checked = settings.autoHideInLandscape,
                    onCheckedChange = { scope.launch { container.settingsRepository.setAutoHideInLandscape(it) } }
                )
                HorizontalDividerSoft()
                SwitchRow(
                    title = "开机后自动运行",
                    subtitle = "需在 ColorOS 应用管理中同时允许「自启动」",
                    checked = settings.autoStartOnBoot,
                    onCheckedChange = { scope.launch { container.settingsRepository.setAutoStartOnBoot(it) } }
                )
                HorizontalDividerSoft()
                SwitchRow(
                    title = "从最近任务隐藏",
                    subtitle = "不在多任务切换列表中显示；可从桌面图标、通知栏或面板内「设置」打开",
                    checked = settings.hideFromRecents,
                    onCheckedChange = { enabled ->
                        RecentsHelper.applyExcludeFromRecents(context, enabled)
                        scope.launch { container.settingsRepository.setHideFromRecents(enabled) }
                    }
                )
                HorizontalDividerSoft()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (!permissions.usageStatsGranted) {
                                Toast.makeText(context, "需开启「使用情况访问权限」才能识别前台应用", Toast.LENGTH_SHORT).show()
                            }
                            showAppPicker = true
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(
                                text = "指定应用中自动隐藏",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (settings.excludedPackages.isNotEmpty() && !permissions.usageStatsGranted)
                                    "缺少使用情况权限，自动复制已暂停"
                                else "已选择 " + settings.excludedPackages.size + " 个应用",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "配置",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }

    if (showAppPicker) {
        AppPickerDialog(
            initiallySelected = settings.excludedPackages,
            onDismiss = { showAppPicker = false },
            onConfirm = { updated ->
                showAppPicker = false
                scope.launch { container.settingsRepository.setExcludedPackages(updated) }
            }
        )
    }
}

@Composable
private fun DiagnosticsTab(
    modifier: Modifier,
    container: AppContainer,
    settings: IslandSettings,
    diagnostics: List<DragDiagnosticRecord>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "兼容模式与拖放诊断",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "用于验证 OPPO Find X9 Pro / ColorOS 17 对第三方全局拖放的实际行为",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item { DropTestPadCard() }
        item {
            SectionCard(title = "1. 图片 URI 传递模式") {
                DragUriMode.entries.forEach { mode ->
                    RadioRow(
                        selected = settings.dragUriMode == mode,
                        title = mode.title,
                        subtitle = mode.subtitle,
                        onClick = { scope.launch { container.settingsRepository.setDragUriMode(mode) } }
                    )
                }
            }
        }

        item {
            SectionCard(title = "2. 悬浮窗拖放发起模式") {
                OverlayDragMode.entries.forEach { mode ->
                    RadioRow(
                        selected = settings.overlayDragMode == mode,
                        title = mode.title,
                        subtitle = mode.subtitle,
                        onClick = { scope.launch { container.settingsRepository.setOverlayDragMode(mode) } }
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "最近拖放遥测日志 (${diagnostics.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Row {
                    TextButton(
                        onClick = {
                            val text = diagnostics.joinToString("\n") { rec ->
                                val status = when (rec.dropAccepted) {
                                    true -> "ACCEPTED"
                                    false -> "REJECTED"
                                    null -> "PENDING"
                                }
                                "[${timeFormatter.format(Date(rec.timestampMs))}] " +
                                    "start=${rec.startSucceeded} drop=$status " +
                                    "count=${rec.itemCount} uriMode=${rec.uriMode} " +
                                    "winMode=${rec.windowMode} uri=${rec.sampleUri} note=${rec.note}"
                            }.ifBlank { "暂无记录" }
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("ClipIsland Diagnostics", text))
                            Toast.makeText(context, "已复制诊断日志", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("复制")
                    }
                    TextButton(onClick = { container.diagnosticsStore.clear() }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("清空")
                    }
                }
            }
        }

        if (diagnostics.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "尚未记录拖放操作。\n开启灵动岛后，尝试拖放一张图片到本机靶区或 ChatGPT 输入框，此处会实时显示系统返回结果。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(diagnostics) { rec ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${timeFormatter.format(Date(rec.timestampMs))} · ${rec.itemCount} 张",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            val (label, color) = when {
                                !rec.startSucceeded -> "发起失败" to Color(0xFFEF4444)
                                rec.dropAccepted == true -> "已接收" to Color(0xFF10B981)
                                rec.dropAccepted == false -> "未接收/拒绝" to Color(0xFFF59E0B)
                                else -> "进行中" to MaterialTheme.colorScheme.primary
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = color
                            )
                        }
                        Text(
                            text = "${rec.windowMode.title} | ${rec.uriMode.title}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = rec.note,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = rec.sampleUri,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppPickerDialog(
    initiallySelected: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    val context = LocalContext.current
    var allApps by remember { mutableStateOf<List<LaunchableAppInfo>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(initiallySelected) }

    LaunchedEffect(Unit) {
        allApps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, 0)
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName) return@mapNotNull null
                    LaunchableAppInfo(
                        packageName = pkg,
                        label = info.loadLabel(pm).toString()
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
        }
    }

    val filtered = remember(allApps, search) {
        if (search.isBlank()) allApps
        else allApps.filter {
            it.label.contains(search, ignoreCase = true) ||
                it.packageName.contains(search, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择自动隐藏的应用") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("搜索应用名或包名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.height(300.dp)) {
                    items(filtered, key = { it.packageName }) { app ->
                        val checked = app.packageName in selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (checked) selected - app.packageName
                                    else selected + app.packageName
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selected = if (it) selected + app.packageName
                                    else selected - app.packageName
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selected) }) {
                Text("保存 (${selected.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    warning: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = when {
                granted -> Icons.Rounded.CheckCircle
                warning -> Icons.Rounded.WarningAmber
                else -> Icons.Rounded.ErrorOutline
            },
            contentDescription = null,
            tint = when {
                granted -> Color(0xFF10B981)
                warning -> Color(0xFFF59E0B)
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!granted) {
            OutlinedButton(
                onClick = onClick,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = CircleShape
            ) {
                Text(actionLabel, fontSize = 11.5.sp)
            }
        }
    }
}

@Composable
private fun <T> OptionRow(title: String, current: T, options: List<T>, labels: List<String>, onChange: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.bodyMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, option ->
            FilterChip(selected = current == option, onClick = { onChange(option) }, label = { Text(labels[index]) })
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onDraftChange: ((Float) -> Unit)? = null
) {
    var draft by remember(value) { mutableStateOf(value) }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                if (draft == value) valueText else if (valueText.endsWith("%")) (draft * 100).toInt().toString() + "%" else draft.toInt().toString() + " dp",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
        }
        Slider(
            value = draft.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = {
                draft = it
                onDraftChange?.invoke(it)
            },
            onValueChangeFinished = { onValueChange(draft) },
            valueRange = valueRange
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun RadioRow(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.weight(1f).padding(top = 6.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HorizontalDividerSoft() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.75.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    )
}
