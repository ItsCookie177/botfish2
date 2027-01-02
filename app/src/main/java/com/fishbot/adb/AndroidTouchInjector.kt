package com.fishbot.adb

import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.lang.reflect.Method

/**
 * Injeksi sentuhan dari proses shell (uid 2000) memakai IInputManager.
 * Dipakai oleh HelperMain yang dijalankan lewat app_process.
 */
class AndroidTouchInjector : TouchInjector {

    private val injectMethod: Method
    private val inputManager: Any

    @Volatile private var held = false
    @Volatile private var downTime = 0L
    @Volatile private var lastX = 0f
    @Volatile private var lastY = 0f

    init {
        // Shell/app_process biasanya sudah bebas hidden API; panggilan ini
        // hanya memastikan, jadi jangan gagal total kalau tidak didukung.
        runCatching { HiddenApiBypass.addHiddenApiExemptions("") }
        val serviceManager = Class.forName("android.os.ServiceManager")
        val binder = serviceManager
            .getMethod("getService", String::class.java)
            .invoke(null, "input") as? IBinder
            ?: throw IllegalStateException("Service input tidak ditemukan.")
        val stub = Class.forName("android.hardware.input.IInputManager\$Stub")
        inputManager = stub
            .getMethod("asInterface", IBinder::class.java)
            .invoke(null, binder)
            ?: throw IllegalStateException("Gagal membuat IInputManager.")
        injectMethod = Class.forName("android.hardware.input.IInputManager")
            .getMethod(
                "injectInputEvent",
                InputEvent::class.java,
                Int::class.javaPrimitiveType,
            )
    }

    @Synchronized
    override fun injectDown(x: Float, y: Float): Boolean {
        val now = SystemClock.uptimeMillis()
        downTime = now
        lastX = x
        lastY = y
        val ok = inject(MotionEvent.ACTION_DOWN, x, y, now)
        held = ok
        Log.i(TAG, "adb helper DOWN $x,$y ok=$ok")
        return ok
    }

    @Synchronized
    override fun injectUp(): Boolean {
        if (!held) return true
        held = false
        val ok = inject(MotionEvent.ACTION_UP, lastX, lastY, SystemClock.uptimeMillis())
        Log.i(TAG, "adb helper UP $lastX,$lastY ok=$ok")
        return ok
    }

    @Synchronized
    override fun injectTap(x: Float, y: Float, holdMs: Long): Boolean {
        val downAt = SystemClock.uptimeMillis()
        downTime = downAt
        lastX = x
        lastY = y
        val downOk = inject(MotionEvent.ACTION_DOWN, x, y, downAt)
        if (!downOk) return false
        try {
            Thread.sleep(holdMs.coerceIn(1L, 2_000L))
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        val upOk = inject(MotionEvent.ACTION_UP, x, y, SystemClock.uptimeMillis())
        Log.i(TAG, "adb helper TAP $x,$y hold=${holdMs}ms ok=$upOk")
        return upOk
    }

    private fun inject(action: Int, x: Float, y: Float, eventTime: Long): Boolean {
        val event = MotionEvent.obtain(downTime, eventTime, action, x, y, 0)
        return try {
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            val result = injectMethod.invoke(inputManager, event, INJECT_MODE_ASYNC)
            result as? Boolean ?: false
        } catch (t: Throwable) {
            Log.e(TAG, "adb helper inject gagal action=$action: ${t.message}", t)
            false
        } finally {
            event.recycle()
        }
    }

    companion object {
        private const val TAG = "FishBot"
        private const val INJECT_MODE_ASYNC = 0
    }
}
