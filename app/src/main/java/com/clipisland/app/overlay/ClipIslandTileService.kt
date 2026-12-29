package com.clipisland.app.overlay

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.clipisland.app.ClipIslandApp
import com.clipisland.app.core.CrashGuard
import com.clipisland.app.core.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 下拉控制中心磁贴：一键显示 / 临时隐藏灵动岛。
 */
class ClipIslandTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        val container = (application as ClipIslandApp).container
        scope.launch {
            val settings = container.settingsRepository.settingsFlow.first()
            if (!ClipIslandService.isRunning &&
                !CrashGuard.shouldBlockAutoStart(this@ClipIslandTileService) &&
                shouldRunService(settings) &&
                (PermissionHelper.canDrawOverlays(this@ClipIslandTileService) ||
                    PermissionHelper.isIgnoringBatteryOptimizations(this@ClipIslandTileService))
            ) {
                runCatching { ClipIslandService.start(this@ClipIslandTileService) }
            }
            syncTileState()
        }
    }

    override fun onClick() {
        super.onClick()
        val container = (application as ClipIslandApp).container
        scope.launch {
            val settings = container.settingsRepository.settingsFlow.first()
            if (!ClipIslandService.isRunning || !settings.islandEnabled) {
                if (PermissionHelper.canDrawOverlays(this@ClipIslandTileService)) {
                    container.settingsRepository.setIslandEnabled(true)
                    container.settingsRepository.setTemporarilyHidden(false)
                    ClipIslandService.start(this@ClipIslandTileService)
                }
            } else {
                container.settingsRepository.setTemporarilyHidden(!settings.temporarilyHidden)
            }
            syncTileState()
        }
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val container = (application as ClipIslandApp).container
        scope.launch {
            val settings = container.settingsRepository.settingsFlow.first()
            val active = ClipIslandService.isRunning &&
                settings.islandEnabled &&
                !settings.temporarilyHidden
            tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.label = if (active) "剪贴岛 · 开" else "剪贴岛 · 隐"
            tile.updateTile()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
