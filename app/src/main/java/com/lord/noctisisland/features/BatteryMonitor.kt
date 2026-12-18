package com.lord.noctisisland.features

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import com.lord.noctisisland.core.AlertInfo
import com.lord.noctisisland.core.BatteryInfo
import com.lord.noctisisland.core.HapticHelper
import com.lord.noctisisland.core.IslandHub
import com.lord.noctisisland.core.IslandPrefs
import kotlin.math.abs

class BatteryMonitor(
    private val context: Context,
    private val prefs: IslandPrefs,
    private val haptics: HapticHelper
) {
    private var registered = false
    private var lastChargingState: Boolean? = null
    private var warned80 = false
    private var warned100 = false
    private var warnedLow15 = false
    private var warnedHot40 = false

    private val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent == null) return
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> handleBatteryIntent(intent, forcePulse = false)
                Intent.ACTION_POWER_CONNECTED -> {
                    val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                    if (sticky != null) {
                        handleBatteryIntent(sticky, forcePulse = true)
                    }
                }
                Intent.ACTION_POWER_DISCONNECTED -> {
                    warned80 = false
                    warned100 = false
                    val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                    if (sticky != null) {
                        handleBatteryIntent(sticky, forcePulse = false)
                    }
                }
            }
        }
    }

    fun start() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        registered = true

        val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (sticky != null) {
            handleBatteryIntent(sticky, forcePulse = false)
        }
    }

    fun stop() {
        if (!registered) return
        try {
            context.unregisterReceiver(receiver)
        } catch (_: Exception) {
        }
        registered = false
    }

    private fun handleBatteryIntent(intent: Intent, forcePulse: Boolean) {
        val levelRaw = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val level = if (levelRaw >= 0) (levelRaw * 100) / scale else 0

        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val plugLabel = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "Tomada"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Indução"
            else -> if (isCharging) "Carregando" else "Bateria"
        }

        val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0).coerceAtLeast(0)
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
        val tempC = tempTenths / 10.0

        // Xiaomi/POCO kernels may report current in uA or mA and inverted sign.
        val rawCurrent = try {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        } catch (_: Exception) {
            0
        }

        val absCurrent = if (rawCurrent == Int.MIN_VALUE || rawCurrent == 0) 0.0 else abs(rawCurrent.toDouble())
        val currentMa = if (absCurrent > 20_000.0) absCurrent / 1000.0 else absCurrent
        val hasPower = currentMa > 1.0 && voltageMv > 1000
        val watts = if (hasPower) (currentMa / 1000.0) * (voltageMv / 1000.0) else 0.0

        val info = BatteryInfo(
            level = level,
            isCharging = isCharging,
            voltageMv = voltageMv,
            currentMa = currentMa,
            watts = watts,
            hasPowerReading = hasPower,
            tempC = tempC,
            plugLabel = plugLabel
        )

        val transitionedToCharging = lastChargingState == false && isCharging
        lastChargingState = isCharging

        val shouldPulse = prefs.chargePulseEnabled && (forcePulse || transitionedToCharging)
        if (shouldPulse) {
            haptics.tick()
        }

        IslandHub.updateBattery(info, triggerChargePulse = shouldPulse)

        if (!prefs.batteryAlertsEnabled) return

        // High temperature alert (40 C or above)
        if (tempC >= 40.0 && !warnedHot40) {
            warnedHot40 = true
            haptics.doublePulse()
            IslandHub.showAlert(
                AlertInfo(
                    title = "Bateria aquecida",
                    subtitle = String.format("%.1f °C · %d%%", tempC, level),
                    isCritical = true
                ),
                autoDismissMs = 5500L
            )
        } else if (tempC <= 37.5) {
            warnedHot40 = false
        }

        // Low battery alert (15% or below, not charging)
        if (!isCharging && level in 1..15 && !warnedLow15) {
            warnedLow15 = true
            haptics.doublePulse()
            IslandHub.showAlert(
                AlertInfo(
                    title = "Bateria baixa",
                    subtitle = "$level% restante",
                    isCritical = true
                ),
                autoDismissMs = 5000L
            )
        } else if (level >= 20 || isCharging) {
            warnedLow15 = false
        }

        // Charging milestones
        if (isCharging && level >= 100 && !warned100) {
            warned100 = true
            haptics.doublePulse()
            IslandHub.showAlert(
                AlertInfo(
                    title = "Carga completa",
                    subtitle = "100% · Pode desconectar o cabo",
                    isCritical = false
                ),
                autoDismissMs = 6000L
            )
        } else if (isCharging && level == 80 && !warned80) {
            warned80 = true
            haptics.tick()
            IslandHub.showAlert(
                AlertInfo(
                    title = "Bateria em 80%",
                    subtitle = "Ponto ideal para preservar a saúde",
                    isCritical = false
                ),
                autoDismissMs = 4500L
            )
        }
    }
}
