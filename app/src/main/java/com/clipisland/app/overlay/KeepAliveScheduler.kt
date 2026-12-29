package com.clipisland.app.overlay

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.clipisland.app.ClipIslandApp
import com.clipisland.app.core.CrashGuard
import com.clipisland.app.core.PermissionHelper
import com.clipisland.app.receiver.ServiceKeepAliveReceiver
import kotlinx.coroutines.flow.first

object KeepAliveScheduler {
    const val JOB_ID_PERIODIC = 2001
    private const val JOB_ID_RECOVERY = 2002
    private const val ALARM_REQUEST_CODE = 2003
    private const val PERIODIC_INTERVAL_MS = 15L * 60L * 1000L
    private const val RECOVERY_MIN_LATENCY_MS = 1500L
    private const val RECOVERY_DEADLINE_MS = 4000L
    private const val ALARM_DELAY_MS = 1800L

    fun schedulePeriodic(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        if (scheduler.getPendingJob(JOB_ID_PERIODIC) != null) return
        val component = ComponentName(context, KeepAliveJobService::class.java)
        val info = JobInfo.Builder(JOB_ID_PERIODIC, component)
            .setPeriodic(PERIODIC_INTERVAL_MS)
            .setPersisted(true)
            .build()
        runCatching { scheduler.schedule(info) }
    }

    fun scheduleImmediateRecovery(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (scheduler != null) {
            val component = ComponentName(context, KeepAliveJobService::class.java)
            val info = JobInfo.Builder(JOB_ID_RECOVERY, component)
                .setMinimumLatency(RECOVERY_MIN_LATENCY_MS)
                .setOverrideDeadline(RECOVERY_DEADLINE_MS)
                .build()
            runCatching { scheduler.schedule(info) }
        }
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = recoveryAlarmPendingIntent(context)
        runCatching {
            am.set(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + ALARM_DELAY_MS,
                pi
            )
        }
    }

    fun cancelAll(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        scheduler?.cancel(JOB_ID_PERIODIC)
        scheduler?.cancel(JOB_ID_RECOVERY)
        val am = context.getSystemService(AlarmManager::class.java)
        am?.cancel(recoveryAlarmPendingIntent(context))
    }

    suspend fun tryReviveIfNeeded(context: Context) {
        val appContext = context.applicationContext
        if (ClipIslandService.isRunning || CrashGuard.shouldBlockAutoStart(appContext)) return
        val app = appContext as? ClipIslandApp ?: return
        val settings = app.container.settingsRepository.settingsFlow.first()
        if (!shouldRunService(settings)) {
            cancelAll(appContext)
            return
        }
        if (PermissionHelper.canDrawOverlays(appContext) ||
            PermissionHelper.isIgnoringBatteryOptimizations(appContext)
        ) {
            runCatching { ClipIslandService.start(appContext) }
        }
    }

    private fun recoveryAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ServiceKeepAliveReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
