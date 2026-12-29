package com.clipisland.app.core

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 低功耗前台应用监听器：
 * 仅在用户设置了“指定应用自动隐藏”包名且已授予使用情况访问权限时运行，
 * 并通过亮/息屏广播在息屏时彻底挂起协程，零后台轮询唤醒。
 */
class ForegroundAppMonitor(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _shouldHide = MutableStateFlow(false)
    val shouldHide: StateFlow<Boolean> = _shouldHide.asStateFlow()

    private val screenInteractive = MutableStateFlow(true)
    private var receiverRegistered = false
    private var job: Job? = null
    private var watched = emptySet<String>()
    private var lastForegroundPkg: String? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> screenInteractive.value = false
                Intent.ACTION_SCREEN_ON -> screenInteractive.value = true
            }
        }
    }

    fun updateExcludedPackages(excludedPackages: Set<String>) {
        if (excludedPackages == watched) return
        watched = excludedPackages
        if (excludedPackages.isEmpty()) {
            stop()
            _shouldHide.value = false
            return
        }
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        screenInteractive.value = pm?.isInteractive ?: true
        registerScreenReceiver()
        job?.cancel()
        job = scope.launch {
            while (isActive) {
                if (!screenInteractive.value) {
                    screenInteractive.first { it }
                    continue
                }
                if (PermissionHelper.hasUsageStatsPermission(context)) {
                    val pkg = withContext(Dispatchers.IO) { queryTopPackage() }
                    if (pkg != null) {
                        lastForegroundPkg = pkg
                    }
                    val current = lastForegroundPkg
                    _shouldHide.value = current != null &&
                        current != context.packageName &&
                        current in excludedPackages
                } else {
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
        unregisterScreenReceiver()
    }

    private fun registerScreenReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                screenReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
    }

    private fun unregisterScreenReceiver() {
        if (!receiverRegistered) return
        runCatching { context.unregisterReceiver(screenReceiver) }
        receiverRegistered = false
    }

    // 截图写入有延迟。保守检查刚切走的应用，无法确认时不自动复制。
    suspend fun permitsCopy(excluded: Set<String>): Boolean {
        if (excluded.isEmpty()) return true
        if (_shouldHide.value || !PermissionHelper.hasUsageStatsPermission(context)) return false
        return withContext(Dispatchers.IO) {
            val current = queryTopPackage(excluded, 3_600_000L)
            current != null && current !in excluded
        }
    }

    private fun queryTopPackage(excluded: Set<String> = emptySet(), window: Long = LOOKBACK_MS): String? {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return null
        val end = System.currentTimeMillis()
        val start = end - window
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
                    if (event.packageName in excluded && event.timeStamp >= end - 5000) return event.packageName
                    if (latestPkg in excluded && event.timeStamp >= end - 5000) return latestPkg
                    latestTs = event.timeStamp
                    latestPkg = event.packageName
                }
            }
        }.onFailure { return null }
        return latestPkg
    }

    companion object {
        private const val POLL_INTERVAL_MS = 2000L
        private const val LOOKBACK_MS = 15_000L
    }
}
