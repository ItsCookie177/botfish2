package com.fishbot.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.fishbot.capture.PreviewData
import com.fishbot.vision.Calibration
import com.fishbot.vision.GameState
import kotlin.math.min

/**
 * Shows the captured frame letterboxed plus the calibrated ROIs and the bar
 * reading, so capture and detection can be verified without the game running.
 */
class DetectionPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private var data: PreviewData? = null
    private var bitmap: Bitmap? = null

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val roiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 4f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 26f
        setShadowLayer(4f, 0f, 2f, Color.BLACK)
    }

    fun update(preview: PreviewData?) {
        if (preview?.timestampMs == data?.timestampMs &&
            preview?.frame?.width == data?.frame?.width &&
            preview?.frame?.height == data?.frame?.height
        ) {
            return
        }
        data = preview
        bitmap?.recycle()
        bitmap = preview?.let {
            Bitmap.createBitmap(it.frame.argb, it.frame.width, it.frame.height, Bitmap.Config.ARGB_8888)
        }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        bitmap?.recycle()
        bitmap = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(8, 10, 14))

        val preview = data
        val image = bitmap
        if (preview == null || image == null) {
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(
                "preview capture belum aktif",
                width / 2f,
                height / 2f,
                textPaint,
            )
            return
        }

        val scale = min(
            width.toFloat() / image.width,
            height.toFloat() / image.height,
        )
        val drawW = image.width * scale
        val drawH = image.height * scale
        val left = (width - drawW) / 2f
        val top = (height - drawH) / 2f
        val destination = RectF(left, top, left + drawW, top + drawH)
        canvas.drawBitmap(image, Rect(0, 0, image.width, image.height), destination, bitmapPaint)

        val calibration = Calibration.Default
        drawRect(canvas, calibration.popup, destination, Color.rgb(255, 205, 90))
        drawRect(canvas, calibration.barTrack, destination, Color.rgb(80, 210, 255))

        preview.bar?.let { bar ->
            val frameHeight = preview.frame.height

            linePaint.color = Color.rgb(0, 230, 130)
            val boxTopY = top + (bar.boxTop.toFloat() / frameHeight) * drawH
            val boxBottomY = top + (bar.boxBottom.toFloat() / frameHeight) * drawH
            canvas.drawLine(left, boxTopY, left + drawW, boxTopY, linePaint)
            canvas.drawLine(left, boxBottomY, left + drawW, boxBottomY, linePaint)

            bar.fishY?.let { fishY ->
                linePaint.color = Color.rgb(255, 80, 80)
                val fishLineY = top + (fishY.toFloat() / frameHeight) * drawH
                canvas.drawLine(left, fishLineY, left + drawW, fishLineY, linePaint)
            }
        }

        textPaint.textAlign = Paint.Align.LEFT
        val barText = preview.bar?.let {
            "box ${it.boxTop}-${it.boxBottom} ikan ${it.fishY ?: "-"}"
        } ?: "-"
        canvas.drawText(
            "state ${stateLabel(preview.state)}${if (preview.bite) " BITE" else ""} / " +
                "${preview.frame.width}x${preview.frame.height} ${preview.fps.toInt()}fps",
            14f,
            30f,
            textPaint,
        )
        canvas.drawText("bar: $barText", 14f, 62f, textPaint)
        if (preview.frame.width < preview.frame.height) {
            canvas.drawText("layar portrait - deteksi butuh game landscape", 14f, 94f, textPaint)
        }
    }

    private fun drawRect(
        canvas: Canvas,
        rect: com.fishbot.vision.NormRect,
        destination: RectF,
        color: Int,
    ) {
        roiPaint.color = color
        canvas.drawRect(
            destination.left + rect.left * destination.width(),
            destination.top + rect.top * destination.height(),
            destination.left + rect.right * destination.width(),
            destination.top + rect.bottom * destination.height(),
            roiPaint,
        )
    }

    private fun stateLabel(state: GameState?): String = state?.name ?: "-"
}
