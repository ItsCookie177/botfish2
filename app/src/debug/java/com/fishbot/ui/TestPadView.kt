package com.fishbot.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

@SuppressLint("ViewConstructor")
class TestPadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    data class Mark(
        val x: Float,
        val y: Float,
        val injected: Boolean,
    )

    private val marks = ArrayDeque<Mark>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 26f
    }

    private var pendingX = 0f
    private var pendingY = 0f
    private var pendingAt = 0L
    private var hasPending = false

    private var targetView: PointF? = null

    var onPoint: ((screenX: Int, screenY: Int, injected: Boolean) -> Unit)? = null

    init {
        setBackgroundColor(Color.rgb(16, 20, 24))
    }

    fun markInjection(screenX: Float, screenY: Float) {
        pendingX = screenX
        pendingY = screenY
        pendingAt = SystemClock.uptimeMillis()
        hasPending = true
        targetView = screenToView(screenX, screenY)
        invalidate()
    }

    fun setTargetScreen(screenX: Float, screenY: Float) {
        targetView = screenToView(screenX, screenY)
        invalidate()
    }

    fun clearMarks() {
        marks.clear()
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val injected = hasPending &&
            SystemClock.uptimeMillis() - pendingAt < 800 &&
            hypot(event.rawX - pendingX, event.rawY - pendingY) < 90f

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_UP,
            -> {
                marks.addLast(Mark(event.x, event.y, injected))
                while (marks.size > 24) marks.removeFirst()
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    targetView = PointF(event.x, event.y)
                }
                onPoint?.invoke(event.rawX.toInt(), event.rawY.toInt(), injected)
                invalidate()
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = Color.rgb(40, 48, 56)
        var gridX = 0f
        while (gridX < width) {
            canvas.drawLine(gridX, 0f, gridX, height.toFloat(), paint)
            gridX += 100f
        }
        var gridY = 0f
        while (gridY < height) {
            canvas.drawLine(0f, gridY, width.toFloat(), gridY, paint)
            gridY += 100f
        }

        paint.strokeWidth = 4f
        paint.color = Color.rgb(255, 196, 0)
        targetView?.let { t ->
            canvas.drawCircle(t.x, t.y, 34f, paint)
            canvas.drawLine(t.x - 52f, t.y, t.x + 52f, t.y, paint)
            canvas.drawLine(t.x, t.y - 52f, t.x, t.y + 52f, paint)
        }

        for (mark in marks) {
            paint.style = Paint.Style.FILL
            paint.color = if (mark.injected) Color.rgb(0, 220, 120) else Color.rgb(80, 160, 255)
            canvas.drawCircle(mark.x, mark.y, 16f, paint)
        }

        paint.style = Paint.Style.FILL
        textPaint.color = Color.WHITE
        canvas.drawText("biru = sentuhan asli, hijau = inject", 16f, 34f, textPaint)
        canvas.drawText("${width}x${height}  rotasi ikut sistem", 16f, 66f, textPaint)
    }

    private fun screenToView(screenX: Float, screenY: Float): PointF {
        val location = IntArray(2)
        getLocationOnScreen(location)
        return PointF(screenX - location[0], screenY - location[1])
    }
}
