package com.lord.noctisisland.core

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

class IslandPrefs(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // --- General ---
    var masterEnabled: Boolean
        get() = sp.getBoolean(K_MASTER_ENABLED, true)
        set(v) = sp.edit().putBoolean(K_MASTER_ENABLED, v).apply()

    // --- Visual / Calibration (defaults tuned for center punch-hole ~POCO X5 5G) ---
    var offsetXPx: Int
        get() = sp.getInt(K_OFFSET_X, 0)
        set(v) = sp.edit().putInt(K_OFFSET_X, v).apply()

    var offsetYDp: Int
        get() = sp.getInt(K_OFFSET_Y_DP, 10)
        set(v) = sp.edit().putInt(K_OFFSET_Y_DP, v).apply()

    var compactWidthDp: Int
        get() = sp.getInt(K_COMPACT_W_DP, 116)
        set(v) = sp.edit().putInt(K_COMPACT_W_DP, v).apply()

    var compactHeightDp: Int
        get() = sp.getInt(K_COMPACT_H_DP, 30)
        set(v) = sp.edit().putInt(K_COMPACT_H_DP, v).apply()

    var cornerRadiusDp: Int
        get() = sp.getInt(K_CORNER_R_DP, 24)
        set(v) = sp.edit().putInt(K_CORNER_R_DP, v).apply()

    var notifTimeoutMs: Long
        get() = sp.getLong(K_NOTIF_TIMEOUT_MS, 4500L)
        set(v) = sp.edit().putLong(K_NOTIF_TIMEOUT_MS, v).apply()

    var grayscaleArt: Boolean
        get() = sp.getBoolean(K_GRAYSCALE_ART, true)
        set(v) = sp.edit().putBoolean(K_GRAYSCALE_ART, v).apply()

    var hideInFullscreen: Boolean
        get() = sp.getBoolean(K_HIDE_FULLSCREEN, true)
        set(v) = sp.edit().putBoolean(K_HIDE_FULLSCREEN, v).apply()

    var privacyOnLockscreen: Boolean
        get() = sp.getBoolean(K_PRIVACY_LOCK, true)
        set(v) = sp.edit().putBoolean(K_PRIVACY_LOCK, v).apply()

    var satelliteEnabled: Boolean
        get() = sp.getBoolean(K_SATELLITE, true)
        set(v) = sp.edit().putBoolean(K_SATELLITE, v).apply()

    var subtleBorder: Boolean
        get() = sp.getBoolean(K_SUBTLE_BORDER, true)
        set(v) = sp.edit().putBoolean(K_SUBTLE_BORDER, v).apply()

    var hapticsEnabled: Boolean
        get() = sp.getBoolean(K_HAPTICS, true)
        set(v) = sp.edit().putBoolean(K_HAPTICS, v).apply()

    // --- Battery ---
    var chargePulseEnabled: Boolean
        get() = sp.getBoolean(K_CHARGE_PULSE, true)
        set(v) = sp.edit().putBoolean(K_CHARGE_PULSE, v).apply()

    var batteryAlertsEnabled: Boolean
        get() = sp.getBoolean(K_BATTERY_ALERTS, true)
        set(v) = sp.edit().putBoolean(K_BATTERY_ALERTS, v).apply()

    // --- Back Tap & Gestures ---
    var backTapEnabled: Boolean
        get() = sp.getBoolean(K_BACK_TAP_ENABLED, true)
        set(v) = sp.edit().putBoolean(K_BACK_TAP_ENABLED, v).apply()

    var backTapThreshold: Float
        get() = sp.getFloat(K_BACK_TAP_THRESHOLD, 3.0f)
        set(v) = sp.edit().putFloat(K_BACK_TAP_THRESHOLD, v).apply()

    var actionNormalDouble: QuickActionType
        get() = QuickActionType.fromId(sp.getString(K_ACT_NORM_2, QuickActionType.QUICK_PANEL.id))
        set(v) = sp.edit().putString(K_ACT_NORM_2, v.id).apply()

    var actionNormalTriple: QuickActionType
        get() = QuickActionType.fromId(sp.getString(K_ACT_NORM_3, QuickActionType.LOCK_SCREEN.id))
        set(v) = sp.edit().putString(K_ACT_NORM_3, v.id).apply()

    var actionMediaDouble: QuickActionType
        get() = QuickActionType.fromId(sp.getString(K_ACT_MEDIA_2, QuickActionType.MEDIA_PLAY_PAUSE.id))
        set(v) = sp.edit().putString(K_ACT_MEDIA_2, v.id).apply()

    var actionMediaTriple: QuickActionType
        get() = QuickActionType.fromId(sp.getString(K_ACT_MEDIA_3, QuickActionType.MEDIA_NEXT.id))
        set(v) = sp.edit().putString(K_ACT_MEDIA_3, v.id).apply()

    var actionFullscreenDouble: QuickActionType
        get() = QuickActionType.fromId(sp.getString(K_ACT_FULL_2, QuickActionType.PEEK_HUD.id))
        set(v) = sp.edit().putString(K_ACT_FULL_2, v.id).apply()

    var actionFullscreenTriple: QuickActionType
        get() = QuickActionType.fromId(sp.getString(K_ACT_FULL_3, QuickActionType.SCREENSHOT.id))
        set(v) = sp.edit().putString(K_ACT_FULL_3, v.id).apply()

    var actionIslandLongPress: QuickActionType
        get() = QuickActionType.fromId(sp.getString(K_ACT_LONG_PRESS, QuickActionType.TORCH.id))
        set(v) = sp.edit().putString(K_ACT_LONG_PRESS, v.id).apply()

    // --- App Lists ---
    var blockedNotifPackages: Set<String>
        get() = sp.getStringSet(K_BLOCKED_NOTIF, emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet(K_BLOCKED_NOTIF, v.toSet()).apply()

    var hiddenInAppPackages: Set<String>
        get() = sp.getStringSet(K_HIDDEN_APPS, defaultHiddenPackages())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet(K_HIDDEN_APPS, v.toSet()).apply()

    fun isNotifAllowed(pkg: String): Boolean = !blockedNotifPackages.contains(pkg)

    fun setNotifAllowed(pkg: String, allowed: Boolean) {
        val current = blockedNotifPackages.toMutableSet()
        if (allowed) current.remove(pkg) else current.add(pkg)
        blockedNotifPackages = current
    }

    fun isAppHidden(pkg: String): Boolean = hiddenInAppPackages.contains(pkg)

    fun setAppHidden(pkg: String, hidden: Boolean) {
        val current = hiddenInAppPackages.toMutableSet()
        if (hidden) current.add(pkg) else current.remove(pkg)
        hiddenInAppPackages = current
    }

    fun resetCalibration() {
        sp.edit()
            .putInt(K_OFFSET_X, 0)
            .putInt(K_OFFSET_Y_DP, 10)
            .putInt(K_COMPACT_W_DP, 116)
            .putInt(K_COMPACT_H_DP, 30)
            .putInt(K_CORNER_R_DP, 24)
            .putLong(K_NOTIF_TIMEOUT_MS, 4500L)
            .apply()
    }

    fun exportToJson(): String {
        val obj = JSONObject()
        obj.put("version", 3)
        obj.put(K_MASTER_ENABLED, masterEnabled)
        obj.put(K_OFFSET_X, offsetXPx)
        obj.put(K_OFFSET_Y_DP, offsetYDp)
        obj.put(K_COMPACT_W_DP, compactWidthDp)
        obj.put(K_COMPACT_H_DP, compactHeightDp)
        obj.put(K_CORNER_R_DP, cornerRadiusDp)
        obj.put(K_NOTIF_TIMEOUT_MS, notifTimeoutMs)
        obj.put(K_GRAYSCALE_ART, grayscaleArt)
        obj.put(K_HIDE_FULLSCREEN, hideInFullscreen)
        obj.put(K_PRIVACY_LOCK, privacyOnLockscreen)
        obj.put(K_SATELLITE, satelliteEnabled)
        obj.put(K_SUBTLE_BORDER, subtleBorder)
        obj.put(K_HAPTICS, hapticsEnabled)
        obj.put(K_CHARGE_PULSE, chargePulseEnabled)
        obj.put(K_BATTERY_ALERTS, batteryAlertsEnabled)
        obj.put(K_BACK_TAP_ENABLED, backTapEnabled)
        obj.put(K_BACK_TAP_THRESHOLD, backTapThreshold.toDouble())
        obj.put(K_ACT_NORM_2, actionNormalDouble.id)
        obj.put(K_ACT_NORM_3, actionNormalTriple.id)
        obj.put(K_ACT_MEDIA_2, actionMediaDouble.id)
        obj.put(K_ACT_MEDIA_3, actionMediaTriple.id)
        obj.put(K_ACT_FULL_2, actionFullscreenDouble.id)
        obj.put(K_ACT_FULL_3, actionFullscreenTriple.id)
        obj.put(K_ACT_LONG_PRESS, actionIslandLongPress.id)
        obj.put(K_BLOCKED_NOTIF, JSONArray(blockedNotifPackages.sorted()))
        obj.put(K_HIDDEN_APPS, JSONArray(hiddenInAppPackages.sorted()))
        return obj.toString(2)
    }

    fun importFromJson(raw: String): Boolean {
        return try {
            val obj = JSONObject(raw)
            val edit = sp.edit()
            if (obj.has(K_MASTER_ENABLED)) edit.putBoolean(K_MASTER_ENABLED, obj.getBoolean(K_MASTER_ENABLED))
            if (obj.has(K_OFFSET_X)) edit.putInt(K_OFFSET_X, obj.getInt(K_OFFSET_X).coerceIn(-60, 60))
            if (obj.has(K_OFFSET_Y_DP)) edit.putInt(K_OFFSET_Y_DP, obj.getInt(K_OFFSET_Y_DP).coerceIn(0, 48))
            if (obj.has(K_COMPACT_W_DP)) edit.putInt(K_COMPACT_W_DP, obj.getInt(K_COMPACT_W_DP).coerceIn(60, 200))
            if (obj.has(K_COMPACT_H_DP)) edit.putInt(K_COMPACT_H_DP, obj.getInt(K_COMPACT_H_DP).coerceIn(18, 50))
            if (obj.has(K_CORNER_R_DP)) edit.putInt(K_CORNER_R_DP, obj.getInt(K_CORNER_R_DP).coerceIn(0, 36))
            if (obj.has(K_NOTIF_TIMEOUT_MS)) edit.putLong(K_NOTIF_TIMEOUT_MS, obj.getLong(K_NOTIF_TIMEOUT_MS).coerceIn(2000L, 12000L))
            if (obj.has(K_GRAYSCALE_ART)) edit.putBoolean(K_GRAYSCALE_ART, obj.getBoolean(K_GRAYSCALE_ART))
            if (obj.has(K_HIDE_FULLSCREEN)) edit.putBoolean(K_HIDE_FULLSCREEN, obj.getBoolean(K_HIDE_FULLSCREEN))
            if (obj.has(K_PRIVACY_LOCK)) edit.putBoolean(K_PRIVACY_LOCK, obj.getBoolean(K_PRIVACY_LOCK))
            if (obj.has(K_SATELLITE)) edit.putBoolean(K_SATELLITE, obj.getBoolean(K_SATELLITE))
            if (obj.has(K_SUBTLE_BORDER)) edit.putBoolean(K_SUBTLE_BORDER, obj.getBoolean(K_SUBTLE_BORDER))
            if (obj.has(K_HAPTICS)) edit.putBoolean(K_HAPTICS, obj.getBoolean(K_HAPTICS))
            if (obj.has(K_CHARGE_PULSE)) edit.putBoolean(K_CHARGE_PULSE, obj.getBoolean(K_CHARGE_PULSE))
            if (obj.has(K_BATTERY_ALERTS)) edit.putBoolean(K_BATTERY_ALERTS, obj.getBoolean(K_BATTERY_ALERTS))
            if (obj.has(K_BACK_TAP_ENABLED)) edit.putBoolean(K_BACK_TAP_ENABLED, obj.getBoolean(K_BACK_TAP_ENABLED))
            if (obj.has(K_BACK_TAP_THRESHOLD)) edit.putFloat(K_BACK_TAP_THRESHOLD, obj.getDouble(K_BACK_TAP_THRESHOLD).toFloat().coerceIn(1.2f, 8.0f))
            if (obj.has(K_ACT_NORM_2)) edit.putString(K_ACT_NORM_2, obj.getString(K_ACT_NORM_2))
            if (obj.has(K_ACT_NORM_3)) edit.putString(K_ACT_NORM_3, obj.getString(K_ACT_NORM_3))
            if (obj.has(K_ACT_MEDIA_2)) edit.putString(K_ACT_MEDIA_2, obj.getString(K_ACT_MEDIA_2))
            if (obj.has(K_ACT_MEDIA_3)) edit.putString(K_ACT_MEDIA_3, obj.getString(K_ACT_MEDIA_3))
            if (obj.has(K_ACT_FULL_2)) edit.putString(K_ACT_FULL_2, obj.getString(K_ACT_FULL_2))
            if (obj.has(K_ACT_FULL_3)) edit.putString(K_ACT_FULL_3, obj.getString(K_ACT_FULL_3))
            if (obj.has(K_ACT_LONG_PRESS)) edit.putString(K_ACT_LONG_PRESS, obj.getString(K_ACT_LONG_PRESS))
            if (obj.has(K_BLOCKED_NOTIF)) edit.putStringSet(K_BLOCKED_NOTIF, jsonArrayToSet(obj.getJSONArray(K_BLOCKED_NOTIF)))
            if (obj.has(K_HIDDEN_APPS)) edit.putStringSet(K_HIDDEN_APPS, jsonArrayToSet(obj.getJSONArray(K_HIDDEN_APPS)))
            edit.apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun jsonArrayToSet(arr: JSONArray): Set<String> {
        val result = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i, "")
            if (s.isNotBlank()) result.add(s)
        }
        return result
    }

    private fun defaultHiddenPackages(): Set<String> = emptySet()

    companion object {
        const val PREFS_NAME = "noctis_prefs"
        private const val K_MASTER_ENABLED = "master_enabled"
        private const val K_OFFSET_X = "offset_x_px"
        private const val K_OFFSET_Y_DP = "offset_y_dp"
        private const val K_COMPACT_W_DP = "compact_w_dp"
        private const val K_COMPACT_H_DP = "compact_h_dp"
        private const val K_CORNER_R_DP = "corner_r_dp"
        private const val K_NOTIF_TIMEOUT_MS = "notif_timeout_ms"
        private const val K_GRAYSCALE_ART = "grayscale_art"
        private const val K_HIDE_FULLSCREEN = "hide_fullscreen"
        private const val K_PRIVACY_LOCK = "privacy_lock"
        private const val K_SATELLITE = "satellite_enabled"
        private const val K_SUBTLE_BORDER = "subtle_border"
        private const val K_HAPTICS = "haptics_enabled"
        private const val K_CHARGE_PULSE = "charge_pulse"
        private const val K_BATTERY_ALERTS = "battery_alerts"
        private const val K_BACK_TAP_ENABLED = "back_tap_enabled"
        private const val K_BACK_TAP_THRESHOLD = "back_tap_threshold"
        private const val K_ACT_NORM_2 = "act_norm_2"
        private const val K_ACT_NORM_3 = "act_norm_3"
        private const val K_ACT_MEDIA_2 = "act_media_2"
        private const val K_ACT_MEDIA_3 = "act_media_3"
        private const val K_ACT_FULL_2 = "act_full_2"
        private const val K_ACT_FULL_3 = "act_full_3"
        private const val K_ACT_LONG_PRESS = "act_long_press"
        private const val K_BLOCKED_NOTIF = "blocked_notif"
        private const val K_HIDDEN_APPS = "hidden_apps"
    }
}
