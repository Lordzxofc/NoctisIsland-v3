package com.lord.noctisisland.features

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.lord.noctisisland.R
import com.lord.noctisisland.core.HapticHelper
import com.lord.noctisisland.core.IslandHub
import com.lord.noctisisland.core.QuickActionType

class QuickActionExecutor(
    private val service: AccessibilityService,
    private val haptics: HapticHelper,
    private val timerManager: IslandTimerManager
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val cameraManager = service.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val audioManager = service.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val notifManager = service.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    private var backCameraId: String? = null
    private var torchEnabled = false
    private var torchCallbackRegistered = false

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == backCameraId) {
                torchEnabled = enabled
                pushStatus()
            }
        }
    }

    fun start() {
        backCameraId = findFlashCameraId()
        if (!torchCallbackRegistered && backCameraId != null) {
            try {
                cameraManager?.registerTorchCallback(torchCallback, mainHandler)
                torchCallbackRegistered = true
            } catch (_: Exception) {
            }
        }
        pushStatus()
    }

    fun stop() {
        if (torchCallbackRegistered) {
            try {
                cameraManager?.unregisterTorchCallback(torchCallback)
            } catch (_: Exception) {
            }
            torchCallbackRegistered = false
        }
    }

    fun execute(action: QuickActionType) {
        when (action) {
            QuickActionType.NONE -> Unit
            QuickActionType.QUICK_PANEL -> {
                haptics.tick()
                IslandHub.toggleQuickPanel()
            }
            QuickActionType.PEEK_HUD -> {
                haptics.tick()
                pushStatus()
                IslandHub.showPeek(3400L)
            }
            QuickActionType.MEDIA_PLAY_PAUSE -> {
                haptics.tick()
                IslandHub.mediaBridge?.playPause()
            }
            QuickActionType.MEDIA_NEXT -> {
                haptics.tick()
                IslandHub.mediaBridge?.next()
            }
            QuickActionType.TORCH -> toggleTorch()
            QuickActionType.SCREENSHOT -> takeScreenshot()
            QuickActionType.TOGGLE_RINGER -> toggleRingerMode()
            QuickActionType.LOCK_SCREEN -> lockScreen()
            QuickActionType.TIMER_5M -> {
                if (timerManager.isActive) {
                    timerManager.stop()
                    haptics.tick()
                } else {
                    timerManager.startOrAdd(5 * 60_000L)
                }
            }
        }
    }

    fun toggleTorch() {
        val id = backCameraId ?: findFlashCameraId().also { backCameraId = it }
        if (id == null) {
            showToast("Lanterna indisponível neste aparelho.")
            return
        }
        try {
            val next = !torchEnabled
            cameraManager?.setTorchMode(id, next)
            torchEnabled = next
            haptics.tick()
            pushStatus()
        } catch (_: Exception) {
            showToast("Flash em uso ou indisponível no momento.")
        }
    }

    fun toggleRingerMode() {
        val am = audioManager ?: return
        val hasDnd = notifManager?.isNotificationPolicyAccessGranted ?: false
        val current = am.ringerMode

        val next = when (current) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> {
                if (hasDnd) AudioManager.RINGER_MODE_SILENT
                else {
                    showToast(service.getString(R.string.msg_dnd_needed))
                    AudioManager.RINGER_MODE_NORMAL
                }
            }
            else -> AudioManager.RINGER_MODE_NORMAL
        }

        try {
            am.ringerMode = next
            haptics.tick()
        } catch (_: SecurityException) {
            showToast(service.getString(R.string.msg_dnd_needed))
        }
        pushStatus()
    }

    fun adjustMediaVolume(delta: Int) {
        val am = audioManager ?: return
        val direction = if (delta >= 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        try {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
            haptics.tick()
        } catch (_: Exception) {
        }
    }

    fun getRingerLabel(): String {
        return when (audioManager?.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "Silencioso"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrar"
            else -> "Som"
        }
    }

    fun pushStatus() {
        IslandHub.updateSystemStatus(torchEnabled, getRingerLabel())
    }

    private fun takeScreenshot() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            haptics.confirm()
            // Collapse overlay briefly so it doesn't cover the capture
            IslandHub.setExpanded(false)
            mainHandler.postDelayed({
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
            }, 140L)
        } else {
            showToast("Print direto requer Android 9 ou superior.")
        }
    }

    private fun lockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            haptics.confirm()
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
        } else {
            showToast("Bloqueio direto requer Android 9 ou superior.")
        }
    }

    private fun findFlashCameraId(): String? {
        val cm = cameraManager ?: return null
        return try {
            cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun showToast(msg: String) {
        mainHandler.post {
            Toast.makeText(service, msg, Toast.LENGTH_SHORT).show()
        }
    }
}
