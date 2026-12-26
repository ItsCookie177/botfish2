package com.fishbot.input

import android.content.Context
import android.graphics.Point
import android.os.SystemClock
import android.hardware.display.DisplayManager
import android.util.Log
import android.view.Display
import com.topjohnwu.superuser.Shell
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Root backend: keeps one root shell writing raw input_event batches into the
 * touchscreen node. The node is opened once; no process is spawned per event.
 */
class RootBackend private constructor(
    context: Context,
    private val device: TouchDeviceInfo,
    private val writer: RootEventWriter,
) : InputBackend {

    override val name: String = "Root (${device.path})"

    private val appContext = context.applicationContext
    private val encoder = RawTouchEncoder()
    private val displayManager =
        appContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager

    override fun down(x: Float, y: Float): Long {
        val (rx, ry) = mapToRaw(x, y)
        val at = SystemClock.elapsedRealtimeNanos()
        synchronized(encoder) {
            writer.enqueue(encoder.down(rx, ry))
        }
        Log.i(TAG, "root DOWN screen=$x,$y raw=$rx,$ry")
        return at
    }

    override fun up(): Long {
        val at = SystemClock.elapsedRealtimeNanos()
        synchronized(encoder) {
            writer.enqueue(encoder.up())
        }
        Log.i(TAG, "root UP")
        return at
    }

    override fun tap(x: Float, y: Float): Long = tap(x, y, TAP_HOLD_MS)

    override fun tap(x: Float, y: Float, holdMs: Long): Long {
        val (rx, ry) = mapToRaw(x, y)
        val at = SystemClock.elapsedRealtimeNanos()
        synchronized(encoder) {
            writer.enqueue(encoder.down(rx, ry))
            writer.enqueue(encoder.up(), holdMs)
        }
        Log.i(TAG, "root TAP screen=$x,$y raw=$rx,$ry")
        return at
    }

    override fun tapTracked(x: Float, y: Float, holdMs: Long): Long {
        val (rx, ry) = mapToRaw(x, y)
        val at = SystemClock.elapsedRealtimeNanos()
        var upSeq = 0L
        synchronized(encoder) {
            writer.enqueue(encoder.down(rx, ry))
            upSeq = writer.enqueue(encoder.up(), holdMs)
        }
        Log.i(
            TAG,
            "root TAP screen=$x,$y raw=$rx,$ry token=$upSeq " +
                "queue=${(SystemClock.elapsedRealtimeNanos() - at) / 1_000_000}ms",
        )
        return upSeq
    }

    override fun tapTrackedWhen(
        x: Float,
        y: Float,
        holdMs: Long,
        fresh: () -> Boolean,
    ): Long {
        val (rx, ry) = mapToRaw(x, y)
        val at = SystemClock.elapsedRealtimeNanos()
        val gate = GuardedTap(fresh)
        var upSeq = 0L
        synchronized(encoder) {
            writer.enqueue(encoder.down(rx, ry), guard = gate::allow)
            upSeq = writer.enqueue(encoder.up(), holdMs, guard = gate::allow)
        }
        Log.i(
            TAG,
            "root TAP screen=$x,$y raw=$rx,$ry token=$upSeq " +
                "queue=${(SystemClock.elapsedRealtimeNanos() - at) / 1_000_000}ms",
        )
        return upSeq
    }

    override fun isTapComplete(token: Long): Boolean =
        token <= 0L || writer.isComplete(token)

    override fun isTapOk(token: Long): Boolean =
        token <= 0L || writer.isTapOk(token)

    override fun isAlive(): Boolean = writer.isHealthy()

    override fun close() {
        writer.stop()
    }

    private fun mapToRaw(x: Float, y: Float): Pair<Int, Int> {
        val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY)
            ?: throw IllegalStateException("display tidak tersedia")
        val size = Point()
        @Suppress("DEPRECATION")
        display.getRealSize(size)
        val raw = RawTouchMapper.map(
            x = x,
            y = y,
            screenWidth = size.x,
            screenHeight = size.y,
            rotation = display.rotation,
            maxX = device.maxX,
            maxY = device.maxY,
        )
        Log.d(
            TAG,
            "map $x,$y screen=${size.x}x${size.y} rot=${display.rotation} -> ${raw.first},${raw.second}",
        )
        return raw
    }

    companion object {
        private const val TAG = "FishBot"
        private const val TAP_HOLD_MS = 40L

        fun create(context: Context): RootBackend {
            val shell = Shell.getShell()
            if (!shell.isRoot) {
                // libsu caches the denied shell; drop it so the next attempt prompts again.
                runCatching { shell.close() }
                throw IllegalStateException(
                    "Root tidak tersedia. Beri izin root ke FishBot di Magisk/KernelSU/APatch.",
                )
            }

            val output = mutableListOf<String>()
            val result = Shell.cmd("getevent -p").to(output).exec()
            if (!result.isSuccess) {
                throw IllegalStateException("getevent -p gagal (exit=${result.code})")
            }
            val device = TouchDeviceParser.parse(output.joinToString("\n"))
                ?: throw IllegalStateException("Touchscreen tidak ditemukan di getevent -p.")

            Log.i(
                TAG,
                "root device ${device.path} \"${device.name}\" ${device.maxX}x${device.maxY}",
            )
            val writer = RootEventWriter(device)
            writer.start()
            return RootBackend(context, device, writer)
        }
    }
}

private class RootEventWriter(private val device: TouchDeviceInfo) {

    private data class Batch(
        val seq: Long,
        val data: ByteArray,
        val delayMs: Long = 0,
        val stop: Boolean = false,
        val guard: (() -> Boolean)? = null,
    )

    private val queue = LinkedBlockingQueue<Batch>()
    private val ready = CountDownLatch(1)
    private val nextSeq = AtomicLong(0L)
    private val completedSeq = AtomicLong(0L)
    private val skippedSeq = ConcurrentHashMap.newKeySet<Long>()

    @Volatile
    private var failure: String? = null

    @Volatile
    private var active = false

    fun start() {
        Thread({
            try {
                val shell = Shell.Builder.create().build()
                if (!shell.isRoot) {
                    failure = "Root shell tidak tersedia."
                    ready.countDown()
                    return@Thread
                }
                shell.execTask(Shell.Task { stdin, stdout, stderr ->
                    val errorText = StringBuilder()
                    Thread {
                        runCatching {
                            stderr.bufferedReader().forEachLine { errorText.appendLine(it) }
                        }
                    }.apply { isDaemon = true }.start()

                    val command =
                        "exec 3<>${device.path} || { echo FAIL; exit 1; }; " +
                            "echo READY; exec dd bs=24 >&3 2>/dev/null\n"
                    stdin.write(command.toByteArray(Charsets.UTF_8))
                    stdin.flush()

                    val reader = stdout.bufferedReader()
                    val first = reader.readLine()
                    if (first != "READY") {
                        failure = "Gagal membuka ${device.path}: ${errorText.toString().trim()}"
                        ready.countDown()
                    } else {
                        active = true
                        ready.countDown()
                        Thread {
                            runCatching { reader.forEachLine { } }
                        }.apply { isDaemon = true }.start()

                        try {
                            while (true) {
                                val batch = queue.take()
                                if (batch.stop) break
                                try {
                                    val allowed = batch.guard?.invoke() ?: true
                                    if (!allowed) {
                                        Log.i("FishBot", "root tap dilewati: frame basi seq=${batch.seq}")
                                        if (skippedSeq.size > 64) skippedSeq.clear()
                                        skippedSeq += batch.seq
                                    } else {
                                        if (batch.delayMs > 0) Thread.sleep(batch.delayMs)
                                        stdin.write(batch.data)
                                        stdin.flush()
                                    }
                                    if (batch.seq > 0L) {
                                        completedSeq.accumulateAndGet(batch.seq) { current, update ->
                                            if (current > update) current else update
                                        }
                                    }
                                } catch (t: Throwable) {
                                    failure = t.message ?: t.javaClass.simpleName
                                    Log.e("FishBot", "root writer gagal: ${failure}", t)
                                    break
                                }
                            }
                        } catch (t: Throwable) {
                            failure = t.message ?: t.javaClass.simpleName
                            Log.e("FishBot", "root writer gagal: ${failure}", t)
                        } finally {
                            active = false
                        }
                    }
                })
            } catch (t: Throwable) {
                failure = t.message ?: t.javaClass.simpleName
                ready.countDown()
            }
        }, "FishBot-root-writer").apply { isDaemon = true }.start()

        if (!ready.await(6, TimeUnit.SECONDS)) {
            failure = "Timeout menunggu root shell. Cek izin root."
        }
        failure?.let { throw IOException(it) }
    }

    fun enqueue(
        data: ByteArray,
        delayMs: Long = 0,
        guard: (() -> Boolean)? = null,
    ): Long {
        val seq = nextSeq.incrementAndGet()
        queue.put(Batch(seq, data, delayMs, guard = guard))
        return seq
    }

    fun isComplete(token: Long): Boolean =
        failure != null || completedSeq.get() >= token

    fun isTapOk(token: Long): Boolean {
        if (failure != null) return false
        if (skippedSeq.remove(token)) return false
        return completedSeq.get() >= token
    }

    fun isHealthy(): Boolean = active && failure == null

    fun stop() {
        queue.offer(Batch(0L, ByteArray(0), stop = true))
    }
}
