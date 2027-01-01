package com.firetv.browser.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View

class CursorOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var cursorX: Float = 0f
        private set
    var cursorY: Float = 0f
        private set

    var cursorEnabled: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    var pickerMode: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private var initialized = false
    private val density = resources.displayMetrics.density

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
        color = Color.parseColor("#2563EB")
    }

    private val pickerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        color = Color.parseColor("#EF4444")
    }

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(70, 0, 0, 0)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (!initialized && w > 0 && h > 0) {
            cursorX = w / 2f
            cursorY = h / 2f
            initialized = true
        } else if (w > 0 && h > 0) {
            cursorX = cursorX.coerceIn(0f, w.toFloat())
            cursorY = cursorY.coerceIn(0f, h.toFloat())
        }
    }

    fun moveBy(dxDp: Float, dyDp: Float): Pair<Float, Float> {
        val maxW = width.toFloat().coerceAtLeast(1f)
        val maxH = height.toFloat().coerceAtLeast(1f)
        val newX = (cursorX + dxDp * density).coerceIn(0f, maxW - 1f)
        val newY = (cursorY + dyDp * density).coerceIn(0f, maxH - 1f)
        cursorX = newX
        cursorY = newY
        invalidate()
        return Pair(newX / maxW, newY / maxH)
    }

    fun ratioX(): Float = if (width > 0) cursorX / width.toFloat() else 0.5f

    fun ratioY(): Float = if (height > 0) cursorY / height.toFloat() else 0.5f

    fun isNearTopEdge(): Boolean = height > 0 && cursorY < height * 0.08f

    fun isNearBottomEdge(): Boolean = height > 0 && cursorY > height * 0.92f

    fun dispatchTapTo(target: View) {
        val tapX = cursorX
        val tapY = cursorY
        val downTime = SystemClock.uptimeMillis()
        val props = arrayOf(
            MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        )
        val coords = arrayOf(
            MotionEvent.PointerCoords().apply {
                x = tapX
                y = tapY
                pressure = 1.0f
                size = 0.1f
            }
        )
        val down = MotionEvent.obtain(
            downTime,
            downTime,
            MotionEvent.ACTION_DOWN,
            1,
            props,
            coords,
            0,
            0,
            1f,
            1f,
            0,
            0,
            InputDevice.SOURCE_TOUCHSCREEN,
            0
        )
        target.dispatchTouchEvent(down)
        down.recycle()

        postDelayed({
            val upTime = SystemClock.uptimeMillis()
            val up = MotionEvent.obtain(
                downTime,
                upTime,
                MotionEvent.ACTION_UP,
                1,
                props,
                coords,
                0,
                0,
                1f,
                1f,
                0,
                0,
                InputDevice.SOURCE_TOUCHSCREEN,
                0
            )
            target.dispatchTouchEvent(up)
            up.recycle()
        }, 65L)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!cursorEnabled) return
        if (!initialized && width > 0 && height > 0) {
            cursorX = width / 2f
            cursorY = height / 2f
            initialized = true
        }
        if (!initialized) return

        val radius = 10f * density
        // Soft drop shadow
        canvas.drawCircle(cursorX + 2f * density, cursorY + 2f * density, radius + 2f * density, shadowPaint)

        if (pickerMode) {
            strokePaint.color = Color.parseColor("#EF4444")
            canvas.drawCircle(cursorX, cursorY, radius * 1.45f, pickerRingPaint)
            canvas.drawLine(cursorX - radius * 2f, cursorY, cursorX + radius * 2f, cursorY, pickerRingPaint)
            canvas.drawLine(cursorX, cursorY - radius * 2f, cursorX, cursorY + radius * 2f, pickerRingPaint)
            canvas.drawCircle(cursorX, cursorY, 4f * density, fillPaint)
        } else {
            strokePaint.color = Color.parseColor("#2563EB")
            canvas.drawCircle(cursorX, cursorY, radius, fillPaint)
            canvas.drawCircle(cursorX, cursorY, radius, strokePaint)
            // Inner dot
            fillPaint.color = Color.parseColor("#2563EB")
            canvas.drawCircle(cursorX, cursorY, 2.5f * density, fillPaint)
            fillPaint.color = Color.WHITE
        }
    }
}
