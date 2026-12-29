package com.moraxyc.passportreader.mrz

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * Lightweight pan/zoom image viewport used as a fallback when automatic MRZ detection
 * on a gallery photo fails, letting the user align the MRZ lines with the overlay cutout.
 */
internal class MrzPhotoCropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private var bitmap: Bitmap? = null
    private val imageMatrix = Matrix()
    private val inverseMatrix = Matrix()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val matrixValues = FloatArray(9)
    private var minScale = 0.5f
    private var maxScale = 8f
    private var lastX = 0f
    private var lastY = 0f
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val bmp = bitmap ?: return false
                val current = currentScale()
                val target = (current * detector.scaleFactor).coerceIn(minScale, maxScale)
                val factor = target / current
                imageMatrix.postScale(factor, factor, detector.focusX, detector.focusY)
                constrainTranslation(bmp)
                invalidate()
                return true
            }
        },
    )

    val hasPhoto get() = bitmap != null

    fun rotate() {
        bitmap?.let { setBitmap(rotateBitmap(it, 90)) }
    }

    fun setBitmap(newBitmap: Bitmap?) {
        if (bitmap !== newBitmap) bitmap?.recycle()
        bitmap = newBitmap
        fitBitmap()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fitBitmap()
    }

    private fun fitBitmap() {
        val bmp = bitmap ?: return
        if (width <= 0 || height <= 0) return
        val scaleX = width.toFloat() / bmp.width
        val scaleY = height.toFloat() / bmp.height
        val fitScale = min(scaleX, scaleY)
        minScale = fitScale * 0.5f
        maxScale = max(fitScale * 8f, 4f)
        val dx = (width - bmp.width * fitScale) / 2f
        val dy = (height - bmp.height * fitScale) / 2f
        imageMatrix.reset()
        imageMatrix.postScale(fitScale, fitScale)
        imageMatrix.postTranslate(dx, dy)
    }

    private fun currentScale(): Float {
        imageMatrix.getValues(matrixValues)
        return matrixValues[Matrix.MSCALE_X]
    }

    private fun constrainTranslation(bmp: Bitmap) {
        val bounds = RectF(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat())
        imageMatrix.mapRect(bounds)
        val marginX = width * 0.25f
        val marginY = height * 0.25f
        var dx = 0f
        var dy = 0f
        if (bounds.right < marginX) dx = marginX - bounds.right
        if (bounds.left > width - marginX) dx = (width - marginX) - bounds.left
        if (bounds.bottom < marginY) dy = marginY - bounds.bottom
        if (bounds.top > height - marginY) dy = (height - marginY) - bounds.top
        if (dx != 0f || dy != 0f) {
            imageMatrix.postTranslate(dx, dy)
        }
    }

    fun cropRegion(overlayRectInView: RectF): Bitmap? {
        val bmp = bitmap ?: return null
        if (!imageMatrix.invert(inverseMatrix)) return null
        val mapped = RectF(overlayRectInView)
        inverseMatrix.mapRect(mapped)
        val left = mapped.left.toInt().coerceIn(0, bmp.width - 1)
        val top = mapped.top.toInt().coerceIn(0, bmp.height - 1)
        val right = mapped.right.toInt().coerceIn(left + 1, bmp.width)
        val bottom = mapped.bottom.toInt().coerceIn(top + 1, bmp.height)
        val region = Bitmap.createBitmap(bmp, left, top, right - left, bottom - top)
        // A full-size crop may alias the displayed bitmap. OCR owns and recycles its copy.
        return if (region === bmp) bmp.copy(Bitmap.Config.ARGB_8888, false) else region
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = bitmap ?: return
        canvas.drawBitmap(bmp, imageMatrix, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val bmp = bitmap ?: return false
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                lastX = event.x
                lastY = event.y
            }
            MotionEvent.ACTION_MOVE -> {
                if (!scaleDetector.isInProgress) {
                    val idx = event.findPointerIndex(activePointerId)
                    if (idx >= 0) {
                        val x = event.getX(idx)
                        val y = event.getY(idx)
                        imageMatrix.postTranslate(x - lastX, y - lastY)
                        constrainTranslation(bmp)
                        lastX = x
                        lastY = y
                        invalidate()
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val pointerIndex = event.actionIndex
                if (event.getPointerId(pointerIndex) == activePointerId) {
                    val newIndex = if (pointerIndex == 0) 1 else 0
                    activePointerId = event.getPointerId(newIndex)
                    lastX = event.getX(newIndex)
                    lastY = event.getY(newIndex)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activePointerId = MotionEvent.INVALID_POINTER_ID
            }
        }
        return true
    }
}
