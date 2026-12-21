package com.aum.nothingioslauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs

class FocusOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var showGrid: Boolean = true
        set(value) { field = value; invalidate() }

    var cinematicLetterbox: Boolean = false
        set(value) { field = value; invalidate() }

    var panoGuideActive: Boolean = false
        set(value) { field = value; invalidate() }

    var panoProgress: Float = 0f
        set(value) { field = value.coerceIn(0f, 1f); invalidate() }

    var panoTiltOffsetPx: Float = 0f
        set(value) { field = value.coerceIn(-45f, 45f); invalidate() }

    var rollDegrees: Float = 0f
        set(value) { field = value; invalidate() }

    private var focusX: Float = -1f
    private var focusY: Float = -1f
    private var focusVisible: Boolean = false
    private var exposureNorm: Float = 0.5f // 0..1

    private val hideFocusRunnable = Runnable {
        focusVisible = false
        invalidate()
    }

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(80, 255, 255, 255)
        strokeWidth = 1.5f
    }

    private val focusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFD60A")
        style = Paint.Style.STROKE
        strokeWidth = 3.2f
    }

    private val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFD60A")
        style = Paint.Style.FILL
    }

    private val levelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 255, 255, 255)
        strokeWidth = 2.5f
    }

    private val cinemaPaint = Paint().apply {
        color = Color.argb(230, 0, 0, 0)
        style = Paint.Style.FILL
    }

    private val panoStripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(145, 0, 0, 0)
        style = Paint.Style.FILL
    }

    private val panoLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFD60A")
        strokeWidth = 3f
    }

    private val panoArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 44f
        textAlign = Paint.Align.CENTER
    }

    fun showFocusAt(x: Float, y: Float, evNorm: Float) {
        focusX = x
        focusY = y
        exposureNorm = evNorm.coerceIn(0f, 1f)
        focusVisible = true
        removeCallbacks(hideFocusRunnable)
        postDelayed(hideFocusRunnable, 3000L)
        invalidate()
    }

    fun updateExposureVisual(evNorm: Float) {
        exposureNorm = evNorm.coerceIn(0f, 1f)
        if (focusVisible) {
            removeCallbacks(hideFocusRunnable)
            postDelayed(hideFocusRunnable, 2500L)
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // 1. 3x3 Rule-of-Thirds Grid
        if (showGrid && !panoGuideActive) {
            canvas.drawLine(w / 3f, 0f, w / 3f, h, gridPaint)
            canvas.drawLine(2f * w / 3f, 0f, 2f * w / 3f, h, gridPaint)
            canvas.drawLine(0f, h / 3f, w, h / 3f, gridPaint)
            canvas.drawLine(0f, 2f * h / 3f, w, 2f * h / 3f, gridPaint)
        }

        // 2. Horizon Level Indicator (turns yellow when level within 1.5 deg)
        if (!panoGuideActive && abs(rollDegrees) < 25f) {
            val isLevel = abs(rollDegrees) <= 1.5f
            levelPaint.color = if (isLevel) Color.parseColor("#FFD60A") else Color.argb(150, 255, 255, 255)
            val cx = w / 2f
            val cy = h / 2f
            canvas.save()
            canvas.rotate(-rollDegrees, cx, cy)
            canvas.drawLine(cx - 56f, cy, cx - 18f, cy, levelPaint)
            canvas.drawLine(cx + 18f, cy, cx + 56f, cy, levelPaint)
            canvas.restore()
        }

        // 3. 2.39:1 Cinematic Anamorphic Letterbox Guides
        if (cinematicLetterbox) {
            val barH = (h * 0.14f)
            canvas.drawRect(0f, 0f, w, barH, cinemaPaint)
            canvas.drawRect(0f, h - barH, w, h, cinemaPaint)
        }

        // 4. Panorama Horizontal Guide Strip
        if (panoGuideActive) {
            val stripH = 110f
            val top = h / 2f - stripH / 2f
            val bottom = h / 2f + stripH / 2f
            val margin = 36f
            canvas.drawRoundRect(RectF(margin, top, w - margin, bottom), 16f, 16f, panoStripPaint)
            canvas.drawLine(margin + 12f, h / 2f, w - margin - 12f, h / 2f, panoLinePaint)

            val arrowX = margin + 44f + (w - 2f * margin - 88f) * panoProgress
            val arrowY = h / 2f + panoTiltOffsetPx + 15f
            canvas.drawText("→", arrowX, arrowY, panoArrowPaint)
        }

        // 5. Iconic iOS Yellow Focus Square + Exposure Sun Slider
        if (focusVisible && focusX >= 0f && focusY >= 0f) {
            val boxHalf = 68f
            val rect = RectF(focusX - boxHalf, focusY - boxHalf, focusX + boxHalf, focusY + boxHalf)
            canvas.drawRect(rect, focusPaint)

            // Small inner ticks on the 4 edges like iOS Camera
            val tick = 10f
            canvas.drawLine(focusX, rect.top, focusX, rect.top + tick, focusPaint)
            canvas.drawLine(focusX, rect.bottom - tick, focusX, rect.bottom, focusPaint)
            canvas.drawLine(rect.left, focusY, rect.left + tick, focusY, focusPaint)
            canvas.drawLine(rect.right - tick, focusY, rect.right, focusY, focusPaint)

            // EV sun slider on right side of focus box
            val sliderX = if (rect.right + 44f < w) rect.right + 32f else rect.left - 32f
            val sliderTop = focusY - 82f
            val sliderBottom = focusY + 82f
            canvas.drawLine(sliderX, sliderTop, sliderX, sliderBottom, focusPaint)
            val sunY = sliderBottom - (exposureNorm * (sliderBottom - sliderTop))
            canvas.drawCircle(sliderX, sunY, 12f, sunPaint)
        }
    }
}
