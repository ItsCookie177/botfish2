package com.fishbot.capture

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.fishbot.vision.BigBiteCandidate
import java.io.File
import java.io.FileOutputStream

/** Debug-only crop around a detected big-fish button. */
object BigBiteDebug {
    fun saveCrop(context: Context, frame: Bitmap, candidate: BigBiteCandidate) {
        val radius = (candidate.widthPx * 1.5f).toInt().coerceAtLeast(16)
        val left = (candidate.centerX - radius).toInt().coerceIn(0, frame.width - 1)
        val top = (candidate.centerY - radius).toInt().coerceIn(0, frame.height - 1)
        val right = (candidate.centerX + radius).toInt().coerceIn(left + 1, frame.width)
        val bottom = (candidate.centerY + radius).toInt().coerceIn(top + 1, frame.height)
        val crop = Bitmap.createBitmap(frame, left, top, right - left, bottom - top)
        Thread {
            runCatching {
                val dir = File(context.getExternalFilesDir(null), "logs").apply { mkdirs() }
                val file = File(dir, "bigbite-${System.currentTimeMillis()}.jpg")
                FileOutputStream(file).use { crop.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                Log.i("FishBot", "bigbite crop ${file.absolutePath}")
            }.onFailure { Log.w("FishBot", "bigbite crop gagal: ${it.message}") }
            crop.recycle()
        }.start()
    }
}
