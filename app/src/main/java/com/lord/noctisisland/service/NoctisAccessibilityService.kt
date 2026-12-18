package com.lord.noctisisland.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.res.Configuration
import android.view.accessibility.AccessibilityEvent
import com.lord.noctisisland.core.AppContextMode
import com.lord.noctisisland.core.ContextDetector
import com.lord.noctisisland.core.HapticHelper
import com.lord.noctisisland.core.IslandHub
import com.lord.noctisisland.core.IslandPrefs
import com.lord.noctisisland.core.IslandSnapshot
import com.lord.noctisisland.core.QuickActionType
import com.lord.noctisisland.features.BackTapDetector
import com.lord.noctisisland.features.BatteryMonitor
import com.lord.noctisisland.features.IslandTimerManager
import com.lord.noctisisland.features.QuickActionExecutor
import com.lord.noctisisland.overlay.IslandOverlayController

class NoctisAccessibilityService :
    AccessibilityService(),
    IslandHub.Listener,
    IslandHub.ServiceCommandBridge {

    private lateinit var prefs: IslandPrefs
    private lateinit var haptics: HapticHelper
    private lateinit var timerManager: IslandTimerManager
    private lateinit var batteryMonitor: BatteryMonitor
    private lateinit var quickExecutor: QuickActionExecutor
    private lateinit var backTapDetector: BackTapDetector
    private lateinit var overlayController: IslandOverlayController

    private var lastForegroundPkg = ""

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = IslandPrefs(this)
        haptics = HapticHelper(this, prefs)
        timerManager = IslandTimerManager(haptics)
        batteryMonitor = BatteryMonitor(this, prefs, haptics)
        quickExecutor = QuickActionExecutor(this, haptics, timerManager)
        backTapDetector = BackTapDetector(this, prefs) { taps -> handleBackTap(taps) }
        overlayController = IslandOverlayController(this, prefs, haptics) { action ->
            quickExecutor.execute(action)
        }

        IslandHub.serviceBridge = this
        IslandHub.updatePrefsFlags(
            hideInFullscreen = prefs.hideInFullscreen,
            satelliteEnabled = prefs.satelliteEnabled
        )
        IslandHub.setAccessibilityConnected(true)
        IslandHub.addListener(this)

        overlayController.attach()
        quickExecutor.start()
        batteryMonitor.start()
        backTapDetector.start()

        updateForegroundState(lastForegroundPkg)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString() ?: return
            if (pkg == "android" || pkg == "com.android.systemui") return
            if (pkg != lastForegroundPkg) {
                lastForegroundPkg = pkg
                updateForegroundState(pkg)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::prefs.isInitialized) {
            updateForegroundState(lastForegroundPkg)
        }
    }

    override fun onInterrupt() {
        // Nothing continuous to interrupt
    }

    override fun onUnbind(intent: Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    private fun teardown() {
        if (::backTapDetector.isInitialized) backTapDetector.stop()
        if (::batteryMonitor.isInitialized) batteryMonitor.stop()
        if (::quickExecutor.isInitialized) quickExecutor.stop()
        if (::timerManager.isInitialized) timerManager.release()
        if (::overlayController.isInitialized) overlayController.detach()
        IslandHub.removeListener(this)
        if (IslandHub.serviceBridge === this) {
            IslandHub.serviceBridge = null
        }
        IslandHub.setAccessibilityConnected(false)
    }

    private fun updateForegroundState(pkg: String) {
        val landscape = ContextDetector.isLandscape(this)
        val hiddenApp = pkg.isNotBlank() && prefs.isAppHidden(pkg)
        IslandHub.updateForeground(pkg, hiddenApp, landscape)
    }

    private fun handleBackTap(tapCount: Int) {
        if (!prefs.masterEnabled || !prefs.backTapEnabled) return
        val mode = IslandHub.currentSnapshot().contextMode
        val action = when (mode) {
            AppContextMode.FULLSCREEN ->
                if (tapCount >= 3) prefs.actionFullscreenTriple else prefs.actionFullscreenDouble
            AppContextMode.MEDIA ->
                if (tapCount >= 3) prefs.actionMediaTriple else prefs.actionMediaDouble
            AppContextMode.NORMAL ->
                if (tapCount >= 3) prefs.actionNormalTriple else prefs.actionNormalDouble
        }
        if (action != QuickActionType.NONE) {
            quickExecutor.execute(action)
        }
    }

    override fun onSnapshotChanged(snapshot: IslandSnapshot) {
        if (::overlayController.isInitialized) {
            overlayController.applySnapshot(snapshot)
        }
    }

    override fun executeAction(action: QuickActionType) {
        if (::quickExecutor.isInitialized) {
            quickExecutor.execute(action)
        }
    }

    override fun toggleTorch() {
        if (::quickExecutor.isInitialized) {
            quickExecutor.toggleTorch()
        }
    }

    override fun toggleRinger() {
        if (::quickExecutor.isInitialized) {
            quickExecutor.toggleRingerMode()
        }
    }

    override fun startTimer(durationMs: Long) {
        if (::timerManager.isInitialized) {
            timerManager.startOrAdd(durationMs)
        }
    }

    override fun togglePauseTimer() {
        if (::timerManager.isInitialized) {
            timerManager.togglePause()
        }
    }

    override fun stopTimer() {
        if (::timerManager.isInitialized) {
            timerManager.stop()
        }
    }

    override fun adjustMediaVolume(delta: Int) {
        if (::quickExecutor.isInitialized) {
            quickExecutor.adjustMediaVolume(delta)
        }
    }

    override fun refreshConfig() {
        if (!::prefs.isInitialized) return
        IslandHub.updatePrefsFlags(
            hideInFullscreen = prefs.hideInFullscreen,
            satelliteEnabled = prefs.satelliteEnabled
        )
        backTapDetector.updateSensorState()
        updateForegroundState(lastForegroundPkg)
        overlayController.applySnapshot(IslandHub.currentSnapshot())
    }

    override fun dismissAlertOrTimer() {
        IslandHub.dismissAlert()
    }
}
