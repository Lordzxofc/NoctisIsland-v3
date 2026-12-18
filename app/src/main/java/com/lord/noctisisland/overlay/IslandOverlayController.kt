package com.lord.noctisisland.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.lord.noctisisland.core.HapticHelper
import com.lord.noctisisland.core.IslandEventType
import com.lord.noctisisland.core.IslandHub
import com.lord.noctisisland.core.IslandPrefs
import com.lord.noctisisland.core.IslandSnapshot
import com.lord.noctisisland.core.QuickActionType

class IslandOverlayController(
    private val context: Context,
    private val prefs: IslandPrefs,
    private val haptics: HapticHelper,
    private val onQuickAction: (QuickActionType) -> Unit
) : IslandPillView.Callbacks {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var pillView: IslandPillView? = null
    private var params: WindowManager.LayoutParams? = null
    private var attached = false
    private var focusRequested = false

    fun attach() {
        if (attached) return
        val view = IslandPillView(context, prefs, this)
        val lp = buildLayoutParams(expanded = false, touchable = false, focusable = false)
        try {
            wm.addView(view, lp)
            pillView = view
            params = lp
            attached = true
        } catch (_: Exception) {
        }
    }

    fun detach() {
        if (!attached) return
        try {
            pillView?.let { wm.removeView(it) }
        } catch (_: Exception) {
        }
        pillView = null
        params = null
        attached = false
        focusRequested = false
    }

    fun applySnapshot(snapshot: IslandSnapshot) {
        if (!attached) attach()
        val view = pillView ?: return
        val lp = params ?: return

        val shouldShow = prefs.masterEnabled &&
            (snapshot.isCalibrationMode || (snapshot.primary != null && !snapshot.isHiddenForFullscreen))

        if (!shouldShow) {
            focusRequested = false
            view.visibility = View.GONE
            updateParams(lp, expanded = false, touchable = false, focusable = false)
            return
        }

        view.visibility = View.VISIBLE
        view.render(snapshot)
        updateParams(
            lp = lp,
            expanded = snapshot.isExpanded,
            touchable = true,
            focusable = focusRequested && snapshot.isExpanded
        )
    }

    private fun buildLayoutParams(expanded: Boolean, touchable: Boolean, focusable: Boolean): WindowManager.LayoutParams {
        val flags = computeFlags(expanded, touchable, focusable)
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = prefs.offsetXPx
            y = dp(prefs.offsetYDp)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun updateParams(
        lp: WindowManager.LayoutParams,
        expanded: Boolean,
        touchable: Boolean,
        focusable: Boolean
    ) {
        lp.x = prefs.offsetXPx
        lp.y = dp(prefs.offsetYDp)
        lp.flags = computeFlags(expanded, touchable, focusable)
        if (!attached) return
        try {
            wm.updateViewLayout(pillView, lp)
        } catch (_: Exception) {
        }
    }

    private fun computeFlags(expanded: Boolean, touchable: Boolean, focusable: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL

        if (!focusable) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        if (!touchable) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        if (expanded) {
            flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        }
        return flags
    }

    override fun onMainTap() {
        val snap = IslandHub.currentSnapshot()
        if (snap.isCalibrationMode && snap.primary == null) return
        haptics.tick()
        if (snap.primary == IslandEventType.ALERT && snap.alert?.isTimerDone == true) {
            IslandHub.serviceBridge?.dismissAlertOrTimer()
            return
        }
        IslandHub.setExpanded(!snap.isExpanded)
    }

    override fun onMainLongPress() {
        val action = prefs.actionIslandLongPress
        if (action != QuickActionType.NONE) {
            onQuickAction(action)
        }
    }

    override fun onSatelliteTap() {
        haptics.tick()
        IslandHub.swapPrimaryAndSecondary()
    }

    override fun onSwipe(direction: Int) {
        val snap = IslandHub.currentSnapshot()
        if (snap.secondary != null) {
            haptics.tick()
            IslandHub.swapPrimaryAndSecondary()
        } else if (snap.primary == IslandEventType.MEDIA) {
            haptics.tick()
            if (direction < 0) {
                IslandHub.mediaBridge?.next()
            } else {
                IslandHub.mediaBridge?.previous()
            }
        }
    }

    override fun onOutsideTouch() {
        if (IslandHub.currentSnapshot().isExpanded) {
            focusRequested = false
            IslandHub.setExpanded(false)
        }
    }

    override fun onInputFocusRequested(needsFocus: Boolean) {
        focusRequested = needsFocus
        val lp = params ?: return
        val snap = IslandHub.currentSnapshot()
        updateParams(lp, expanded = snap.isExpanded, touchable = true, focusable = needsFocus)
    }

    override fun onQuickAction(action: QuickActionType) {
        onQuickAction.invoke(action)
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density + 0.5f).toInt()
}
