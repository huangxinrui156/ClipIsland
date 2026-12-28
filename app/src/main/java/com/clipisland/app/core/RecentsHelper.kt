package com.clipisland.app.core

import android.app.ActivityManager
import android.content.Context

object RecentsHelper {

    fun applyExcludeFromRecents(context: Context, exclude: Boolean) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        runCatching {
            am.appTasks?.forEach { task ->
                runCatching { task.setExcludeFromRecents(exclude) }
            }
        }
    }
}
