package com.clipisland.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.clipisland.app.overlay.KeepAliveScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ServiceKeepAliveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                KeepAliveScheduler.tryReviveIfNeeded(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
