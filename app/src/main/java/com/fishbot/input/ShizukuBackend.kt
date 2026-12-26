package com.fishbot.input

import android.content.pm.PackageManager
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Shizuku backend: injects MotionEvents through InputManager via the Shizuku
 * binder. Works with Shizuku in both shell (uid 2000) and root (uid 0) mode,
 * and with Shizuku-compatible providers (Sui, Shizuku Next, ...).
 */
class ShizukuBackend private constructor() : InputBackend {

    override val name: String = "Shizuku (uid ${Shizuku.getUid()})"

    private val executor: ExecutorService =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "FishBot-shizuku-inject").apply { isDaemon = true }
        }

    private val inputManager: Any
    private val injectMethod: Method

    @Volatile
    private var lastDownX = 0f

    @Volatile
    private var lastDownY = 0f

    @Volatile
    private var downTime = 0L

    private val nextToken = AtomicLong(0L)
    private val completedToken = AtomicLong(0L)
    private val tapResults = ConcurrentHashMap<Long, Boolean>()

    init {
        HiddenApiBypass.addHiddenApiExemptions("")
        val binder = SystemServiceHelper.getSystemService("input")
            ?: throw IllegalStateException("Service input tidak ditemukan.")
        val stub = Class.forName("android.hardware.input.IInputManager\$Stub")
        inputManager = stub
            .getMethod("asInterface", IBinder::class.java)
            .invoke(null, ShizukuBinderWrapper(binder))
            ?: throw IllegalStateException("Gagal membuat IInputManager.")
        injectMethod = Class.forName("android.hardware.input.IInputManager")
            .getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
    }

    override fun down(x: Float, y: Float): Long {
        val at = SystemClock.elapsedRealtimeNanos()
        executor.execute {
            lastDownX = x
            lastDownY = y
            downTime = SystemClock.uptimeMillis()
            inject(MotionEvent.ACTION_DOWN, x, y, downTime)
            Log.i(TAG, "shizuku DOWN $x,$y")
        }
        return at
    }

    override fun up(): Long {
        val at = SystemClock.elapsedRealtimeNanos()
        executor.execute {
            val time = SystemClock.uptimeMillis()
            inject(MotionEvent.ACTION_UP, lastDownX, lastDownY, time)
            downTime = 0L
            Log.i(TAG, "shizuku UP $lastDownX,$lastDownY")
        }
        return at
    }

    override fun tap(x: Float, y: Float): Long = tap(x, y, TAP_HOLD_MS)

    override fun tap(x: Float, y: Float, holdMs: Long): Long {
        val at = SystemClock.elapsedRealtimeNanos()
        executor.execute { performTap(x, y, holdMs, at, token = 0L) }
        return at
    }

    override fun tapTracked(x: Float, y: Float, holdMs: Long): Long {
        val token = nextToken.incrementAndGet()
        val at = SystemClock.elapsedRealtimeNanos()
        executor.execute { performTap(x, y, holdMs, at, token, recordResult = false) }
        return token
    }

    override fun tapTrackedWhen(
        x: Float,
        y: Float,
        holdMs: Long,
        fresh: () -> Boolean,
    ): Long {
        val token = nextToken.incrementAndGet()
        val at = SystemClock.elapsedRealtimeNanos()
        executor.execute {
            val allowed = runCatching { fresh() }.getOrDefault(false)
            if (!allowed) {
                Log.i(TAG, "shizuku TAP dilewati: frame basi token=$token")
                tapResults[token] = false
                markComplete(token)
            } else {
                performTap(x, y, holdMs, at, token, recordResult = true)
            }
        }
        return token
    }

    override fun isTapComplete(token: Long): Boolean =
        token <= 0L || completedToken.get() >= token

    override fun isTapOk(token: Long): Boolean =
        if (token <= 0L) true else tapResults.remove(token) ?: true

    override fun isAlive(): Boolean = runCatching {
        Shizuku.pingBinder() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    private fun performTap(
        x: Float,
        y: Float,
        holdMs: Long,
        queuedAt: Long,
        token: Long,
        recordResult: Boolean = false,
    ) {
        val start = SystemClock.uptimeMillis()
        lastDownX = x
        lastDownY = y
        downTime = start
        var ok = false
        try {
            val downOk = inject(MotionEvent.ACTION_DOWN, x, y, start)
            if (downOk) {
                Thread.sleep(holdMs)
                ok = inject(MotionEvent.ACTION_UP, x, y, SystemClock.uptimeMillis())
            }
        } catch (t: Throwable) {
            Log.e(TAG, "shizuku TAP error: ${t.message}", t)
        } finally {
            downTime = 0L
            if (recordResult && token > 0L) tapResults[token] = ok
            markComplete(token)
            Log.i(
                TAG,
                "shizuku TAP $x,$y token=$token ok=$ok hold=${holdMs}ms " +
                    "send=${(SystemClock.elapsedRealtimeNanos() - queuedAt) / 1_000_000}ms",
            )
        }
    }

    private fun markComplete(token: Long) {
        if (token > 0L) {
            completedToken.accumulateAndGet(token) { current, update ->
                if (current > update) current else update
            }
        }
    }

    override fun close() {
        executor.shutdownNow()
    }

    private fun inject(action: Int, x: Float, y: Float, eventTime: Long): Boolean {
        val event = MotionEvent.obtain(downTime, eventTime, action, x, y, 0)
        return try {
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            injectMethod.invoke(inputManager, event, INJECT_MODE_ASYNC)
            true
        } catch (t: Throwable) {
            Log.e(TAG, "inject gagal action=$action: ${t.message}", t)
            false
        } finally {
            event.recycle()
        }
    }

    companion object {
        private const val TAG = "FishBot"
        private const val TAP_HOLD_MS = 40L
        private const val INJECT_MODE_ASYNC = 0

        fun isReady(): Boolean {
            if (!Shizuku.pingBinder() || Shizuku.isPreV11()) return false
            return runCatching {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        }

        fun create(): ShizukuBackend {
            check(Shizuku.pingBinder()) {
                "Shizuku binder tidak hidup. Jalankan Shizuku/Sui dulu."
            }
            check(!Shizuku.isPreV11()) { "Versi Shizuku terlalu lama (butuh v11+)." }
            check(Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                "Izin Shizuku belum diberikan."
            }
            return ShizukuBackend()
        }
    }
}
