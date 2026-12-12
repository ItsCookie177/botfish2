package com.fishbot.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.fishbot.vision.NormRect
import kotlin.math.min

/** Cincin kuning putus-putus di atas ROI tombol lempar. */
class HudRingView(
    context: Context,
    private val rect: NormRect,
    private val motion: Boolean,
) : View(context) {

    private val density = resources.displayMetrics.density
    private val stroke = 4f * density
    private val dash = floatArrayOf(12f * density, 8f * density)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        color = Color.parseColor("#FFE9A8")
        pathEffect = DashPathEffect(dash, 0f)
    }
    private val bounds = RectF()

    var progress = if (motion) 0f else 0.5f
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val p = if (motion) progress else 0.5f
        val alpha = when {
            p < 0.15f -> p / 0.15f
            p > 0.85f -> (1f - p) / 0.15f
            else -> 1f
        }.coerceIn(0f, 1f)
        val scale = 1.4f - 0.4f * (p / 0.15f).coerceAtMost(1f)
        val left = rect.left * width
        val top = rect.top * height
        val right = rect.right * width
        val bottom = rect.bottom * height
        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f
        val halfW = (right - left) / 2f * scale
        val halfH = (bottom - top) / 2f * scale
        bounds.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
        paint.alpha = (255f * alpha).toInt().coerceIn(0, 255)
        val radius = min(bounds.width(), bounds.height()) * 0.18f
        canvas.drawRoundRect(bounds, radius, radius, paint)
    }
}
