package com.lord.noctisisland.core

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.CopyOnWriteArraySet

object IslandHub {

    interface Listener {
        fun onSnapshotChanged(snapshot: IslandSnapshot)
    }

    interface MediaTransportBridge {
        fun playPause()
        fun next()
        fun previous()
        fun seekTo(positionMs: Long)
    }

    interface ServiceCommandBridge {
        fun executeAction(action: QuickActionType)
        fun toggleTorch()
        fun toggleRinger()
        fun startTimer(durationMs: Long)
        fun togglePauseTimer()
        fun stopTimer()
        fun adjustMediaVolume(delta: Int)
        fun refreshConfig()
        fun dismissAlertOrTimer()
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<Listener>()

    @Volatile
    var mediaBridge: MediaTransportBridge? = null

    @Volatile
    var serviceBridge: ServiceCommandBridge? = null

    private var accessibilityConnected = false
    private var notificationConnected = false
    private var isCalibrationMode = false
    private var isExpanded = false
    private var isSwapped = false
    private var isLandscape = false
    private var isHiddenApp = false
    private var hideInFullscreenPref = true
    private var satelliteEnabledPref = true
    private var isTorchOn = false
    private var ringerModeLabel = "Som"
    private var foregroundPackage = ""
    private var lastTapPeak = 0f

    private var mediaInfo: MediaInfo? = null
    private var notificationInfo: IslandNotification? = null
    private var batteryInfo: BatteryInfo = BatteryInfo()
    private var alertInfo: AlertInfo? = null
    private var timerInfo: TimerInfo = TimerInfo()

    private var notifActive = false
    private var chargePulseActive = false
    private var peekActive = false
    private var quickPanelActive = false
    private var alertActive = false
    private var mediaRecentlyPaused = false

    private val hideNotifRunnable = Runnable {
        notifActive = false
        if (isExpanded && currentPrimaryInternal() == IslandEventType.NOTIFICATION) {
            isExpanded = false
        }
        emit()
    }

    private val hideChargeRunnable = Runnable {
        chargePulseActive = false
        emit()
    }

    private val hidePeekRunnable = Runnable {
        peekActive = false
        emit()
    }

    private val hideAlertRunnable = Runnable {
        if (alertInfo?.isTimerDone != true) {
            alertActive = false
            alertInfo = null
            emit()
        }
    }

    private val hideMediaPausedRunnable = Runnable {
        mediaRecentlyPaused = false
        emit()
    }

    private var cachedSnapshot: IslandSnapshot = IslandSnapshot()

    fun currentSnapshot(): IslandSnapshot = cachedSnapshot

    fun addListener(listener: Listener) {
        listeners.add(listener)
        mainHandler.post { listener.onSnapshotChanged(cachedSnapshot) }
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    fun setAccessibilityConnected(connected: Boolean) {
        runOnMain {
            accessibilityConnected = connected
            if (!connected) {
                isExpanded = false
                quickPanelActive = false
            }
            emit()
        }
    }

    fun setNotificationConnected(connected: Boolean) {
        runOnMain {
            notificationConnected = connected
            if (!connected) {
                mediaInfo = null
                notifActive = false
                notificationInfo = null
            }
            emit()
        }
    }

    fun updatePrefsFlags(hideInFullscreen: Boolean, satelliteEnabled: Boolean) {
        runOnMain {
            hideInFullscreenPref = hideInFullscreen
            satelliteEnabledPref = satelliteEnabled
            emit()
        }
    }

    fun setCalibrationMode(enabled: Boolean) {
        runOnMain {
            isCalibrationMode = enabled
            if (enabled) {
                isExpanded = false
            }
            emit()
        }
    }

    fun updateForeground(packageName: String, hiddenApp: Boolean, landscape: Boolean) {
        runOnMain {
            foregroundPackage = packageName
            isHiddenApp = hiddenApp
            isLandscape = landscape
            if ((landscape && hideInFullscreenPref) || hiddenApp) {
                if (isExpanded && !quickPanelActive && !peekActive) {
                    isExpanded = false
                }
            }
            emit()
        }
    }

    fun updateMedia(info: MediaInfo?) {
        runOnMain {
            val prevPlaying = mediaInfo?.isPlaying == true
            mediaInfo = info
            mainHandler.removeCallbacks(hideMediaPausedRunnable)
            if (info != null && info.title.isNotBlank()) {
                if (info.isPlaying) {
                    mediaRecentlyPaused = false
                } else if (prevPlaying) {
                    mediaRecentlyPaused = true
                    mainHandler.postDelayed(hideMediaPausedRunnable, 45_000L)
                }
            } else {
                mediaRecentlyPaused = false
            }
            emit()
        }
    }

    fun showNotification(notification: IslandNotification, timeoutMs: Long) {
        runOnMain {
            notificationInfo = notification
            notifActive = true
            isSwapped = false
            mainHandler.removeCallbacks(hideNotifRunnable)
            mainHandler.postDelayed(hideNotifRunnable, timeoutMs.coerceIn(2000L, 15_000L))
            emit()
        }
    }

    fun removeNotification(key: String) {
        runOnMain {
            if (notificationInfo?.key == key) {
                notifActive = false
                notificationInfo = null
                mainHandler.removeCallbacks(hideNotifRunnable)
                emit()
            }
        }
    }

    fun updateBattery(info: BatteryInfo, triggerChargePulse: Boolean) {
        runOnMain {
            batteryInfo = info
            if (triggerChargePulse) {
                chargePulseActive = true
                mainHandler.removeCallbacks(hideChargeRunnable)
                mainHandler.postDelayed(hideChargeRunnable, 3600L)
            }
            emit()
        }
    }

    fun showAlert(alert: AlertInfo, autoDismissMs: Long = 5000L) {
        runOnMain {
            alertInfo = alert
            alertActive = true
            isSwapped = false
            mainHandler.removeCallbacks(hideAlertRunnable)
            if (!alert.isTimerDone && autoDismissMs > 0L) {
                mainHandler.postDelayed(hideAlertRunnable, autoDismissMs)
            }
            emit()
        }
    }

    fun dismissAlert() {
        runOnMain {
            mainHandler.removeCallbacks(hideAlertRunnable)
            alertActive = false
            alertInfo = null
            if (isExpanded) isExpanded = false
            emit()
        }
    }

    fun updateTimer(info: TimerInfo) {
        runOnMain {
            timerInfo = info
            emit()
        }
    }

    fun showPeek(durationMs: Long = 3200L) {
        runOnMain {
            peekActive = true
            isSwapped = false
            mainHandler.removeCallbacks(hidePeekRunnable)
            mainHandler.postDelayed(hidePeekRunnable, durationMs)
            emit()
        }
    }

    fun toggleQuickPanel() {
        runOnMain {
            if (quickPanelActive && isExpanded) {
                quickPanelActive = false
                isExpanded = false
            } else {
                quickPanelActive = true
                isExpanded = true
                isSwapped = false
            }
            emit()
        }
    }

    fun closeQuickPanel() {
        runOnMain {
            quickPanelActive = false
            isExpanded = false
            emit()
        }
    }

    fun setExpanded(expanded: Boolean) {
        runOnMain {
            isExpanded = expanded
            if (!expanded) {
                quickPanelActive = false
            } else {
                mainHandler.removeCallbacks(hideNotifRunnable)
                mainHandler.removeCallbacks(hideChargeRunnable)
                mainHandler.removeCallbacks(hidePeekRunnable)
            }
            emit()
        }
    }

    fun extendTemporaryIfCollapsed(timeoutMs: Long) {
        runOnMain {
            if (!isExpanded && notifActive) {
                mainHandler.removeCallbacks(hideNotifRunnable)
                mainHandler.postDelayed(hideNotifRunnable, timeoutMs)
            }
        }
    }

    fun swapPrimaryAndSecondary() {
        runOnMain {
            val pair = resolvePair()
            if (pair.second != null) {
                isSwapped = !isSwapped
                emit()
            }
        }
    }

    fun updateSystemStatus(torchOn: Boolean, ringerLabel: String) {
        runOnMain {
            isTorchOn = torchOn
            ringerModeLabel = ringerLabel
            emit()
        }
    }

    fun updateLastTapPeak(peakZ: Float) {
        runOnMain {
            lastTapPeak = peakZ
            emit()
        }
    }

    private fun currentPrimaryInternal(): IslandEventType? = resolvePair().first

    private fun resolvePair(): Pair<IslandEventType?, IslandEventType?> {
        val active = ArrayList<IslandEventType>(5)

        if (alertActive && alertInfo != null) {
            active.add(IslandEventType.ALERT)
        }
        if (peekActive) {
            active.add(IslandEventType.PEEK)
        }
        if (notifActive && notificationInfo != null) {
            active.add(IslandEventType.NOTIFICATION)
        }
        if (quickPanelActive) {
            active.add(IslandEventType.QUICK_PANEL)
        }
        if (chargePulseActive) {
            active.add(IslandEventType.CHARGING)
        }
        if (timerInfo.isActive) {
            active.add(IslandEventType.TIMER)
        }
        val m = mediaInfo
        if (m != null && m.title.isNotBlank() && (m.isPlaying || mediaRecentlyPaused)) {
            active.add(IslandEventType.MEDIA)
        }

        if (active.isEmpty()) return null to null
        if (active.size == 1) {
            isSwapped = false
            return active[0] to null
        }

        val second = if (satelliteEnabledPref) active[1] else null
        return if (isSwapped && second != null) {
            second to active[0]
        } else {
            active[0] to second
        }
    }

    private fun emit() {
        val pair = resolvePair()
        val hiddenForFullscreen = ((isLandscape && hideInFullscreenPref) || isHiddenApp)
        val allowWhileHidden =
            isCalibrationMode ||
                peekActive ||
                quickPanelActive ||
                (alertActive && alertInfo?.isCritical == true)

        val effectiveHidden = hiddenForFullscreen && !allowWhileHidden
        val contextMode = ContextDetector.computeContext(
            isFullscreenHidden = isHiddenApp,
            isLandscape = isLandscape,
            isMediaPlaying = mediaInfo?.isPlaying == true
        )

        val snapshot = IslandSnapshot(
            primary = pair.first,
            secondary = pair.second,
            isExpanded = isExpanded && pair.first != null && !effectiveHidden,
            isHiddenForFullscreen = effectiveHidden,
            isCalibrationMode = isCalibrationMode,
            isTorchOn = isTorchOn,
            ringerModeLabel = ringerModeLabel,
            contextMode = contextMode,
            foregroundPackage = foregroundPackage,
            media = mediaInfo,
            notification = notificationInfo,
            battery = batteryInfo,
            alert = alertInfo,
            timer = timerInfo,
            lastTapPeak = lastTapPeak,
            accessibilityConnected = accessibilityConnected,
            notificationConnected = notificationConnected
        )

        cachedSnapshot = snapshot
        for (l in listeners) {
            l.onSnapshotChanged(snapshot)
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    fun estimatedMediaPositionMs(info: MediaInfo): Long {
        if (!info.isPlaying) return info.positionMs.coerceAtLeast(0L)
        val delta = (SystemClock.elapsedRealtime() - info.lastUpdateElapsedMs).coerceAtLeast(0L)
        val pos = info.positionMs + delta
        return if (info.durationMs > 0L) pos.coerceIn(0L, info.durationMs) else pos
    }
}
