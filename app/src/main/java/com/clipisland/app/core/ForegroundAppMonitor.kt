package com.clipisland.app.core

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 低功耗前台应用监听器：
 * 仅在用户设置了“指定应用自动隐藏”包名且已授予使用情况访问权限时运行，
 * 并在息屏时自动跳过查询。
 */
class ForegroundAppMonitor(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _shouldHide = MutableStateFlow(false)
    val shouldHide: StateFlow<Boolean> = _shouldHide.asStateFlow()

    private var job: Job? = null
    private var lastForegroundPkg: String? = null

    fun updateExcludedPackages(excludedPackages: Set<String>) {
        if (excludedPackages.isEmpty()) {
            stop()
            _shouldHide.value = false
            return
        }
        job?.cancel()
        job = scope.launch {
            while (isActive) {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val interactive = pm?.isInteractive ?: true
                if (interactive && PermissionHelper.hasUsageStatsPermission(context)) {
                    val pkg = queryTopPackage()
                    if (pkg != null) {
                        lastForegroundPkg = pkg
                    }
                    val current = lastForegroundPkg
                    _shouldHide.value = current != null &&
                        current != context.packageName &&
                        current in excludedPackages
                } else if (!PermissionHelper.hasUsageStatsPermission(context)) {
                    _shouldHide.value = false
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        lastForegroundPkg = null
    }

    private fun queryTopPackage(): String? {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return null
        val end = System.currentTimeMillis()
        val start = end - LOOKBACK_MS
        var latestPkg: String? = null
        var latestTs = 0L
        runCatching {
            val events = usm.queryEvents(start, end)
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED &&
                    event.timeStamp >= latestTs
                ) {
                    latestTs = event.timeStamp
                    latestPkg = event.packageName
                }
            }
        }
        return latestPkg
    }

    companion object {
        private const val POLL_INTERVAL_MS = 1500L
        private const val LOOKBACK_MS = 15_000L
    }
}
