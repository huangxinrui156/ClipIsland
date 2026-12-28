package com.clipisland.app.core

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 本地崩溃防护与堆栈记录器（纯本地存储，不联网）：
 * - 在未捕获异常发生时记录时间戳与完整堆栈，便于在真机上直接复制反馈；
 * - 若 10 秒内刚刚崩溃过，自动阻断悬浮服务拉起，避免进入崩溃重启循环导致主界面打不开。
 */
object CrashGuard {
    private const val PREFS_NAME = "clipisland_crash_guard"
    private const val KEY_LAST_CRASH_MS = "last_crash_ms"
    private const val CRASH_FILE_NAME = "last_crash.txt"
    const val DEFAULT_COOLDOWN_MS = 10_000L

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { recordCrash(appContext, thread, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun isInCrashCooldown(
        nowMs: Long,
        lastCrashMs: Long,
        cooldownMs: Long = DEFAULT_COOLDOWN_MS
    ): Boolean {
        if (lastCrashMs <= 0L) return false
        val elapsed = nowMs - lastCrashMs
        return elapsed in 0L until cooldownMs
    }

    fun shouldBlockAutoStart(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastMs = prefs.getLong(KEY_LAST_CRASH_MS, 0L)
        return isInCrashCooldown(nowMs, lastMs)
    }

    fun readLastCrash(context: Context): String? {
        val file = File(context.filesDir, CRASH_FILE_NAME)
        if (!file.exists()) return null
        return runCatching { file.readText(Charsets.UTF_8).trim().takeIf { it.isNotEmpty() } }
            .getOrNull()
    }

    fun clearLastCrash(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_LAST_CRASH_MS)
            .apply()
        runCatching { File(context.filesDir, CRASH_FILE_NAME).delete() }
    }

    private fun recordCrash(context: Context, thread: Thread, throwable: Throwable) {
        val now = System.currentTimeMillis()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_CRASH_MS, now)
            .commit()

        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val timeText = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(now))
        val report = buildString {
            appendLine("[$timeText] Thread=${thread.name}")
            appendLine(sw.toString().take(8000))
        }
        File(context.filesDir, CRASH_FILE_NAME).writeText(report, Charsets.UTF_8)
    }
}
