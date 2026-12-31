package com.fishbot.overlay

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Pola getar dan nada per kejadian, mengikuti prototipe (EVD). */
data class PillAlertSpec(
    val vibratePattern: LongArray,
    val toneHz: Int,
)

object PillAlertSpecs {
    // VibrationEffect.createWaveform membaca array sebagai [off, on, off, on, ...].
    // Selalu mulai dari 0 (langsung getar) dan akhiri dengan segmen on.
    fun of(event: PillEvent): PillAlertSpec = when (event) {
        PillEvent.BIG_BITE -> PillAlertSpec(longArrayOf(0, 250, 120, 250), 880)
        PillEvent.BAG_FULL -> PillAlertSpec(longArrayOf(0, 400, 150, 400, 150, 400), 440)
        PillEvent.CAPTURE_ERROR -> PillAlertSpec(longArrayOf(0, 150, 100, 150, 100, 150), 220)
        PillEvent.FINISHED -> PillAlertSpec(longArrayOf(0, 350, 150, 350, 150, 500), 660)
    }
}

/** Konfigurasi pil aktif untuk CaptureService (big bite & tas penuh). */
object PillAlertRuntime {
    @Volatile
    var config: PillConfig? = null

    /** Master switch "Getar" di Pengaturan; berlaku untuk semua alert. */
    @Volatile
    var vibrationEnabled: Boolean = true
}

object PillAlerts {
    private const val TAG = "FishBot"
    private val soundExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "PillAlertSound").apply { isDaemon = true }
    }

    fun fire(context: Context, config: PillConfig, event: PillEvent) {
        val alert = config.event(event)
        val spec = PillAlertSpecs.of(event)
        val master = PillAlertRuntime.vibrationEnabled
        val vibrate = alert.vibrate && master
        val label = event.name.lowercase()
        Log.w(
            TAG,
            "alert $label vibrate=$vibrate eventVibrate=${alert.vibrate} master=$master " +
                "sound=${alert.sound} pattern=${spec.vibratePattern.joinToString(",")}",
        )
        if (vibrate) vibrate(context, spec.vibratePattern, label)
        if (alert.sound) tone(spec.toneHz)
    }

    /**
     * Event tanpa konfigurasi overlay tetap memakai default (getar aktif) agar
     * error capture dan tas penuh tidak diam-diam kehilangan getar.
     */
    fun fireEvent(context: Context, event: PillEvent) {
        fire(context, PillAlertRuntime.config ?: PillConfig(), event)
    }

    fun preview(context: Context, event: PillEvent, alert: PillEventAlert) {
        val spec = PillAlertSpecs.of(event)
        val vibrate = alert.vibrate && PillAlertRuntime.vibrationEnabled
        if (vibrate) vibrate(context, spec.vibratePattern, "preview_${event.name.lowercase()}")
        if (alert.sound) tone(spec.toneHz)
    }

    /** Tombol "Tes getar": getar satu kali cukup lama untuk terasa di tangan. */
    fun vibrateTest(context: Context) {
        vibrateDuration(context, durationMs = 800L, label = "test")
    }

    fun vibrate(context: Context, pattern: LongArray, label: String = "pattern") {
        if (pattern.isEmpty()) return
        val effect = runCatching {
            VibrationEffect.createWaveform(pattern, -1)
        }.getOrElse { t ->
            Log.e(TAG, "getar $label gagal buat pola: ${t.message}", t)
            return
        }
        vibrateEffect(context, effect, label, detail = "pola=${pattern.joinToString(",")}")
    }

    fun vibrateDuration(
        context: Context,
        durationMs: Long,
        label: String = "one-shot",
    ) {
        val safeMs = durationMs.coerceIn(1L, 10_000L)
        val effect = runCatching {
            VibrationEffect.createOneShot(safeMs, VibrationEffect.DEFAULT_AMPLITUDE)
        }.getOrElse { t ->
            Log.e(TAG, "getar $label gagal buat efek: ${t.message}", t)
            return
        }
        vibrateEffect(context, effect, label, detail = "durasi=${safeMs}ms")
    }

    private fun vibrateEffect(
        context: Context,
        effect: VibrationEffect,
        label: String,
        detail: String,
    ) {
        if (context.checkSelfPermission(Manifest.permission.VIBRATE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "getar $label gagal: izin VIBRATE belum diberikan")
            return
        }
        val vibrator = vibratorOf(context)
        if (vibrator == null) {
            Log.w(TAG, "getar $label gagal: VibratorManager tidak tersedia")
            return
        }
        if (!vibrator.hasVibrator()) {
            Log.w(TAG, "getar $label gagal: perangkat tidak punya vibrator")
            return
        }
        val started = android.os.SystemClock.elapsedRealtime()
        try {
            sendVibration(vibrator, effect)
            Log.w(
                TAG,
                "getar $label ok $detail api=${Build.VERSION.SDK_INT} " +
                    "durasiPanggil=${android.os.SystemClock.elapsedRealtime() - started}ms",
            )
        } catch (t: Throwable) {
            Log.e(TAG, "getar $label gagal: ${t.message}", t)
        }
    }

    @Suppress("DEPRECATION")
    private fun vibratorOf(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    @Suppress("DEPRECATION")
    private fun sendVibration(vibrator: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attributes = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)
            vibrator.vibrate(effect, attributes)
        } else {
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            vibrator.vibrate(effect, audioAttributes)
        }
    }

    fun tone(frequencyHz: Int) {
        soundExecutor.execute {
            var track: AudioTrack? = null
            try {
                val sampleRate = 44_100
                val durationMs = 260
                val samples = sampleRate * durationMs / 1000
                val pcm = ShortArray(samples)
                for (i in 0 until samples) {
                    val t = i.toDouble() / sampleRate
                    val envelope = 0.18 * exp(-4.5 * i / samples)
                    pcm[i] = (sin(2.0 * PI * frequencyHz * t) * envelope * Short.MAX_VALUE).toInt().toShort()
                }
                val minBuffer = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                )
                val bufferSize = maxOf(minBuffer, pcm.size * 2)
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(bufferSize)
                    .build()
                if (track.state != AudioTrack.STATE_INITIALIZED) return@execute
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(durationMs + 40L)
            } catch (_: Throwable) {
                // Nada gagal tidak boleh mengganggu alur capture.
            } finally {
                runCatching { track?.release() }
            }
        }
    }
}
