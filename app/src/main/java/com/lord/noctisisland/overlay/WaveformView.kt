package com.lord.noctisisland.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import kotlin.math.sin

class WaveformView(context: Context) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val rect = RectF()
    private var animating = false
    private val phases = floatArrayOf(0.0f, 1.4f, 2.7f, 4.1f)
    private val speeds = floatArrayOf(0.009f, 0.012f, 0.008f, 0.011f)

    fun setPlaying(playing: Boolean) {
        if (animating == playing) return
        animating = playing
        if (playing) {
            postInvalidateOnAnimation()
        } else {
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        animating = false
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val barCount = 4
        val gap = w * 0.10f
        val barWidth = (w - gap * (barCount - 1)) / barCount
        val now = SystemClock.uptimeMillis().toFloat()

        for (i in 0 until barCount) {
            val fraction = if (animating) {
                val wave = (sin(now * speeds[i] + phases[i]) + 1f) * 0.5f
                0.28f + 0.68f * wave
            } else {
                0.28f + (i % 2) * 0.14f
            }
            val barH = (h * fraction).coerceAtLeast(barWidth)
            val left = i * (barWidth + gap)
            val top = (h - barH) * 0.5f
            rect.set(left, top, left + barWidth, top + barH)
            canvas.drawRoundRect(rect, barWidth * 0.5f, barWidth * 0.5f, paint)
        }

        if (animating && isAttachedToWindow && visibility == VISIBLE) {
            postInvalidateOnAnimation()
        }
    }
}
