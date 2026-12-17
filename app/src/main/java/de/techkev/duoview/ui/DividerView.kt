package de.techkev.duoview.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.max

/**
 * Trennbalken: breite, unsichtbare Touch-Fläche mit schmaler Linie und Griff in der Mitte.
 * Meldet Ziehen (Rohkoordinaten) und Doppeltipp an [listener].
 */
class DividerView(context: Context) : View(context) {

    interface Listener {
        fun onDragStart()
        fun onDrag(rawX: Float)
        fun onDragEnd(rawX: Float)
        fun onDragCancel()
        fun onDoubleTap()
    }

    var listener: Listener? = null

    var lineWidthPx: Int = dp(4)
        set(value) {
            field = value
            invalidate()
        }

    var lineColor: Int = 0xFF424242.toInt()
        set(value) {
            field = value
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gripRect = RectF()
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downRawX = 0f
    private var dragging = false

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onDoubleTap(e: MotionEvent): Boolean {
            listener?.onDoubleTap()
            return true
        }
    })

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        paint.color = lineColor
        canvas.drawRect(cx - lineWidthPx / 2f, 0f, cx + lineWidthPx / 2f, height.toFloat(), paint)

        // Griff: etwas breiter als die Linie und heller, damit man den Balken findet.
        val gripW = max(lineWidthPx + dp(4), dp(6)).toFloat()
        val gripH = dp(56).toFloat()
        gripRect.set(cx - gripW / 2, height / 2f - gripH / 2, cx + gripW / 2, height / 2f + gripH / 2)
        paint.color = if (isPressed) Color.WHITE else blendWithWhite(lineColor)
        canvas.drawRoundRect(gripRect, gripW / 2, gripW / 2, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestures.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                downRawX = event.rawX
                dragging = false
                isPressed = true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && abs(event.rawX - downRawX) > touchSlop) {
                    dragging = true
                    listener?.onDragStart()
                }
                if (dragging) listener?.onDrag(event.rawX)
            }
            MotionEvent.ACTION_UP -> {
                isPressed = false
                if (dragging) listener?.onDragEnd(event.rawX)
                dragging = false
            }
            MotionEvent.ACTION_CANCEL -> {
                isPressed = false
                if (dragging) listener?.onDragCancel()
                dragging = false
            }
        }
        return true
    }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        invalidate()
    }

    private fun blendWithWhite(color: Int): Int {
        val r = (Color.red(color) + 255) / 2
        val g = (Color.green(color) + 255) / 2
        val b = (Color.blue(color) + 255) / 2
        return Color.argb(220, r, g, b)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
