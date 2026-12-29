package com.moraxyc.passportreader.mrz

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/**
 * Draws a translucent scrim with a horizontal cutout sized for the two-line TD3 MRZ strip.
 * Adapts proportions between portrait and landscape so the strip uses the long edge in landscape.
 */
internal class MrzOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val guideRect = RectF()
    private val scrimPath = Path()
    private val cornerRadius = 12f * density
    private val bracketLength = 22f * density
    private var locking = false

    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(148, 0, 0, 0)
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(140, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }

    private val bracketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
        strokeCap = Paint.Cap.ROUND
    }

    private val lineGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(110, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        pathEffect = DashPathEffect(floatArrayOf(6f * density, 6f * density), 0f)
    }

    fun getGuideRect(): RectF = RectF(guideRect)

    fun setLocking(active: Boolean) {
        if (locking == active) return
        locking = active
        bracketPaint.color = if (active) COLOR_LOCKING else Color.WHITE
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateGuideRect(w, h)
    }

    private fun updateGuideRect(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val isLandscape = w > h
        val guideW: Float
        val guideH: Float
        val verticalBias: Float
        if (isLandscape) {
            val horizontalMargin = (w * 0.08f).coerceAtLeast(32f * density)
            guideW = (w - 2f * horizontalMargin).coerceIn(1f, 760f * density)
            guideH = (guideW / 5.0f).coerceIn(72f * density, h * 0.34f)
            verticalBias = 0.48f
        } else {
            val horizontalMargin = 16f * density
            guideW = min(w - 2f * horizontalMargin, 520f * density).coerceAtLeast(1f)
            guideH = (guideW / 4.4f).coerceIn(76f * density, h * 0.28f)
            verticalBias = 0.46f
        }

        val left = (w - guideW) / 2f
        val top = (h - guideH) * verticalBias
        guideRect.set(left, top, left + guideW, top + guideH)

        scrimPath.reset()
        scrimPath.addRect(0f, 0f, w.toFloat(), h.toFloat(), Path.Direction.CW)
        scrimPath.addRoundRect(guideRect, cornerRadius, cornerRadius, Path.Direction.CCW)
        scrimPath.fillType = Path.FillType.EVEN_ODD
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (guideRect.isEmpty) return

        canvas.drawPath(scrimPath, scrimPaint)
        canvas.drawRoundRect(guideRect, cornerRadius, cornerRadius, borderPaint)

        // Two subtle horizontal alignment tracks for MRZ lines 1 and 2.
        val padX = 14f * density
        val line1Y = guideRect.top + guideRect.height() * 0.36f
        val line2Y = guideRect.top + guideRect.height() * 0.68f
        canvas.drawLine(guideRect.left + padX, line1Y, guideRect.right - padX, line1Y, lineGuidePaint)
        canvas.drawLine(guideRect.left + padX, line2Y, guideRect.right - padX, line2Y, lineGuidePaint)

        val l = guideRect.left
        val t = guideRect.top
        val r = guideRect.right
        val b = guideRect.bottom
        val len = bracketLength
        canvas.drawLine(l, t + len, l, t + cornerRadius / 2f, bracketPaint)
        canvas.drawLine(l + cornerRadius / 2f, t, l + len, t, bracketPaint)

        canvas.drawLine(r - len, t, r - cornerRadius / 2f, t, bracketPaint)
        canvas.drawLine(r, t + cornerRadius / 2f, r, t + len, bracketPaint)

        canvas.drawLine(l, b - len, l, b - cornerRadius / 2f, bracketPaint)
        canvas.drawLine(l + cornerRadius / 2f, b, l + len, b, bracketPaint)

        canvas.drawLine(r - len, b, r - cornerRadius / 2f, b, bracketPaint)
        canvas.drawLine(r, b - cornerRadius / 2f, r, b - len, bracketPaint)
    }

    companion object {
        private const val COLOR_LOCKING = 0xFF83D5CA.toInt()
    }
}
