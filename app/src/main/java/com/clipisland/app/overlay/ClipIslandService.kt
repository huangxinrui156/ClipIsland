package com.clipisland.app.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.clipisland.app.ClipIslandApp
import com.clipisland.app.R
import com.clipisland.app.core.ForegroundAppMonitor
import com.clipisland.app.core.PermissionHelper
import com.clipisland.app.data.model.IslandSettings
import com.clipisland.app.ui.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ClipIslandService : LifecycleService() {

    private lateinit var overlayController: IslandOverlayController
    private lateinit var foregroundAppMonitor: ForegroundAppMonitor
    private var latestSettings: IslandSettings = IslandSettings()

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createNotificationChannel()
        startAsForeground(temporarilyHidden = false)

        val container = (application as ClipIslandApp).container
        overlayController = IslandOverlayController(this, container, lifecycleScope)
        foregroundAppMonitor = ForegroundAppMonitor(this, lifecycleScope)

        if (PermissionHelper.canDrawOverlays(this)) {
            overlayController.attach()
        }
        container.mediaRepository.startObserving()

        lifecycleScope.launch {
            container.settingsRepository.settingsFlow.collect { settings ->
                latestSettings = settings
                if (PermissionHelper.canDrawOverlays(this@ClipIslandService)) {
                    overlayController.attach()
                }
                overlayController.updateSettings(settings)
                foregroundAppMonitor.updateExcludedPackages(settings.excludedPackages)
                overlayController.setHiddenByLandscape(
                    settings.autoHideInLandscape &&
                        resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                )
                updateNotification(settings.temporarilyHidden)
            }
        }

        lifecycleScope.launch {
            container.mediaRepository.newScreenshots.collect { screenshot ->
                overlayController.onNewScreenshot(screenshot)
            }
        }

        lifecycleScope.launch {
            foregroundAppMonitor.shouldHide.collect { shouldHide ->
                overlayController.setHiddenByApp(shouldHide)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val container = (application as ClipIslandApp).container
        when (intent?.action) {
            ACTION_STOP -> {
                lifecycleScope.launch {
                    container.settingsRepository.setIslandEnabled(false)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_HIDE -> {
                lifecycleScope.launch {
                    val current = container.settingsRepository.settingsFlow.first()
                    container.settingsRepository.setTemporarilyHidden(!current.temporarilyHidden)
                }
            }
            ACTION_REFRESH -> {
                container.mediaRepository.refresh()
                if (PermissionHelper.canDrawOverlays(this)) {
                    overlayController.attach()
                    overlayController.updateSettings(latestSettings)
                }
            }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val isLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        overlayController.setHiddenByLandscape(latestSettings.autoHideInLandscape && isLandscape)
    }

    override fun onDestroy() {
        isRunning = false
        foregroundAppMonitor.stop()
        overlayController.detach()
        (application as ClipIslandApp).container.mediaRepository.stopObserving()
        (application as ClipIslandApp).container.dragThumbnailCache.clear()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        nm.createNotificationChannel(channel)
    }

    private fun startAsForeground(temporarilyHidden: Boolean) {
        val notification = buildNotification(temporarilyHidden)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun updateNotification(temporarilyHidden: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(temporarilyHidden))
    }

    private fun buildNotification(temporarilyHidden: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ClipIslandService::class.java).setAction(ACTION_TOGGLE_HIDE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, ClipIslandService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusText = if (temporarilyHidden) {
            "灵动岛已临时隐藏 · 点击通知栏按钮恢复"
        } else {
            "灵动岛运行中 · 正在本地监听新截图"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_island_tile)
            .setContentTitle("ClipIsland 剪贴岛")
            .setContentText(statusText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                0,
                if (temporarilyHidden) "恢复显示" else "临时隐藏",
                toggleIntent
            )
            .addAction(0, "停止", stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "clipisland_overlay_channel"
        private const val NOTIFICATION_ID = 1001

        const val ACTION_TOGGLE_HIDE = "com.clipisland.app.action.TOGGLE_HIDE"
        const val ACTION_STOP = "com.clipisland.app.action.STOP"
        const val ACTION_REFRESH = "com.clipisland.app.action.REFRESH"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context, action: String? = null) {
            val intent = Intent(context, ClipIslandService::class.java).apply {
                this.action = action
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ClipIslandService::class.java))
        }
    }
}
