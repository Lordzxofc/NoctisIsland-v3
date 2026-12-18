package com.lord.noctisisland.overlay

import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.lord.noctisisland.R
import com.lord.noctisisland.core.IslandEventType
import com.lord.noctisisland.core.IslandHub
import com.lord.noctisisland.core.IslandPrefs
import com.lord.noctisisland.core.IslandSnapshot
import com.lord.noctisisland.core.QuickActionType
import com.lord.noctisisland.features.IslandTimerManager
import com.lord.noctisisland.ui.MainActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class IslandPillView(
    context: Context,
    private val prefs: IslandPrefs,
    private val callbacks: Callbacks
) : LinearLayout(context) {

    interface Callbacks {
        fun onMainTap()
        fun onMainLongPress()
        fun onSatelliteTap()
        fun onSwipe(direction: Int)
        fun onOutsideTouch()
        fun onInputFocusRequested(needsFocus: Boolean)
        fun onQuickAction(action: QuickActionType)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val grayFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })

    private val mainCard = FrameLayout(context)
    private val satelliteCard = FrameLayout(context)
    private val satelliteIcon = ImageView(context)
    private val satelliteText = TextView(context)
    private val mainBg = GradientDrawable()
    private val satelliteBg = GradientDrawable()

    private var currentSnapshot: IslandSnapshot = IslandSnapshot()
    private var lastPrimaryRendered: IslandEventType? = null
    private var lastExpandedRendered: Boolean = false
    private var isSeeking = false
    private var replyBoxOpen = false

    // Live references for smooth ticker updates without rebuilding expanded layout
    private var mediaSeekBar: SeekBar? = null
    private var mediaPosLabel: TextView? = null
    private var mediaDurLabel: TextView? = null
    private var compactWave: WaveformView? = null

    private val mediaTickRunnable = object : Runnable {
        override fun run() {
            val snap = currentSnapshot
            val media = snap.media
            if (snap.isExpanded && snap.primary == IslandEventType.MEDIA && media != null && media.isPlaying && !isSeeking) {
                val pos = IslandHub.estimatedMediaPositionMs(media)
                mediaSeekBar?.let { sb ->
                    if (media.durationMs > 0L) {
                        sb.max = (media.durationMs / 1000L).toInt().coerceAtLeast(1)
                        sb.progress = (pos / 1000L).toInt().coerceIn(0, sb.max)
                    }
                }
                mediaPosLabel?.text = formatDuration(pos)
                mediaDurLabel?.text = if (media.durationMs > 0L) formatDuration(media.durationMs) else "--:--"
                mainHandler.postDelayed(this, 500L)
            }
        }
    }

    private val compactGestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                callbacks.onMainTap()
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                callbacks.onMainLongPress()
            }

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (abs(dx) > dp(28) && abs(dx) > abs(dy) * 1.2f) {
                    callbacks.onSwipe(if (dx > 0) 1 else -1)
                    return true
                }
                return false
            }
        }
    )

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        clipChildren = false
        clipToPadding = false
        setPadding(dp(8), dp(2), dp(8), dp(8))

        mainBg.shape = GradientDrawable.RECTANGLE
        mainBg.setColor(Color.BLACK)
        mainCard.background = mainBg
        mainCard.clipToPadding = false
        mainCard.clipChildren = true
        mainCard.elevation = dp(8).toFloat()

        satelliteBg.shape = GradientDrawable.RECTANGLE
        satelliteBg.setColor(Color.BLACK)
        satelliteBg.setStroke(dp(1), Color.parseColor("#303030"))
        satelliteCard.background = satelliteBg
        satelliteCard.elevation = dp(8).toFloat()

        val satContent = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        satelliteIcon.layoutParams = LayoutParams(dp(14), dp(14))
        satelliteIcon.scaleType = ImageView.ScaleType.FIT_CENTER
        satelliteIcon.imageTintList = ColorStateList.valueOf(Color.WHITE)

        satelliteText.apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            fontFeatureSettings = "tnum"
            setPadding(dp(3), 0, 0, 0)
            visibility = View.GONE
        }
        satContent.addView(satelliteIcon)
        satContent.addView(satelliteText)
        satelliteCard.addView(satContent, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
            Gravity.CENTER
        ))

        satelliteCard.setOnClickListener {
            bounceView(satelliteCard)
            callbacks.onSatelliteTap()
        }

        mainCard.setOnTouchListener { _, event ->
            if (!currentSnapshot.isExpanded) {
                compactGestureDetector.onTouchEvent(event)
                true
            } else {
                false
            }
        }

        addView(mainCard)
        val satLp = LayoutParams(LayoutParams.WRAP_CONTENT, dp(prefs.compactHeightDp)).apply {
            marginStart = dp(8)
        }
        satelliteCard.visibility = View.GONE
        addView(satelliteCard, satLp)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_OUTSIDE) {
            callbacks.onOutsideTouch()
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDetachedFromWindow() {
        mainHandler.removeCallbacks(mediaTickRunnable)
        compactWave?.setPlaying(false)
        super.onDetachedFromWindow()
    }

    fun render(snapshot: IslandSnapshot) {
        val stateChanged =
            snapshot.primary != lastPrimaryRendered || snapshot.isExpanded != lastExpandedRendered
        val prevExpanded = lastExpandedRendered

        currentSnapshot = snapshot
        lastPrimaryRendered = snapshot.primary
        lastExpandedRendered = snapshot.isExpanded

        if (!snapshot.isExpanded && prevExpanded && replyBoxOpen) {
            replyBoxOpen = false
            callbacks.onInputFocusRequested(false)
        }

        mainHandler.removeCallbacks(mediaTickRunnable)
        compactWave = null
        mediaSeekBar = null
        mediaPosLabel = null
        mediaDurLabel = null

        val primary = snapshot.primary
        val calibrationOnly = snapshot.isCalibrationMode && primary == null

        // Configure pill border & radius
        val baseRadius = if (snapshot.isExpanded) dp(26).toFloat() else dp(prefs.cornerRadiusDp).toFloat()
        mainBg.cornerRadius = baseRadius
        mainBg.setColor(Color.BLACK)

        when {
            snapshot.isCalibrationMode -> mainBg.setStroke(dp(1), Color.parseColor("#B0FFFFFF"))
            primary == IslandEventType.ALERT && snapshot.alert?.isCritical == true ->
                mainBg.setStroke(dp(1), Color.WHITE)
            prefs.subtleBorder -> mainBg.setStroke(dp(1), Color.parseColor("#2E2E2E"))
            else -> mainBg.setStroke(0, Color.TRANSPARENT)
        }

        if (calibrationOnly) {
            renderCalibrationPreview()
            satelliteCard.visibility = View.GONE
            if (stateChanged) bounceView(mainCard)
            return
        }

        if (primary == null) {
            mainCard.removeAllViews()
            satelliteCard.visibility = View.GONE
            return
        }

        if (snapshot.isExpanded) {
            satelliteCard.visibility = View.GONE
            renderExpanded(snapshot, primary)
        } else {
            renderCompact(snapshot, primary)
            renderSatellite(snapshot)
        }

        if (stateChanged) {
            bounceView(mainCard)
            if (satelliteCard.visibility == View.VISIBLE) {
                bounceView(satelliteCard)
            }
        }
    }

    private fun renderCalibrationPreview() {
        mainCard.removeAllViews()
        val w = dp(prefs.compactWidthDp)
        val h = dp(prefs.compactHeightDp)
        mainCard.layoutParams = LayoutParams(w, h)

        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(10), 0)
        }
        val dotL = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
        }
        val label = TextView(context).apply {
            text = "FURO"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val dotR = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
        }
        row.addView(dotL, LayoutParams(dp(5), dp(5)))
        row.addView(label)
        row.addView(dotR, LayoutParams(dp(5), dp(5)))
        mainCard.addView(row, FrameLayout.LayoutParams(w, h))
    }

    private fun renderCompact(snapshot: IslandSnapshot, primary: IslandEventType) {
        mainCard.removeAllViews()
        val minW = dp(prefs.compactWidthDp)
        val h = dp(prefs.compactHeightDp)

        val extraW = when (primary) {
            IslandEventType.NOTIFICATION -> dp(64)
            IslandEventType.CHARGING -> dp(52)
            IslandEventType.TIMER -> dp(58)
            IslandEventType.ALERT -> dp(72)
            IslandEventType.PEEK -> dp(68)
            IslandEventType.MEDIA -> dp(28)
            IslandEventType.QUICK_PANEL -> dp(30)
        }
        val pillW = (minW + extraW).coerceAtMost(maxScreenWidthPx() - dp(84))
        mainCard.layoutParams = LayoutParams(pillW, h)

        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), 0, dp(9), 0)
        }

        val leftSlot = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        }
        val centerSpacer = View(context).apply {
            // Leaves center area dark over the physical punch-hole camera
            layoutParams = LayoutParams(dp(34), h)
        }
        val rightSlot = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        }

        when (primary) {
            IslandEventType.MEDIA -> {
                val m = snapshot.media
                val artView = ImageView(context).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    val size = (h - dp(10)).coerceAtLeast(dp(16))
                    layoutParams = LayoutParams(size, size)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor("#1E1E1E"))
                    }
                    clipToOutline = true
                    outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
                    if (m?.albumArt != null) {
                        setImageBitmap(m.albumArt)
                        if (prefs.grayscaleArt) colorFilter = grayFilter else clearColorFilter()
                    } else {
                        setImageResource(R.drawable.ic_music)
                        imageTintList = ColorStateList.valueOf(Color.WHITE)
                        setPadding(dp(3), dp(3), dp(3), dp(3))
                    }
                }
                leftSlot.addView(artView)

                val wave = WaveformView(context).apply {
                    layoutParams = LayoutParams(dp(20), dp(14))
                    setPlaying(m?.isPlaying == true)
                }
                compactWave = wave
                rightSlot.addView(wave)
            }

            IslandEventType.NOTIFICATION -> {
                val n = snapshot.notification
                val icon = ImageView(context).apply {
                    layoutParams = LayoutParams(dp(16), dp(16))
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    if (n?.icon != null) {
                        setImageDrawable(n.icon)
                    } else {
                        setImageResource(R.drawable.ic_bell)
                    }
                    imageTintList = ColorStateList.valueOf(Color.WHITE)
                }
                leftSlot.addView(icon)

                val lbl = compactText(n?.appName?.take(10) ?: "Alerta")
                rightSlot.addView(lbl)
            }

            IslandEventType.CHARGING -> {
                val icon = makeIcon(R.drawable.ic_bolt, dp(15))
                leftSlot.addView(icon)
                val b = snapshot.battery
                val txt = if (b.hasPowerReading) {
                    String.format(Locale.US, "%.0f%% · %.0fW", b.level.toFloat(), b.watts)
                } else {
                    "${b.level}%"
                }
                rightSlot.addView(compactText(txt, tabular = true))
            }

            IslandEventType.TIMER -> {
                val icon = makeIcon(R.drawable.ic_timer, dp(15))
                leftSlot.addView(icon)
                rightSlot.addView(compactText(IslandTimerManager.formatRemaining(snapshot.timer.remainingMs), tabular = true))
            }

            IslandEventType.ALERT -> {
                val iconRes = if (snapshot.alert?.isTimerDone == true) R.drawable.ic_timer else R.drawable.ic_battery_alert
                leftSlot.addView(makeIcon(iconRes, dp(15)))
                rightSlot.addView(compactText(snapshot.alert?.title?.take(11) ?: "Aviso"))
            }

            IslandEventType.PEEK -> {
                leftSlot.addView(compactText(timeFormat.format(Date()), tabular = true))
                val b = snapshot.battery
                val bolt = if (b.isCharging) "⚡" else ""
                rightSlot.addView(compactText("${b.level}%$bolt", tabular = true))
            }

            IslandEventType.QUICK_PANEL -> {
                leftSlot.addView(makeIcon(R.drawable.ic_settings, dp(14)))
                rightSlot.addView(compactText("Atalhos"))
            }
        }

        row.addView(leftSlot)
        row.addView(centerSpacer)
        row.addView(rightSlot)
        mainCard.addView(row, FrameLayout.LayoutParams(pillW, h))
    }

    private fun renderSatellite(snapshot: IslandSnapshot) {
        val secondary = snapshot.secondary
        if (secondary == null || !prefs.satelliteEnabled) {
            satelliteCard.visibility = View.GONE
            return
        }
        val h = dp(prefs.compactHeightDp)
        satelliteBg.cornerRadius = h * 0.5f
        satelliteCard.layoutParams = (satelliteCard.layoutParams as LayoutParams).apply {
            height = h
            width = if (secondary == IslandEventType.TIMER) LayoutParams.WRAP_CONTENT else h
            marginStart = dp(8)
        }
        satelliteCard.visibility = View.VISIBLE

        when (secondary) {
            IslandEventType.MEDIA -> {
                satelliteIcon.setImageResource(R.drawable.ic_music)
                satelliteText.visibility = View.GONE
            }
            IslandEventType.TIMER -> {
                satelliteIcon.setImageResource(R.drawable.ic_timer)
                satelliteText.text = IslandTimerManager.formatRemaining(snapshot.timer.remainingMs)
                satelliteText.visibility = View.VISIBLE
            }
            IslandEventType.NOTIFICATION -> {
                satelliteIcon.setImageResource(R.drawable.ic_bell)
                satelliteText.visibility = View.GONE
            }
            IslandEventType.CHARGING -> {
                satelliteIcon.setImageResource(R.drawable.ic_bolt)
                satelliteText.visibility = View.GONE
            }
            IslandEventType.ALERT -> {
                satelliteIcon.setImageResource(R.drawable.ic_battery_alert)
                satelliteText.visibility = View.GONE
            }
            IslandEventType.PEEK -> {
                satelliteIcon.setImageResource(R.drawable.ic_bolt)
                satelliteText.visibility = View.GONE
            }
            IslandEventType.QUICK_PANEL -> {
                satelliteIcon.setImageResource(R.drawable.ic_settings)
                satelliteText.visibility = View.GONE
            }
        }
    }

    private fun renderExpanded(snapshot: IslandSnapshot, primary: IslandEventType) {
        mainCard.removeAllViews()
        val widthPx = (maxScreenWidthPx() - dp(28)).coerceAtMost(dp(356))
        mainCard.layoutParams = LayoutParams(widthPx, LayoutParams.WRAP_CONTENT)

        val container = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        when (primary) {
            IslandEventType.MEDIA -> buildExpandedMedia(container, snapshot)
            IslandEventType.NOTIFICATION -> buildExpandedNotification(container, snapshot)
            IslandEventType.QUICK_PANEL -> buildExpandedQuickPanel(container, snapshot)
            IslandEventType.TIMER -> buildExpandedTimer(container, snapshot)
            IslandEventType.CHARGING -> buildExpandedBattery(container, snapshot)
            IslandEventType.ALERT -> buildExpandedAlert(container, snapshot)
            IslandEventType.PEEK -> buildExpandedPeek(container, snapshot)
        }

        mainCard.addView(container, FrameLayout.LayoutParams(widthPx, FrameLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun buildExpandedMedia(root: LinearLayout, snapshot: IslandSnapshot) {
        val m = snapshot.media ?: run {
            root.addView(subText("Nenhuma mídia ativa."))
            return
        }

        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener {
                try {
                    m.sessionActivity?.send()
                    IslandHub.setExpanded(false)
                } catch (_: Exception) {
                }
            }
        }

        val art = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#1D1D1D"))
            }
            clipToOutline = true
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            if (m.albumArt != null) {
                setImageBitmap(m.albumArt)
                if (prefs.grayscaleArt) colorFilter = grayFilter else clearColorFilter()
            } else {
                setImageResource(R.drawable.ic_music)
                imageTintList = ColorStateList.valueOf(Color.WHITE)
                setPadding(dp(10), dp(10), dp(10), dp(10))
            }
        }
        header.addView(art, LayoutParams(dp(46), dp(46)))

        val metaCol = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(12)
                marginEnd = dp(8)
            }
        }
        metaCol.addView(titleText(m.title))
        if (m.artist.isNotBlank()) metaCol.addView(subText(m.artist))
        header.addView(metaCol)

        val closeBtn = makeActionIconButton(R.drawable.ic_close) {
            IslandHub.setExpanded(false)
        }
        header.addView(closeBtn)
        root.addView(header)

        // Progress bar
        val pos = IslandHub.estimatedMediaPositionMs(m)
        val dur = m.durationMs
        val sb = SeekBar(context).apply {
            max = if (dur > 0L) (dur / 1000L).toInt().coerceAtLeast(1) else 100
            progress = if (dur > 0L) (pos / 1000L).toInt().coerceIn(0, max) else 0
            progressTintList = ColorStateList.valueOf(Color.WHITE)
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#333333"))
            isEnabled = dur > 0L
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        mediaPosLabel?.text = formatDuration(progress * 1000L)
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {
                    isSeeking = true
                }
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    isSeeking = false
                    seekBar?.let {
                        IslandHub.mediaBridge?.seekTo(it.progress * 1000L)
                    }
                }
            })
        }
        mediaSeekBar = sb
        val sbLp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        }
        root.addView(sb, sbLp)

        val timesRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
        }
        val posTv = tinyTabular(formatDuration(pos)).apply {
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val durTv = tinyTabular(if (dur > 0L) formatDuration(dur) else "--:--").apply {
            gravity = Gravity.END
        }
        mediaPosLabel = posTv
        mediaDurLabel = durTv
        timesRow.addView(posTv)
        timesRow.addView(durTv)
        root.addView(timesRow)

        // Transport + inline speaker volume controls
        val controls = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        controls.addView(makeActionIconButton(R.drawable.ic_volume_down) {
            IslandHub.serviceBridge?.adjustMediaVolume(-1)
        })
        controls.addView(spacerWeight())
        controls.addView(makeActionIconButton(R.drawable.ic_prev) {
            IslandHub.mediaBridge?.previous()
        })
        controls.addView(makeActionIconButton(if (m.isPlaying) R.drawable.ic_pause else R.drawable.ic_play, filled = true) {
            IslandHub.mediaBridge?.playPause()
        }.apply {
            layoutParams = LayoutParams(dp(44), dp(44)).apply {
                marginStart = dp(10)
                marginEnd = dp(10)
            }
        })
        controls.addView(makeActionIconButton(R.drawable.ic_next) {
            IslandHub.mediaBridge?.next()
        })
        controls.addView(spacerWeight())
        controls.addView(makeActionIconButton(R.drawable.ic_volume_up) {
            IslandHub.serviceBridge?.adjustMediaVolume(1)
        })
        root.addView(controls)

        if (m.isPlaying) {
            mainHandler.postDelayed(mediaTickRunnable, 500L)
        }
    }

    private fun buildExpandedNotification(root: LinearLayout, snapshot: IslandSnapshot) {
        val n = snapshot.notification ?: return
        val locked = keyguardManager?.isKeyguardLocked == true && prefs.privacyOnLockscreen

        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val icon = ImageView(context).apply {
            layoutParams = LayoutParams(dp(24), dp(24))
            if (n.icon != null) setImageDrawable(n.icon) else setImageResource(R.drawable.ic_bell)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
        }
        header.addView(icon)

        val appLbl = TextView(context).apply {
            text = n.appName.uppercase(Locale.getDefault())
            setTextColor(Color.parseColor("#9A9A9A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            letterSpacing = 0.06f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8)
            }
        }
        header.addView(appLbl)
        header.addView(makeActionIconButton(R.drawable.ic_close) {
            IslandHub.setExpanded(false)
        })
        root.addView(header)

        root.addView(titleText(if (locked) "Notificação oculta" else n.title).apply {
            setPadding(0, dp(4), 0, dp(2))
            maxLines = 2
        })
        val body = if (locked) "Desbloqueie para ler o conteúdo." else n.text
        if (body.isNotBlank()) {
            root.addView(subText(body).apply {
                maxLines = 3
            })
        }

        val btnRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }

        btnRow.addView(pillButton("Abrir", primary = true) {
            try {
                n.contentIntent?.send()
            } catch (_: Exception) {
            }
            IslandHub.setExpanded(false)
        }, LayoutParams(0, dp(36), 1f))

        val extraLabel = n.extraActionLabel
        val extraIntent = n.extraActionIntent
        if (!locked && !extraLabel.isNullOrBlank() && extraIntent != null) {
            btnRow.addView(pillButton(extraLabel.take(14), primary = false) {
                try {
                    extraIntent.send()
                } catch (_: Exception) {
                }
                IslandHub.removeNotification(n.key)
                IslandHub.setExpanded(false)
            }, LayoutParams(0, dp(36), 1f).apply {
                marginStart = dp(6)
            })
        }

        val replyAction = n.replyAction
        if (!locked && replyAction != null) {
            btnRow.addView(pillButton("Responder", primary = false) {
                replyBoxOpen = !replyBoxOpen
                callbacks.onInputFocusRequested(replyBoxOpen)
                render(currentSnapshot)
            }, LayoutParams(0, dp(36), 1f).apply {
                marginStart = dp(6)
            })
        }
        root.addView(btnRow)

        if (!locked && replyAction != null && replyBoxOpen) {
            val replyRow = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(10), 0, 0)
            }
            val et = EditText(context).apply {
                hint = "Escreva sua resposta..."
                setHintTextColor(Color.parseColor("#707070"))
                setTextColor(Color.WHITE)
                textSize = 13f
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                imeOptions = EditorInfo.IME_ACTION_SEND
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(Color.parseColor("#181818"))
                    setStroke(dp(1), Color.parseColor("#353535"))
                }
                setPadding(dp(12), dp(8), dp(12), dp(8))
            }
            val sendFn = {
                val msg = et.text?.toString()?.trim().orEmpty()
                if (msg.isNotEmpty()) {
                    sendRemoteReply(replyAction.pendingIntent, replyAction.remoteInput, msg)
                    replyBoxOpen = false
                    hideKeyboard(et)
                    callbacks.onInputFocusRequested(false)
                    IslandHub.removeNotification(n.key)
                    IslandHub.setExpanded(false)
                }
            }
            et.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    sendFn()
                    true
                } else false
            }

            replyRow.addView(et, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            val sendBtn = makeActionIconButton(R.drawable.ic_send, filled = true) { sendFn() }
            replyRow.addView(sendBtn, LayoutParams(dp(38), dp(38)).apply { marginStart = dp(6) })
            root.addView(replyRow)

            et.postDelayed({
                et.requestFocus()
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT)
            }, 80L)
        }
    }

    private fun buildExpandedQuickPanel(root: LinearLayout, snapshot: IslandSnapshot) {
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(context).apply {
            text = "PAINEL RÁPIDO · ${timeFormat.format(Date())}"
            setTextColor(Color.parseColor("#B0B0B0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            fontFeatureSettings = "tnum"
            letterSpacing = 0.06f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        header.addView(title)
        header.addView(pillButton("App", primary = false) {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            context.startActivity(intent)
            IslandHub.closeQuickPanel()
        }, LayoutParams(dp(56), dp(30)).apply { marginEnd = dp(6) })
        header.addView(makeActionIconButton(R.drawable.ic_close) {
            IslandHub.closeQuickPanel()
        })
        root.addView(header)

        // Row 1
        val row1 = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        row1.addView(quickTile(R.drawable.ic_flashlight, "Lanterna", snapshot.isTorchOn) {
            callbacks.onQuickAction(QuickActionType.TORCH)
        }, LayoutParams(0, dp(52), 1f))
        row1.addView(quickTile(R.drawable.ic_screenshot, "Print", false) {
            callbacks.onQuickAction(QuickActionType.SCREENSHOT)
        }, LayoutParams(0, dp(52), 1f).apply { marginStart = dp(6) })
        row1.addView(quickTile(
            if (snapshot.ringerModeLabel == "Silencioso") R.drawable.ic_bell_off else R.drawable.ic_bell,
            snapshot.ringerModeLabel,
            snapshot.ringerModeLabel != "Som"
        ) {
            callbacks.onQuickAction(QuickActionType.TOGGLE_RINGER)
        }, LayoutParams(0, dp(52), 1f).apply { marginStart = dp(6) })
        root.addView(row1)

        // Row 2
        val row2 = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(0, dp(6), 0, 0)
        }
        row2.addView(quickTile(R.drawable.ic_lock, "Bloquear", false) {
            IslandHub.closeQuickPanel()
            callbacks.onQuickAction(QuickActionType.LOCK_SCREEN)
        }, LayoutParams(0, dp(52), 1f))
        row2.addView(quickTile(R.drawable.ic_timer, if (snapshot.timer.isActive) "Parar Timer" else "Timer +5m", snapshot.timer.isActive) {
            callbacks.onQuickAction(QuickActionType.TIMER_5M)
        }, LayoutParams(0, dp(52), 1f).apply { marginStart = dp(6) })
        row2.addView(quickTile(R.drawable.ic_music, "Play/Pause", snapshot.media?.isPlaying == true) {
            callbacks.onQuickAction(QuickActionType.MEDIA_PLAY_PAUSE)
        }, LayoutParams(0, dp(52), 1f).apply { marginStart = dp(6) })
        root.addView(row2)
    }

    private fun buildExpandedTimer(root: LinearLayout, snapshot: IslandSnapshot) {
        val t = snapshot.timer
        val top = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(makeIcon(R.drawable.ic_timer, dp(18)))
        val bigTime = TextView(context).apply {
            text = IslandTimerManager.formatRemaining(t.remainingMs)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            fontFeatureSettings = "tnum"
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) }
        }
        top.addView(bigTime)
        top.addView(makeActionIconButton(R.drawable.ic_close) {
            IslandHub.setExpanded(false)
        })
        root.addView(top)

        val progress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            val pct = if (t.totalMs > 0L) ((t.remainingMs.toDouble() / t.totalMs.toDouble()) * 1000.0).toInt() else 0
            this.progress = pct.coerceIn(0, 1000)
            progressTintList = ColorStateList.valueOf(Color.WHITE)
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#2A2A2A"))
        }
        root.addView(progress, LayoutParams(LayoutParams.MATCH_PARENT, dp(4)).apply {
            topMargin = dp(10)
            bottomMargin = dp(10)
        })

        val row = LinearLayout(context).apply { orientation = HORIZONTAL }
        row.addView(pillButton(if (t.isPaused) "Retomar" else "Pausar", primary = false) {
            IslandHub.serviceBridge?.togglePauseTimer()
        }, LayoutParams(0, dp(36), 1f))
        row.addView(pillButton("+1 min", primary = false) {
            IslandHub.serviceBridge?.startTimer(60_000L)
        }, LayoutParams(0, dp(36), 1f).apply { marginStart = dp(6) })
        row.addView(pillButton("Parar", primary = true) {
            IslandHub.serviceBridge?.stopTimer()
            IslandHub.setExpanded(false)
        }, LayoutParams(0, dp(36), 1f).apply { marginStart = dp(6) })
        root.addView(row)
    }

    private fun buildExpandedBattery(root: LinearLayout, snapshot: IslandSnapshot) {
        val b = snapshot.battery
        val top = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(makeIcon(R.drawable.ic_bolt, dp(22)))
        val pct = TextView(context).apply {
            text = "${b.level}%"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            fontFeatureSettings = "tnum"
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) }
        }
        top.addView(pct)
        val wattsStr = if (b.hasPowerReading) String.format(Locale.US, "%.1f W", b.watts) else b.plugLabel
        val wTv = TextView(context).apply {
            text = wattsStr
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            fontFeatureSettings = "tnum"
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        top.addView(wTv)
        top.addView(makeActionIconButton(R.drawable.ic_close) {
            IslandHub.setExpanded(false)
        }.apply {
            layoutParams = LayoutParams(dp(30), dp(30)).apply { marginStart = dp(6) }
        })
        root.addView(top)

        val pb = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = b.level.coerceIn(0, 100)
            progressTintList = ColorStateList.valueOf(Color.WHITE)
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#2A2A2A"))
        }
        root.addView(pb, LayoutParams(LayoutParams.MATCH_PARENT, dp(4)).apply {
            topMargin = dp(10)
            bottomMargin = dp(8)
        })

        val maStr = if (b.hasPowerReading) String.format(Locale.US, "%.0f mA · ", b.currentMa) else ""
        val detail = String.format(Locale.US, "%s%.1f °C · %s", maStr, b.tempC, b.plugLabel)
        root.addView(subText(detail))
    }

    private fun buildExpandedAlert(root: LinearLayout, snapshot: IslandSnapshot) {
        val a = snapshot.alert ?: return
        val top = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(makeIcon(if (a.isTimerDone) R.drawable.ic_timer else R.drawable.ic_battery_alert, dp(22)))
        val col = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) }
        }
        col.addView(titleText(a.title))
        col.addView(subText(a.subtitle))
        top.addView(col)
        root.addView(top)

        root.addView(pillButton("OK", primary = true) {
            IslandHub.serviceBridge?.dismissAlertOrTimer()
        }, LayoutParams(LayoutParams.MATCH_PARENT, dp(36)).apply { topMargin = dp(10) })
    }

    private fun buildExpandedPeek(root: LinearLayout, snapshot: IslandSnapshot) {
        val b = snapshot.battery
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val clock = TextView(context).apply {
            text = timeFormat.format(Date())
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            fontFeatureSettings = "tnum"
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        row.addView(clock)
        val info = TextView(context).apply {
            text = String.format(Locale.US, "%d%% · %.1f °C · %s", b.level, b.tempC, snapshot.ringerModeLabel)
            setTextColor(Color.parseColor("#B0B0B0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            fontFeatureSettings = "tnum"
        }
        row.addView(info)
        row.addView(makeActionIconButton(R.drawable.ic_close) {
            IslandHub.setExpanded(false)
        }.apply {
            layoutParams = LayoutParams(dp(30), dp(30)).apply { marginStart = dp(6) }
        })
        root.addView(row)
    }

    private fun sendRemoteReply(pendingIntent: PendingIntent, remoteInput: RemoteInput, message: String) {
        try {
            val fillIn = Intent()
            val bundle = Bundle().apply {
                putCharSequence(remoteInput.resultKey, message)
            }
            RemoteInput.addResultsToIntent(arrayOf(remoteInput), fillIn, bundle)
            pendingIntent.send(context, 0, fillIn)
            Toast.makeText(context, R.string.msg_reply_sent, Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(context, R.string.msg_reply_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun hideKeyboard(view: View) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun quickTile(iconRes: Int, label: String, active: Boolean, onClick: () -> Unit): LinearLayout {
        return LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(if (active) Color.WHITE else Color.parseColor("#181818"))
                if (!active) setStroke(dp(1), Color.parseColor("#2E2E2E"))
            }
            val icon = ImageView(context).apply {
                setImageResource(iconRes)
                imageTintList = ColorStateList.valueOf(if (active) Color.BLACK else Color.WHITE)
            }
            val tv = TextView(context).apply {
                text = label
                setTextColor(if (active) Color.BLACK else Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(2), dp(2), dp(2), 0)
            }
            addView(icon, LayoutParams(dp(18), dp(18)))
            addView(tv)
            setOnClickListener {
                bounceView(this)
                onClick()
            }
        }
    }

    private fun pillButton(label: String, primary: Boolean, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(if (primary) Color.BLACK else Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(if (primary) Color.WHITE else Color.parseColor("#1A1A1A"))
                if (!primary) setStroke(dp(1), Color.parseColor("#323232"))
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makeActionIconButton(iconRes: Int, filled: Boolean = false, onClick: () -> Unit): ImageView {
        return ImageView(context).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            imageTintList = ColorStateList.valueOf(if (filled) Color.BLACK else Color.WHITE)
            val pad = dp(if (filled) 10 else 6)
            setPadding(pad, pad, pad, pad)
            layoutParams = LayoutParams(dp(34), dp(34))
            if (filled) {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.WHITE)
                }
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makeIcon(iconRes: Int, sizePx: Int): ImageView {
        return ImageView(context).apply {
            setImageResource(iconRes)
            layoutParams = LayoutParams(sizePx, sizePx)
            scaleType = ImageView.ScaleType.FIT_CENTER
            imageTintList = ColorStateList.valueOf(Color.WHITE)
        }
    }

    private fun compactText(str: String, tabular: Boolean = false): TextView {
        return TextView(context).apply {
            text = str
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            if (tabular) fontFeatureSettings = "tnum"
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
    }

    private fun titleText(str: String): TextView {
        return TextView(context).apply {
            text = str
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
    }

    private fun subText(str: String): TextView {
        return TextView(context).apply {
            text = str
            setTextColor(Color.parseColor("#A0A0A0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
    }

    private fun tinyTabular(str: String): TextView {
        return TextView(context).apply {
            text = str
            setTextColor(Color.parseColor("#8A8A8A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            fontFeatureSettings = "tnum"
        }
    }

    private fun spacerWeight(): View = View(context).apply {
        layoutParams = LayoutParams(0, 1, 1f)
    }

    private fun bounceView(view: View) {
        view.scaleX = 0.92f
        view.scaleY = 0.92f
        SpringAnimation(view, DynamicAnimation.SCALE_X, 1f).apply {
            spring = SpringForce(1f).setStiffness(SpringForce.STIFFNESS_MEDIUM).setDampingRatio(0.65f)
            start()
        }
        SpringAnimation(view, DynamicAnimation.SCALE_Y, 1f).apply {
            spring = SpringForce(1f).setStiffness(SpringForce.STIFFNESS_MEDIUM).setDampingRatio(0.65f)
            start()
        }
    }

    private fun formatDuration(ms: Long): String {
        val total = (ms / 1000L).coerceAtLeast(0L)
        val m = total / 60L
        val s = total % 60L
        return String.format(Locale.US, "%d:%02d", m, s)
    }

    private fun maxScreenWidthPx(): Int {
        val dm = context.resources.displayMetrics
        return dm.widthPixels.coerceAtLeast(dp(320))
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density + 0.5f).toInt()
}
