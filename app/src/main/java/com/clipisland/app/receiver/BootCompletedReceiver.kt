package com.clipisland.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.clipisland.app.ClipIslandApp
import com.clipisland.app.core.CrashGuard
import com.clipisland.app.core.PermissionHelper
import com.clipisland.app.overlay.ClipIslandService
import com.clipisland.app.overlay.KeepAliveScheduler
import com.clipisland.app.overlay.shouldRunService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val isPackageReplaced = action == Intent.ACTION_MY_PACKAGE_REPLACED
        val isBoot = action == Intent.ACTION_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == "com.htc.intent.action.QUICKBOOT_POWERON"
        if (!isPackageReplaced && !isBoot) return

        val pendingResult = goAsync()
        val app = context.applicationContext as ClipIslandApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (CrashGuard.shouldBlockAutoStart(context)) return@launch
                val settings = app.container.settingsRepository.settingsFlow.first()
                val shouldRevive = shouldRunService(settings) &&
                    (isPackageReplaced || settings.autoStartOnBoot)
                if (shouldRevive &&
                    (PermissionHelper.canDrawOverlays(context) ||
                        PermissionHelper.isIgnoringBatteryOptimizations(context))
                ) {
                    KeepAliveScheduler.schedulePeriodic(context)
                    runCatching { ClipIslandService.start(context) }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
