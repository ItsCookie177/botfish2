package com.fishbot.ui.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.fishbot.R
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File

/** Akar repo, dicari dari working directory test (modul app atau root repo). */
val REPO_ROOT: File = generateSequence(File("").absoluteFile) { it.parentFile }
    .firstOrNull { File(it, "app/src/main").isDirectory }
    ?: File("").absoluteFile

val APP_DIR: File = File(REPO_ROOT, "app")
val RENDER_OUTPUT_DIR: File = File(APP_DIR, "build/outputs/roborazzi")
val RENDER_RAW_DIR: File = File(APP_DIR, "build/tmp/roborazzi-raw")

/**
 * DATA CONTOH tunggal yang dipakai semua tangkapan layar UI.
 *
 * Sesi aktif: 46 ikan, 50 percobaan minigame / 46 menang (92%), 3 big bite,
 * 4.140 detik (1:09:00), 40 ikan/jam, 54 lemparan. Semua layar yang
 * menampilkan sesi aktif (Home, pil, panel) memakai angka ini.
 */
object SampleData {
    const val VERSION_NAME = "1.18.7"
    const val DURATION_SEC = 4_140L
    const val DURATION_MS = DURATION_SEC * 1000L
    const val FISH = 46
    const val BIG_BITE = 3
    const val CASTS = 54
    const val MINIGAME_ATTEMPTS = 50
    const val MINIGAME_WINS = 46
    const val FISH_PER_HOUR = 40
    const val MINIGAME_RATE = MINIGAME_WINS.toFloat() / MINIGAME_ATTEMPTS
}

/**
 * Merekam node Compose yang sudah dirender oleh Roborazzi/Robolectric.
 * File ditulis absolut ke folder output supaya tidak tergantung strategi path.
 */
@OptIn(ExperimentalRoborazziApi::class)
fun SemanticsNodeInteraction.recordPng(fileName: String, dir: File = RENDER_OUTPUT_DIR) {
    dir.mkdirs()
    captureRoboImage(
        filePath = File(dir, fileName).absolutePath,
        roborazziOptions = RoborazziOptions(
            taskType = RoborazziTaskType.Record,
            recordOptions = RoborazziOptions.RecordOptions(),
        ),
    )
}

/**
 * Ganti teks nama package di footer Home pada PNG hasil render.
 *
 * Nama package adalah string runtime aplikasi; tes tidak mengubah kode app.
 * Area teks asli ditutup dengan warna latar lalu digambar ulang memakai font
 * Nunito yang sama supaya aset film tidak menampilkan package game.
 */
fun patchHomePackageFooter(
    raw: File,
    out: File,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
) {
    val src = BitmapFactory.decodeFile(raw.absolutePath)
        ?: error("Gagal membaca ${raw.absolutePath}")
    val bitmap = src.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(bitmap)
    val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    val density = app.resources.displayMetrics.density

    val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0x0B, 0x0B, 0x0D)
        style = Paint.Style.FILL
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0x9A, 0x9A, 0xA6)
        textSize = 11.5f * density
        typeface = ResourcesCompat.getFont(app, R.font.nunito_bold)
    }
    val padH = 4f * density
    val padV = 2f * density
    val lineHeight = 16f * density
    val available = (right - left) - 2f * padH
    val replacement = "Mulai membuka game dan menyalakan overlay otomatis. " +
        "Bot tetap mati sampai kamu menyalakannya dari overlay."
    val lines = wrapText(replacement, textPaint, available)
    val neededHeight = lines.size * lineHeight + 2f * padV
    val clearBottom = maxOf(bottom, top + neededHeight)
    canvas.drawRect(left, top, right, clearBottom, background)

    val metrics = textPaint.fontMetrics
    val glyphHeight = metrics.descent - metrics.ascent
    var baseline = top + padV + (lineHeight - glyphHeight) / 2f - metrics.ascent
    for (line in lines) {
        canvas.drawText(line, left + padH, baseline, textPaint)
        baseline += lineHeight
    }

    out.parentFile?.mkdirs()
    out.outputStream().use { stream ->
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) { "Gagal menulis PNG" }
    }
    bitmap.recycle()
    src.recycle()
}

private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
    val lines = mutableListOf<String>()
    var current = ""
    for (word in text.split(' ')) {
        val candidate = if (current.isEmpty()) word else "$current $word"
        if (current.isNotEmpty() && paint.measureText(candidate) > maxWidth) {
            lines += current
            current = word
        } else {
            current = candidate
        }
    }
    if (current.isNotEmpty()) lines += current
    return lines
}
