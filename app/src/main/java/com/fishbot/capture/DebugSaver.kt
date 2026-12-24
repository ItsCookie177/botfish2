package com.fishbot.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Log
import com.fishbot.vision.Calibration
import com.fishbot.vision.Frame
import com.fishbot.vision.GameState
import java.io.File
import java.util.concurrent.Executors

/**
 * Debug mode: one annotated JPEG per second under external files/debug.
 * Cheap enough for testing; add pruning if folders grow too large.
 */
class DebugSaver(context: Context) {

    private val dir = File(context.getExternalFilesDir(null), "debug").apply { mkdirs() }
    private val executor = Executors.newSingleThreadExecutor()
    private var lastSaveAt = 0L
    private var sequence = 0

    fun saveIfDue(frame: Frame, state: GameState?, castFill: Float?, now: Long) {
        if (now - lastSaveAt < 1000) return
        lastSaveAt = now
        val snapshot = frame.copy()
        executor.execute {
            runCatching { save(snapshot, state, castFill) }
                .onFailure { Log.w(TAG, "debug simpan gagal: ${it.message}") }
        }
    }

    fun close() {
        executor.shutdown()
    }

    private fun save(frame: Frame, state: GameState?, castFill: Float?) {
        val base = Bitmap.createBitmap(frame.argb, frame.width, frame.height, Bitmap.Config.ARGB_8888)
        val bitmap = base.copy(Bitmap.Config.ARGB_8888, true)
        base.recycle()
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            textSize = frame.height * 0.035f
        }
        val c = Calibration.Default
        paint.color = Color.MAGENTA
        rect(canvas, paint, c.popup.toPixels(frame.width, frame.height))
        paint.color = Color.CYAN
        rect(canvas, paint, c.barTrack.toPixels(frame.width, frame.height))
        paint.color = Color.YELLOW
        rect(canvas, paint, c.castBar.toPixels(frame.width, frame.height))

        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawText(
            "${state?.name ?: "-"} cast=${castFill?.let { "%.2f".format(it) } ?: "-"}",
            frame.width * 0.02f,
            frame.height * 0.08f,
            paint,
        )

        sequence++
        val file = File(dir, "frame_%05d.jpg".format(sequence % 100_000))
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 70, it) }
        bitmap.recycle()
        Log.d(TAG, "debug frame ${file.name} state=$state cast=$castFill")
    }

    private fun rect(canvas: Canvas, paint: Paint, r: com.fishbot.vision.PixelRect) {
        canvas.drawRect(
            r.left.toFloat(),
            r.top.toFloat(),
            r.right.toFloat(),
            r.bottom.toFloat(),
            paint,
        )
    }

    private companion object {
        const val TAG = "FishBot"
    }
}
