package com.lord.noctisisland.ui

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.materialswitch.MaterialSwitch
import com.lord.noctisisland.R
import com.lord.noctisisland.core.IslandHub
import com.lord.noctisisland.core.IslandNotification
import com.lord.noctisisland.core.IslandPrefs
import com.lord.noctisisland.core.IslandSnapshot
import com.lord.noctisisland.core.QuickActionType
import com.lord.noctisisland.features.IslandTimerManager
import com.lord.noctisisland.service.NoctisAccessibilityService
import com.lord.noctisisland.service.NoctisNotificationListener
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity(), IslandHub.Listener {

    private lateinit var prefs: IslandPrefs
    private lateinit var appAdapter: AppFilterAdapter
    private val bgExecutor = Executors.newSingleThreadExecutor()

    private var appsLoaded = false
    private var bindingUi = false

    // Navigation & tabs
    private lateinit var includeHome: View
    private lateinit var includeVisual: View
    private lateinit var includeGestures: View
    private lateinit var includeApps: View
    private lateinit var tvGlobalBadge: TextView

    // Home views
    private lateinit var swMasterEnabled: MaterialSwitch
    private lateinit var badgeAccessibility: TextView
    private lateinit var badgeNotification: TextView
    private lateinit var badgeDnd: TextView
    private lateinit var tvTimerStatus: TextView
    private lateinit var tvBatteryTelemetry: TextView
    private lateinit var tvContextTelemetry: TextView

    // Visual views
    private lateinit var swCalibrationMode: MaterialSwitch
    private lateinit var tvOffsetX: TextView
    private lateinit var sbOffsetX: SeekBar
    private lateinit var tvOffsetY: TextView
    private lateinit var sbOffsetY: SeekBar
    private lateinit var tvCompactWidth: TextView
    private lateinit var sbCompactWidth: SeekBar
    private lateinit var tvCompactHeight: TextView
    private lateinit var sbCompactHeight: SeekBar
    private lateinit var tvCornerRadius: TextView
    private lateinit var sbCornerRadius: SeekBar
    private lateinit var tvNotifTimeout: TextView
    private lateinit var sbNotifTimeout: SeekBar
    private lateinit var swGrayscaleArt: MaterialSwitch
    private lateinit var swHideFullscreen: MaterialSwitch
    private lateinit var swPrivacyLock: MaterialSwitch
    private lateinit var swSatelliteEnabled: MaterialSwitch
    private lateinit var swSubtleBorder: MaterialSwitch
    private lateinit var swHaptics: MaterialSwitch

    // Gestures views
    private lateinit var swBackTapEnabled: MaterialSwitch
    private lateinit var tvBackTapSensitivity: TextView
    private lateinit var sbBackTapThreshold: SeekBar
    private lateinit var tvTapMeter: TextView
    private lateinit var spNormalDouble: Spinner
    private lateinit var spNormalTriple: Spinner
    private lateinit var spMediaDouble: Spinner
    private lateinit var spMediaTriple: Spinner
    private lateinit var spFullscreenDouble: Spinner
    private lateinit var spFullscreenTriple: Spinner
    private lateinit var spIslandLongPress: Spinner

    // Apps views
    private lateinit var swChargePulse: MaterialSwitch
    private lateinit var swBatteryAlerts: MaterialSwitch
    private lateinit var tvAppCount: TextView

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val ok = BackupHelper.writeJsonToUri(this, uri, prefs)
            toast(if (ok) getString(R.string.msg_backup_exported) else getString(R.string.msg_backup_error))
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val ok = BackupHelper.readJsonFromUri(this, uri, prefs)
            if (ok) {
                syncViewsFromPrefs()
                appsLoaded = false
                loadInstalledApps()
                IslandHub.serviceBridge?.refreshConfig()
                toast(getString(R.string.msg_backup_imported))
            } else {
                toast(getString(R.string.msg_backup_error))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = IslandPrefs(this)

        bindViews()
        setupBottomNav()
        setupHomeControls()
        setupVisualControls()
        setupGestureControls()
        setupAppsControls()
        syncViewsFromPrefs()
    }

    override fun onResume() {
        super.onResume()
        IslandHub.addListener(this)
        updatePermissionBadges()
    }

    override fun onPause() {
        IslandHub.removeListener(this)
        super.onPause()
    }

    override fun onDestroy() {
        if (IslandHub.currentSnapshot().isCalibrationMode) {
            IslandHub.setCalibrationMode(false)
        }
        bgExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun bindViews() {
        includeHome = findViewById(R.id.includeHome)
        includeVisual = findViewById(R.id.includeVisual)
        includeGestures = findViewById(R.id.includeGestures)
        includeApps = findViewById(R.id.includeApps)
        tvGlobalBadge = findViewById(R.id.tvGlobalBadge)

        swMasterEnabled = findViewById(R.id.swMasterEnabled)
        badgeAccessibility = findViewById(R.id.badgeAccessibility)
        badgeNotification = findViewById(R.id.badgeNotification)
        badgeDnd = findViewById(R.id.badgeDnd)
        tvTimerStatus = findViewById(R.id.tvTimerStatus)
        tvBatteryTelemetry = findViewById(R.id.tvBatteryTelemetry)
        tvContextTelemetry = findViewById(R.id.tvContextTelemetry)

        swCalibrationMode = findViewById(R.id.swCalibrationMode)
        tvOffsetX = findViewById(R.id.tvOffsetX)
        sbOffsetX = findViewById(R.id.sbOffsetX)
        tvOffsetY = findViewById(R.id.tvOffsetY)
        sbOffsetY = findViewById(R.id.sbOffsetY)
        tvCompactWidth = findViewById(R.id.tvCompactWidth)
        sbCompactWidth = findViewById(R.id.sbCompactWidth)
        tvCompactHeight = findViewById(R.id.tvCompactHeight)
        sbCompactHeight = findViewById(R.id.sbCompactHeight)
        tvCornerRadius = findViewById(R.id.tvCornerRadius)
        sbCornerRadius = findViewById(R.id.sbCornerRadius)
        tvNotifTimeout = findViewById(R.id.tvNotifTimeout)
        sbNotifTimeout = findViewById(R.id.sbNotifTimeout)
        swGrayscaleArt = findViewById(R.id.swGrayscaleArt)
        swHideFullscreen = findViewById(R.id.swHideFullscreen)
        swPrivacyLock = findViewById(R.id.swPrivacyLock)
        swSatelliteEnabled = findViewById(R.id.swSatelliteEnabled)
        swSubtleBorder = findViewById(R.id.swSubtleBorder)
        swHaptics = findViewById(R.id.swHaptics)

        swBackTapEnabled = findViewById(R.id.swBackTapEnabled)
        tvBackTapSensitivity = findViewById(R.id.tvBackTapSensitivity)
        sbBackTapThreshold = findViewById(R.id.sbBackTapThreshold)
        tvTapMeter = findViewById(R.id.tvTapMeter)
        spNormalDouble = findViewById(R.id.spNormalDouble)
        spNormalTriple = findViewById(R.id.spNormalTriple)
        spMediaDouble = findViewById(R.id.spMediaDouble)
        spMediaTriple = findViewById(R.id.spMediaTriple)
        spFullscreenDouble = findViewById(R.id.spFullscreenDouble)
        spFullscreenTriple = findViewById(R.id.spFullscreenTriple)
        spIslandLongPress = findViewById(R.id.spIslandLongPress)

        swChargePulse = findViewById(R.id.swChargePulse)
        swBatteryAlerts = findViewById(R.id.swBatteryAlerts)
        tvAppCount = findViewById(R.id.tvAppCount)
    }

    private fun setupBottomNav() {
        val nav = findViewById<BottomNavigationView>(R.id.bottomNav)
        nav.setOnItemSelectedListener { item ->
            includeHome.visibility = if (item.itemId == R.id.nav_home) View.VISIBLE else View.GONE
            includeVisual.visibility = if (item.itemId == R.id.nav_visual) View.VISIBLE else View.GONE
            includeGestures.visibility = if (item.itemId == R.id.nav_gestures) View.VISIBLE else View.GONE
            includeApps.visibility = if (item.itemId == R.id.nav_apps) View.VISIBLE else View.GONE

            if (item.itemId != R.id.nav_visual && swCalibrationMode.isChecked) {
                swCalibrationMode.isChecked = false
            }
            if (item.itemId == R.id.nav_apps && !appsLoaded) {
                loadInstalledApps()
            }
            true
        }
    }

    private fun setupHomeControls() {
        swMasterEnabled.setOnCheckedChangeListener { _, checked ->
            if (bindingUi) return@setOnCheckedChangeListener
            prefs.masterEnabled = checked
            IslandHub.serviceBridge?.refreshConfig()
            updateGlobalBadge()
        }

        findViewById<View>(R.id.rowPermAccessibility).setOnClickListener {
            openSafeIntent(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<View>(R.id.rowPermNotification).setOnClickListener {
            openSafeIntent(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        findViewById<View>(R.id.rowPermDnd).setOnClickListener {
            openSafeIntent(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
        findViewById<View>(R.id.rowHyperOsInfo).setOnClickListener {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
            }
            openSafeIntent(intent)
        }

        findViewById<View>(R.id.btnPreviewNotif).setOnClickListener {
            if (!requireAccessibility()) return@setOnClickListener
            IslandHub.showNotification(
                IslandNotification(
                    key = "preview_notif",
                    packageName = packageName,
                    appName = "Noctis",
                    title = "Pré-visualização ativa",
                    text = "Toque na pílula para expandir ou deslize para alternar."
                ),
                prefs.notifTimeoutMs
            )
        }

        findViewById<View>(R.id.btnPreviewCharge).setOnClickListener {
            if (!requireAccessibility()) return@setOnClickListener
            val snap = IslandHub.currentSnapshot()
            IslandHub.updateBattery(snap.battery, triggerChargePulse = true)
        }

        findViewById<View>(R.id.btnPreviewQuickPanel).setOnClickListener {
            if (!requireAccessibility()) return@setOnClickListener
            IslandHub.toggleQuickPanel()
        }

        findViewById<View>(R.id.btnPreviewPeek).setOnClickListener {
            if (!requireAccessibility()) return@setOnClickListener
            IslandHub.showPeek(3500L)
        }

        findViewById<View>(R.id.btnTimer1).setOnClickListener {
            if (!requireAccessibility()) return@setOnClickListener
            IslandHub.serviceBridge?.startTimer(60_000L)
        }
        findViewById<View>(R.id.btnTimer5).setOnClickListener {
            if (!requireAccessibility()) return@setOnClickListener
            IslandHub.serviceBridge?.startTimer(5 * 60_000L)
        }
        findViewById<View>(R.id.btnTimer15).setOnClickListener {
            if (!requireAccessibility()) return@setOnClickListener
            IslandHub.serviceBridge?.startTimer(15 * 60_000L)
        }
        findViewById<View>(R.id.btnTimerStop).setOnClickListener {
            IslandHub.serviceBridge?.stopTimer()
            IslandHub.dismissAlert()
        }
    }

    private fun setupVisualControls() {
        swCalibrationMode.setOnCheckedChangeListener { _, checked ->
            if (checked && !requireAccessibility()) {
                swCalibrationMode.isChecked = false
                return@setOnCheckedChangeListener
            }
            IslandHub.setCalibrationMode(checked)
        }

        sbOffsetX.setOnSeekBarChangeListener(simpleSeekListener { p ->
            val value = p - 60
            prefs.offsetXPx = value
            tvOffsetX.text = "Deslocamento X: $value px"
            IslandHub.serviceBridge?.refreshConfig()
        })

        sbOffsetY.setOnSeekBarChangeListener(simpleSeekListener { p ->
            prefs.offsetYDp = p
            tvOffsetY.text = "Deslocamento Y: $p dp"
            IslandHub.serviceBridge?.refreshConfig()
        })

        sbCompactWidth.setOnSeekBarChangeListener(simpleSeekListener { p ->
            val w = 60 + p
            prefs.compactWidthDp = w
            tvCompactWidth.text = "Largura compacta: $w dp"
            IslandHub.serviceBridge?.refreshConfig()
        })

        sbCompactHeight.setOnSeekBarChangeListener(simpleSeekListener { p ->
            val h = 18 + p
            prefs.compactHeightDp = h
            tvCompactHeight.text = "Altura compacta: $h dp"
            IslandHub.serviceBridge?.refreshConfig()
        })

        sbCornerRadius.setOnSeekBarChangeListener(simpleSeekListener { p ->
            prefs.cornerRadiusDp = p
            tvCornerRadius.text = "Raio das bordas: $p dp"
            IslandHub.serviceBridge?.refreshConfig()
        })

        sbNotifTimeout.setOnSeekBarChangeListener(simpleSeekListener { p ->
            val ms = 2000L + p * 500L
            prefs.notifTimeoutMs = ms
            tvNotifTimeout.text = String.format(Locale.forLanguageTag("pt-BR"), "Tempo de notificação: %.1f s", ms / 1000.0)
        })

        swGrayscaleArt.setOnCheckedChangeListener { _, c ->
            if (bindingUi) return@setOnCheckedChangeListener
            prefs.grayscaleArt = c
            IslandHub.serviceBridge?.refreshConfig()
        }
        swHideFullscreen.setOnCheckedChangeListener { _, c ->
            if (bindingUi) return@setOnCheckedChangeListener
            prefs.hideInFullscreen = c
            IslandHub.serviceBridge?.refreshConfig()
        }
        swPrivacyLock.setOnCheckedChangeListener { _, c ->
            if (bindingUi) return@setOnCheckedChangeListener
            prefs.privacyOnLockscreen = c
            IslandHub.serviceBridge?.refreshConfig()
        }
        swSatelliteEnabled.setOnCheckedChangeListener { _, c ->
            if (bindingUi) return@setOnCheckedChangeListener
            prefs.satelliteEnabled = c
            IslandHub.serviceBridge?.refreshConfig()
        }
        swSubtleBorder.setOnCheckedChangeListener { _, c ->
            if (bindingUi) return@setOnCheckedChangeListener
            prefs.subtleBorder = c
            IslandHub.serviceBridge?.refreshConfig()
        }
        swHaptics.setOnCheckedChangeListener { _, c ->
            if (bindingUi) return@setOnCheckedChangeListener
            prefs.hapticsEnabled = c
        }

        findViewById<View>(R.id.btnResetCalibration).setOnClickListener {
            prefs.resetCalibration()
            syncViewsFromPrefs()
            IslandHub.serviceBridge?.refreshConfig()
            toast(getString(R.string.msg_reset_done))
        }
    }

    private fun setupGestureControls() {
        swBackTapEnabled.setOnCheckedChangeListener { _, c ->
            if (bindingUi) return@setOnCheckedChangeListener
            prefs.backTapEnabled = c
            IslandHub.serviceBridge?.refreshConfig()
        }

        sbBackTapThreshold.setOnSeekBarChangeListener(simpleSeekListener { p ->
            val threshold = 1.2f + p * 0.1f
            prefs.backTapThreshold = threshold
            updateSensitivityLabel(threshold)
        })

        bindActionSpinner(spNormalDouble) { prefs.actionNormalDouble = it }
        bindActionSpinner(spNormalTriple) { prefs.actionNormalTriple = it }
        bindActionSpinner(spMediaDouble) { prefs.actionMediaDouble = it }
        bindActionSpinner(spMediaTriple) { prefs.actionMediaTriple = it }
        bindActionSpinner(spFullscreenDouble) { prefs.actionFullscreenDouble = it }
        bindActionSpinner(spFullscreenTriple) { prefs.actionFullscreenTriple = it }
        bindActionSpinner(spIslandLongPress) { prefs.actionIslandLongPress = it }
    }

    private fun setupAppsControls() {
        swChargePulse.setOnCheckedChangeListener { _, c ->
            if (bindingUi) return@setOnCheckedChangeListener
            prefs.chargePulseEnabled = c
        }
        swBatteryAlerts.setOnCheckedChangeListener { _, c ->
            if (bindingUi) return@setOnCheckedChangeListener
            prefs.batteryAlertsEnabled = c
        }

        findViewById<View>(R.id.btnExportBackup).setOnClickListener {
            exportBackupLauncher.launch("noctis-island-backup.json")
        }
        findViewById<View>(R.id.btnImportBackup).setOnClickListener {
            importBackupLauncher.launch(arrayOf("application/json", "text/*"))
        }

        appAdapter = AppFilterAdapter(
            onNotifToggle = { pkg, allowed -> prefs.setNotifAllowed(pkg, allowed) },
            onHideToggle = { pkg, hidden ->
                prefs.setAppHidden(pkg, hidden)
                IslandHub.serviceBridge?.refreshConfig()
            }
        )

        val rv = findViewById<RecyclerView>(R.id.rvApps)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = appAdapter

        findViewById<EditText>(R.id.etSearchApps).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                appAdapter.applyFilter(s?.toString().orEmpty())
                tvAppCount.text = "${appAdapter.filteredCount()} apps"
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }

    private fun syncViewsFromPrefs() {
        bindingUi = true
        swMasterEnabled.isChecked = prefs.masterEnabled

        sbOffsetX.progress = (prefs.offsetXPx + 60).coerceIn(0, 120)
        tvOffsetX.text = "Deslocamento X: ${prefs.offsetXPx} px"

        sbOffsetY.progress = prefs.offsetYDp.coerceIn(0, 48)
        tvOffsetY.text = "Deslocamento Y: ${prefs.offsetYDp} dp"

        sbCompactWidth.progress = (prefs.compactWidthDp - 60).coerceIn(0, 140)
        tvCompactWidth.text = "Largura compacta: ${prefs.compactWidthDp} dp"

        sbCompactHeight.progress = (prefs.compactHeightDp - 18).coerceIn(0, 32)
        tvCompactHeight.text = "Altura compacta: ${prefs.compactHeightDp} dp"

        sbCornerRadius.progress = prefs.cornerRadiusDp.coerceIn(0, 36)
        tvCornerRadius.text = "Raio das bordas: ${prefs.cornerRadiusDp} dp"

        val notifStep = ((prefs.notifTimeoutMs - 2000L) / 500L).toInt().coerceIn(0, 12)
        sbNotifTimeout.progress = notifStep
        tvNotifTimeout.text = String.format(Locale.forLanguageTag("pt-BR"), "Tempo de notificação: %.1f s", prefs.notifTimeoutMs / 1000.0)

        swGrayscaleArt.isChecked = prefs.grayscaleArt
        swHideFullscreen.isChecked = prefs.hideInFullscreen
        swPrivacyLock.isChecked = prefs.privacyOnLockscreen
        swSatelliteEnabled.isChecked = prefs.satelliteEnabled
        swSubtleBorder.isChecked = prefs.subtleBorder
        swHaptics.isChecked = prefs.hapticsEnabled

        swBackTapEnabled.isChecked = prefs.backTapEnabled
        val thrProgress = ((prefs.backTapThreshold - 1.2f) / 0.1f).toInt().coerceIn(0, 68)
        sbBackTapThreshold.progress = thrProgress
        updateSensitivityLabel(prefs.backTapThreshold)

        spNormalDouble.setSelection(QuickActionType.entries.indexOf(prefs.actionNormalDouble).coerceAtLeast(0))
        spNormalTriple.setSelection(QuickActionType.entries.indexOf(prefs.actionNormalTriple).coerceAtLeast(0))
        spMediaDouble.setSelection(QuickActionType.entries.indexOf(prefs.actionMediaDouble).coerceAtLeast(0))
        spMediaTriple.setSelection(QuickActionType.entries.indexOf(prefs.actionMediaTriple).coerceAtLeast(0))
        spFullscreenDouble.setSelection(QuickActionType.entries.indexOf(prefs.actionFullscreenDouble).coerceAtLeast(0))
        spFullscreenTriple.setSelection(QuickActionType.entries.indexOf(prefs.actionFullscreenTriple).coerceAtLeast(0))
        spIslandLongPress.setSelection(QuickActionType.entries.indexOf(prefs.actionIslandLongPress).coerceAtLeast(0))

        swChargePulse.isChecked = prefs.chargePulseEnabled
        swBatteryAlerts.isChecked = prefs.batteryAlertsEnabled
        bindingUi = false
        updateGlobalBadge()
    }

    private fun updateSensitivityLabel(threshold: Float) {
        val level = when {
            threshold <= 2.3f -> "Alta"
            threshold <= 4.0f -> "Média"
            else -> "Baixa"
        }
        tvBackTapSensitivity.text = String.format(
            Locale.forLanguageTag("pt-BR"),
            "Limiar de impacto: %.1f m/s² (%s)",
            threshold,
            level
        )
    }

    private fun bindActionSpinner(spinner: Spinner, onSelected: (QuickActionType) -> Unit) {
        val labels = QuickActionType.allLabels()
        val adapter = ArrayAdapter(this, R.layout.item_spinner_selected, labels).apply {
            setDropDownViewResource(R.layout.item_spinner_dropdown)
        }
        spinner.adapter = adapter
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (bindingUi) return
                val chosen = QuickActionType.entries.getOrNull(position) ?: return
                onSelected(chosen)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun loadInstalledApps() {
        tvAppCount.text = "Carregando..."
        bgExecutor.execute {
            val pm = packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }

            val unique = linkedMapOf<String, AppRow>()
            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == packageName || unique.containsKey(pkg)) continue
                val label = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
                val icon = ri.loadIcon(pm)
                unique[pkg] = AppRow(
                    packageName = pkg,
                    label = label,
                    icon = icon,
                    notifAllowed = prefs.isNotifAllowed(pkg),
                    hideInApp = prefs.isAppHidden(pkg)
                )
            }

            val sorted = unique.values.sortedBy { it.label.lowercase() }
            runOnUiThread {
                appsLoaded = true
                appAdapter.submitList(sorted)
                tvAppCount.text = "${appAdapter.filteredCount()} apps"
            }
        }
    }

    override fun onSnapshotChanged(snapshot: IslandSnapshot) {
        updatePermissionBadges()

        val t = snapshot.timer
        tvTimerStatus.text = when {
            t.isRunning -> IslandTimerManager.formatRemaining(t.remainingMs)
            t.isPaused -> "${IslandTimerManager.formatRemaining(t.remainingMs)} (pausado)"
            else -> "Parado"
        }

        val b = snapshot.battery
        val power = if (b.hasPowerReading) String.format(Locale.forLanguageTag("pt-BR"), " · %.1f W (%.0f mA)", b.watts, b.currentMa) else ""
        tvBatteryTelemetry.text = String.format(
            Locale.forLanguageTag("pt-BR"),
            "Bateria: %d%% · %s%s · %.1f °C",
            b.level,
            b.plugLabel,
            power,
            b.tempC
        )

        val pkgInfo = if (snapshot.foregroundPackage.isNotBlank()) " · ${snapshot.foregroundPackage}" else ""
        tvContextTelemetry.text = "Contexto atual: ${snapshot.contextMode.label}$pkgInfo"

        tvTapMeter.text = String.format(
            Locale.forLanguageTag("pt-BR"),
            "Último pico Z: %.1f m/s² · Limiar atual: %.1f m/s²",
            snapshot.lastTapPeak,
            prefs.backTapThreshold
        )
    }

    private fun updatePermissionBadges() {
        val accOk = isAccessibilityEnabled() || IslandHub.currentSnapshot().accessibilityConnected
        val notifOk = isNotificationListenerEnabled() || IslandHub.currentSnapshot().notificationConnected
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val dndOk = nm?.isNotificationPolicyAccessGranted == true

        styleBadge(badgeAccessibility, accOk, getString(R.string.status_inactive))
        styleBadge(badgeNotification, notifOk, getString(R.string.status_inactive))
        styleBadge(badgeDnd, dndOk, getString(R.string.status_optional))
        updateGlobalBadge(accOk)
    }

    private fun updateGlobalBadge(accOk: Boolean = isAccessibilityEnabled() || IslandHub.currentSnapshot().accessibilityConnected) {
        val active = prefs.masterEnabled && accOk
        tvGlobalBadge.text = if (active) "ATIVO" else "OFF"
        tvGlobalBadge.setBackgroundResource(if (active) R.drawable.bg_chip_active else R.drawable.bg_chip_idle)
        tvGlobalBadge.setTextColor(
            ContextCompat.getColor(this, if (active) R.color.amoled_black else R.color.text_secondary)
        )
    }

    private fun styleBadge(badge: TextView, active: Boolean, inactiveText: String) {
        badge.text = if (active) getString(R.string.status_active) else inactiveText
        badge.setBackgroundResource(if (active) R.drawable.bg_chip_active else R.drawable.bg_chip_idle)
        badge.setTextColor(
            ContextCompat.getColor(this, if (active) R.color.amoled_black else R.color.text_secondary)
        )
    }

    private fun requireAccessibility(): Boolean {
        val ok = isAccessibilityEnabled() || IslandHub.currentSnapshot().accessibilityConnected
        if (!ok) {
            toast(getString(R.string.msg_enable_accessibility_first))
        }
        return ok
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = ComponentName(this, NoctisAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val expected = ComponentName(this, NoctisNotificationListener::class.java).flattenToString()
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private fun openSafeIntent(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: Exception) {
            toast("Não foi possível abrir esta tela de configuração.")
        }
    }

    private fun simpleSeekListener(onChanged: (Int) -> Unit): SeekBar.OnSeekBarChangeListener {
        return object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!bindingUi && fromUser) {
                    onChanged(progress)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
