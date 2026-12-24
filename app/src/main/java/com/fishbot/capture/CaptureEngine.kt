package com.fishbot.capture

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.util.Log
import android.view.Display
import com.fishbot.control.CastTuning
import com.fishbot.vision.BigBiteCandidate
import com.fishbot.vision.BigBiteDetector
import com.fishbot.vision.BigBiteNative
import com.fishbot.vision.Calibration
import com.fishbot.vision.CastBarReader
import com.fishbot.vision.ExcludedBigBite
import com.fishbot.vision.Frame
import com.fishbot.vision.NormRect
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * MediaProjection + ImageReader capture at a reduced resolution. Frames are
 * delivered in current-screen coordinates; the virtual display is recreated
 * when the display rotates so callers never deal with raw panel rotation.
 */
class CaptureEngine(
    private val context: Context,
    private val resultCode: Int,
    private val resultData: Intent,
    private val listener: Listener,
) {

    interface Listener {
        fun onFrame(
            frame: Frame,
            timestampNanos: Long,
            castRatio: Float?,
            castFullRows: Float,
            bigBite: BigBiteCandidate?,
            bigBiteExcluded: List<ExcludedBigBite>,
        )
        fun onCaptureStarted(width: Int, height: Int)
        fun onCaptureError(message: String)
        fun onCaptureStopped()
    }

    private val bigBiteDetector = BigBiteDetector()

    /** Zona HUD yang dilewati pada scan big bite terakhir. */
    private var lastExcluded: List<ExcludedBigBite> = emptyList()

    @Volatile
    private var bigBiteScan = false

    @Volatile
    private var bigBiteDebug = false

    private val thread = HandlerThread("FishBot-capture")
    private lateinit var handler: Handler
    private val displayManager =
        context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var pixels: IntArray? = null
    private var lastRotation = -1

    @Volatile
    private var stopped = false

    @Volatile
    private var analysisPaused = false

    @Volatile
    private var analysisLowPriority = false

    @Volatile
    private var castFullRows = 0f

    /** ROI cast bar dari kalibrasi pengguna; default sama dengan [Calibration.Default]. */
    @Volatile
    private var castBarRoi: NormRect = Calibration.Default.castBar

    /** Learned full track height; 0 = derive from ROI until the first cast. */
    fun setCastFullRows(rows: Float) {
        castFullRows = rows
    }

    fun setCastBarRoi(roi: NormRect) {
        castBarRoi = roi
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "media projection dihentikan sistem")
            handler.post { stopInternal() }
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit

        override fun onDisplayRemoved(displayId: Int) = Unit

        override fun onDisplayChanged(displayId: Int) {
            if (displayId != Display.DEFAULT_DISPLAY) return
            val rotation = displayManager.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: return
            if (rotation != lastRotation) {
                lastRotation = rotation
                handler.post { recreateDisplay() }
            }
        }
    }

    fun start() {
        thread.start()
        handler = Handler(thread.looper)
        handler.post {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
            try {
                val manager = context.getSystemService(MediaProjectionManager::class.java)
                val mediaProjection = manager.getMediaProjection(resultCode, resultData)
                    ?: throw IllegalStateException("MediaProjection tidak tersedia.")
                mediaProjection.registerCallback(projectionCallback, handler)
                projection = mediaProjection
                displayManager.registerDisplayListener(displayListener, handler)
                recreateDisplay()
            } catch (t: Throwable) {
                Log.e(TAG, "gagal memulai capture: ${t.message}", t)
                listener.onCaptureError(t.message ?: t.javaClass.simpleName)
                stopInternal()
            }
        }
    }

    fun setBigBiteScan(enabled: Boolean) {
        bigBiteScan = enabled
    }

    fun setBigBiteDebug(enabled: Boolean) {
        bigBiteDebug = enabled
    }

    /** Skip heavy frame analysis while the overlay panel is open. */
    fun setAnalysisPaused(paused: Boolean) {
        if (analysisPaused == paused) return
        analysisPaused = paused
        applyThreadPriority()
    }

    fun setAnalysisLowPriority(low: Boolean) {
        if (analysisLowPriority == low) return
        analysisLowPriority = low
        applyThreadPriority()
    }

    private fun applyThreadPriority() {
        if (!this::handler.isInitialized) return
        handler.post {
            Process.setThreadPriority(
                when {
                    analysisPaused -> Process.THREAD_PRIORITY_DEFAULT
                    analysisLowPriority -> Process.THREAD_PRIORITY_BACKGROUND
                    else -> Process.THREAD_PRIORITY_URGENT_DISPLAY
                },
            )
        }
    }

    fun stop() {
        if (!thread.isAlive) {
            stopped = true
            releaseSurface()
            listener.onCaptureStopped()
            return
        }
        handler.post { stopInternal() }
    }

    private fun recreateDisplay() {
        if (stopped) return
        val mediaProjection = projection ?: return
        val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: run {
            listener.onCaptureError("Display default tidak ditemukan.")
            return
        }
        val size = android.graphics.Point()
        @Suppress("DEPRECATION")
        display.getRealSize(size)
        val scale = TARGET_LONG_EDGE.toFloat() / max(size.x, size.y)
        val width = ((size.x * scale).roundToInt()).coerceAtLeast(2) and 0x7FFFFFFE
        val height = ((size.y * scale).roundToInt()).coerceAtLeast(2) and 0x7FFFFFFE

        lastRotation = display.rotation

        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader.setOnImageAvailableListener({ current ->
            val image = current.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                handleImage(image)
            } catch (t: Throwable) {
                Log.e(TAG, "frame gagal diproses: ${t.message}", t)
            } finally {
                image.close()
            }
        }, handler)

        val existing = virtualDisplay
        if (existing == null) {
            reader = imageReader
            virtualDisplay = mediaProjection.createVirtualDisplay(
                "FishBot-capture",
                width,
                height,
                context.resources.displayMetrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.surface,
                null,
                handler,
            )
        } else {
            // Android 14 forbids a second createVirtualDisplay on the same
            // MediaProjection; resize/re-surface the existing one instead.
            val old = reader
            reader = imageReader
            existing.resize(width, height, context.resources.displayMetrics.densityDpi)
            existing.setSurface(imageReader.surface)
            old?.setOnImageAvailableListener(null, null)
            old?.close()
            pixels = null
        }
        Log.i(TAG, "capture ${width}x${height} rot=${display.rotation}")
        listener.onCaptureStarted(width, height)
    }

    private fun handleImage(image: android.media.Image) {
        if (analysisPaused) return
        val plane = image.planes[0]
        val width = image.width
        val height = image.height
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        if (pixelStride != 4) {
            listener.onCaptureError("Pixel stride tidak didukung: $pixelStride")
            return
        }
        val paddedWidth = rowStride / pixelStride
        if (width > paddedWidth || rowStride < width * pixelStride) {
            listener.onCaptureError(
                "Buffer tidak valid: str${rowStride}x$pixelStride width=$width",
            )
            return
        }
        if (pixels?.size != width * height) {
            pixels = IntArray(width * height)
        }
        val buffer = plane.buffer
        buffer.rewind()
        val roi = castBarRoi.toPixels(width, height)
        val fullRows = castFullRows.takeIf { it > 0f }
            ?: CastTuning.initialFullRows(roi.height)
        val castRatio = runCatching {
            CastBarReader.read(buffer, pixelStride, rowStride, roi, fullRows)
        }.getOrNull()
        val out = pixels!!
        copyRgbaToArgb(buffer, rowStride, width, height, out)
        // Jalur JNI membaca direct buffer tanpa salinan; fallback Kotlin dipakai
        // bila `.so` tidak tersedia.
        val nativeBigBite = if (bigBiteScan && BigBiteNative.loaded && buffer.isDirect) {
            // Kalau JNI melempar, frame ini jatuh ke jalur Kotlin, bukan
            // mematikan loop capture.
            runCatching {
                BigBiteNative.scan(buffer, pixelStride, rowStride, width, height)
            }.getOrNull()
        } else {
            null
        }
        val bigBite: BigBiteCandidate?
        if (nativeBigBite != null) {
            bigBite = BigBiteNative.candidateOf(nativeBigBite, width, height)
            lastExcluded = BigBiteNative.excludedOf(nativeBigBite)
        } else {
            bigBite = if (bigBiteScan) {
                bigBiteDetector.scan(buffer, pixelStride, rowStride, width, height)
            } else {
                null
            }
            if (bigBiteScan) lastExcluded = bigBiteDetector.excludedSnapshot()
        }
        val excluded = if (bigBiteDebug) lastExcluded else emptyList()
        if (bigBite != null && bigBiteDebug) {
            val bitmap = Bitmap.createBitmap(out, width, height, Bitmap.Config.ARGB_8888)
            BigBiteDebug.saveCrop(context, bitmap, bigBite)
            bitmap.recycle()
        }
        listener.onFrame(
            Frame(width, height, out),
            image.timestamp,
            castRatio,
            fullRows,
            bigBite,
            excluded,
        )
    }

    /**
     * Salin RGBA_8888 dari plane ImageReader (dengan row padding) ke IntArray
     * ARGB tanpa lewat Bitmap: satu salinan per frame, bukan dua.
     */
    private fun copyRgbaToArgb(
        buffer: ByteBuffer,
        rowStride: Int,
        width: Int,
        height: Int,
        out: IntArray,
    ) {
        val le = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        for (y in 0 until height) {
            le.position(y * rowStride)
            var o = y * width
            val end = o + width
            while (o < end) {
                val v = le.getInt()
                out[o++] = (v and 0xFF000000.toInt()) or
                    ((v and 0xFF) shl 16) or
                    (v and 0xFF00) or
                    ((v ushr 16) and 0xFF)
            }
        }
    }

    private fun releaseSurface() {
        reader?.setOnImageAvailableListener(null, null)
        reader?.close()
        reader = null
        virtualDisplay?.release()
        virtualDisplay = null
        pixels = null
    }

    private fun stopInternal() {
        if (stopped) {
            releaseSurface()
            if (thread.isAlive) thread.quitSafely()
            return
        }
        stopped = true
        releaseSurface()
        runCatching { displayManager.unregisterDisplayListener(displayListener) }
        runCatching { projection?.unregisterCallback(projectionCallback) }
        runCatching { projection?.stop() }
        projection = null
        listener.onCaptureStopped()
        if (thread.isAlive) thread.quitSafely()
    }

    companion object {
        private const val TAG = "FishBot"
        private const val TARGET_LONG_EDGE = 800
    }
}
