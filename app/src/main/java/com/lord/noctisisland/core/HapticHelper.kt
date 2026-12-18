package com.lord.noctisisland.core

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class HapticHelper(private val context: Context, private val prefs: IslandPrefs) {

    private fun getVibrator(): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) {
            null
        }
    }

    fun tick() {
        if (!prefs.hapticsEnabled) return
        val v = getVibrator() ?: return
        if (!v.hasVibrator()) return
        try {
            v.vibrate(VibrationEffect.createOneShot(18L, 110))
        } catch (_: Exception) {
        }
    }

    fun doublePulse() {
        if (!prefs.hapticsEnabled) return
        val v = getVibrator() ?: return
        if (!v.hasVibrator()) return
        try {
            v.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 45L, 70L, 60L), intArrayOf(0, 180, 0, 220), -1))
        } catch (_: Exception) {
        }
    }

    fun confirm() {
        if (!prefs.hapticsEnabled) return
        val v = getVibrator() ?: return
        if (!v.hasVibrator()) return
        try {
            v.vibrate(VibrationEffect.createOneShot(32L, 180))
        } catch (_: Exception) {
        }
    }
}
