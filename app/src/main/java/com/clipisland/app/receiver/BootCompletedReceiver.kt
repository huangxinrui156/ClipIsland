package com.clipisland.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.clipisland.app.ClipIslandApp
import com.clipisland.app.core.PermissionHelper
import com.clipisland.app.overlay.ClipIslandService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val pendingResult = goAsync()
        val app = context.applicationContext as ClipIslandApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = app.container.settingsRepository.settingsFlow.first()
                if (settings.autoStartOnBoot &&
                    settings.islandEnabled &&
                    PermissionHelper.canDrawOverlays(context)
                ) {
                    ClipIslandService.start(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
