package com.lord.noctisisland.features

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.lord.noctisisland.core.AlertInfo
import com.lord.noctisisland.core.HapticHelper
import com.lord.noctisisland.core.IslandHub
import com.lord.noctisisland.core.TimerInfo

class IslandTimerManager(private val haptics: HapticHelper) {

    private val handler = Handler(Looper.getMainLooper())
    private var endElapsedMs = 0L
    private var totalMs = 0L
    private var pausedRemainingMs = 0L
    private var running = false
    private var paused = false

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            val remaining = (endElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            if (remaining <= 0L) {
                running = false
                paused = false
                IslandHub.updateTimer(TimerInfo())
                haptics.doublePulse()
                IslandHub.showAlert(
                    AlertInfo(
                        title = "Timer concluído",
                        subtitle = "Toque para dispensar",
                        isCritical = true,
                        isTimerDone = true
                    ),
                    autoDismissMs = 0L
                )
            } else {
                IslandHub.updateTimer(
                    TimerInfo(
                        isRunning = true,
                        isPaused = false,
                        remainingMs = remaining,
                        totalMs = totalMs
                    )
                )
                handler.postDelayed(this, 500L)
            }
        }
    }

    fun startOrAdd(durationMs: Long) {
        val add = durationMs.coerceAtLeast(10_000L)
        if (running) {
            endElapsedMs += add
            totalMs += add
        } else if (paused) {
            pausedRemainingMs += add
            totalMs += add
            endElapsedMs = SystemClock.elapsedRealtime() + pausedRemainingMs
            running = true
            paused = false
        } else {
            totalMs = add
            endElapsedMs = SystemClock.elapsedRealtime() + add
            running = true
            paused = false
        }
        haptics.tick()
        handler.removeCallbacks(tickRunnable)
        handler.post(tickRunnable)
    }

    fun togglePause() {
        if (running) {
            pausedRemainingMs = (endElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            running = false
            paused = true
            handler.removeCallbacks(tickRunnable)
            IslandHub.updateTimer(
                TimerInfo(
                    isRunning = false,
                    isPaused = true,
                    remainingMs = pausedRemainingMs,
                    totalMs = totalMs
                )
            )
            haptics.tick()
        } else if (paused) {
            endElapsedMs = SystemClock.elapsedRealtime() + pausedRemainingMs
            running = true
            paused = false
            handler.removeCallbacks(tickRunnable)
            handler.post(tickRunnable)
            haptics.tick()
        }
    }

    fun stop() {
        running = false
        paused = false
        pausedRemainingMs = 0L
        totalMs = 0L
        handler.removeCallbacks(tickRunnable)
        IslandHub.updateTimer(TimerInfo())
    }

    val isActive: Boolean get() = running || paused

    fun release() {
        handler.removeCallbacks(tickRunnable)
    }

    companion object {
        fun formatRemaining(ms: Long): String {
            val totalSec = ((ms + 999L) / 1000L).coerceAtLeast(0L)
            val h = totalSec / 3600L
            val m = (totalSec % 3600L) / 60L
            val s = totalSec % 60L
            return if (h > 0L) {
                String.format("%d:%02d:%02d", h, m, s)
            } else {
                String.format("%02d:%02d", m, s)
            }
        }
    }
}
