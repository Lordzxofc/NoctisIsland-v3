package com.lord.noctisisland.core

import android.app.PendingIntent
import android.app.RemoteInput
import android.graphics.Bitmap
import android.graphics.drawable.Drawable

enum class IslandEventType {
    ALERT,
    PEEK,
    NOTIFICATION,
    QUICK_PANEL,
    CHARGING,
    TIMER,
    MEDIA
}

enum class QuickActionType(val id: String, val label: String) {
    NONE("none", "Nenhuma"),
    QUICK_PANEL("quick_panel", "Abrir Painel Rápido"),
    PEEK_HUD("peek_hud", "Mostrar Hora & Bateria"),
    MEDIA_PLAY_PAUSE("media_play_pause", "Mídia: Play / Pause"),
    MEDIA_NEXT("media_next", "Mídia: Próxima faixa"),
    TORCH("torch", "Alternar Lanterna"),
    SCREENSHOT("screenshot", "Capturar Tela (Print)"),
    TOGGLE_RINGER("toggle_ringer", "Alternar Som / Vibrar / Silencioso"),
    LOCK_SCREEN("lock_screen", "Bloquear Tela"),
    TIMER_5M("timer_5m", "Iniciar / Parar Timer (+5 min)");

    companion object {
        fun fromId(id: String?): QuickActionType =
            entries.firstOrNull { it.id == id } ?: NONE

        fun allLabels(): List<String> = entries.map { it.label }
    }
}

enum class AppContextMode(val label: String) {
    NORMAL("Uso normal"),
    MEDIA("Mídia ativa"),
    FULLSCREEN("Tela cheia / Vídeo")
}

data class MediaInfo(
    val packageName: String = "",
    val title: String = "",
    val artist: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val lastUpdateElapsedMs: Long = 0L,
    val albumArt: Bitmap? = null,
    val sessionActivity: PendingIntent? = null
)

data class ReplyAction(
    val label: String,
    val pendingIntent: PendingIntent,
    val remoteInput: RemoteInput
)

data class IslandNotification(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val icon: Drawable? = null,
    val contentIntent: PendingIntent? = null,
    val replyAction: ReplyAction? = null,
    val extraActionLabel: String? = null,
    val extraActionIntent: PendingIntent? = null,
    val postedAtMs: Long = System.currentTimeMillis()
)

data class BatteryInfo(
    val level: Int = 0,
    val isCharging: Boolean = false,
    val voltageMv: Int = 0,
    val currentMa: Double = 0.0,
    val watts: Double = 0.0,
    val hasPowerReading: Boolean = false,
    val tempC: Double = 0.0,
    val plugLabel: String = "Bateria"
)

data class AlertInfo(
    val title: String,
    val subtitle: String,
    val isCritical: Boolean = false,
    val isTimerDone: Boolean = false
)

data class TimerInfo(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val remainingMs: Long = 0L,
    val totalMs: Long = 0L
) {
    val isActive: Boolean get() = isRunning || isPaused
}

data class IslandSnapshot(
    val primary: IslandEventType? = null,
    val secondary: IslandEventType? = null,
    val isExpanded: Boolean = false,
    val isHiddenForFullscreen: Boolean = false,
    val isCalibrationMode: Boolean = false,
    val isTorchOn: Boolean = false,
    val ringerModeLabel: String = "Som",
    val contextMode: AppContextMode = AppContextMode.NORMAL,
    val foregroundPackage: String = "",
    val media: MediaInfo? = null,
    val notification: IslandNotification? = null,
    val battery: BatteryInfo = BatteryInfo(),
    val alert: AlertInfo? = null,
    val timer: TimerInfo = TimerInfo(),
    val lastTapPeak: Float = 0f,
    val accessibilityConnected: Boolean = false,
    val notificationConnected: Boolean = false
)
