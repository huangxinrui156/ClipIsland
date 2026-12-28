package com.clipisland.app.core

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object HapticHelper {

    fun tick(context: Context, enabled: Boolean) {
        if (!enabled) return
        vibratePredefined(context, VibrationEffect.EFFECT_TICK, 12L)
    }

    fun confirm(context: Context, enabled: Boolean) {
        if (!enabled) return
        vibratePredefined(context, VibrationEffect.EFFECT_CLICK, 20L)
    }

    fun dragStart(context: Context, enabled: Boolean) {
        if (!enabled) return
        vibratePredefined(context, VibrationEffect.EFFECT_HEAVY_CLICK, 28L)
    }

    fun softError(context: Context, enabled: Boolean) {
        if (!enabled) return
        val vibrator = getVibrator(context) ?: return
        runCatching {
            vibrator.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0, 22, 45, 22), -1)
            )
        }
    }

    private fun vibratePredefined(context: Context, effectId: Int, fallbackMs: Long) {
        val vibrator = getVibrator(context) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(effectId))
            } else {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(fallbackMs, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            }
        }
    }

    private fun getVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }?.takeIf { it.hasVibrator() }
    }
}
