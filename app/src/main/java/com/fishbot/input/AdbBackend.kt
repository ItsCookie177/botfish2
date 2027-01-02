package com.fishbot.input

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.fishbot.adb.AdbPrefs
import com.fishbot.adb.HelperConnection
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Backend ADB: mengetuk lewat helper shell di 127.0.0.1 (socket persisten,
 * bukan spawn proses per event). Helper tetap hidup walau sesi ADB ditutup.
 */
class AdbBackend private constructor(
    private val connection: HelperConnection,
) : InputBackend {

    override val name: String = "ADB FishBot"

    private val executor: ExecutorService =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "FishBot-adb-inject").apply { isDaemon = true }
        }

    @Volatile private var lastDownX = 0f
    @Volatile private var lastDownY = 0f
    private val nextToken = AtomicLong(0L)
    private val completedToken = AtomicLong(0L)
    private val tapResults = ConcurrentHashMap<Long, Boolean>()

    override fun down(x: Float, y: Float): Long {
        val at = SystemClock.elapsedRealtimeNanos()
        executor.execute {
            lastDownX = x
            lastDownY = y
            val ok = connection.down(x, y)
            Log.i(TAG, "adb DOWN $x,$y ok=$ok")
        }
        return at
    }

    override fun up(): Long {
        val at = SystemClock.elapsedRealtimeNanos()
        executor.execute {
            val ok = connection.up()
            Log.i(TAG, "adb UP $lastDownX,$lastDownY ok=$ok")
        }
        return at
    }

    override fun tap(x: Float, y: Float): Long = tap(x, y, TAP_HOLD_MS)

    override fun tap(x: Float, y: Float, holdMs: Long): Long {
        val at = SystemClock.elapsedRealtimeNanos()
        executor.execute { performTap(x, y, holdMs, at, 0L, recordResult = false) }
        return at
    }

    override fun tapTracked(x: Float, y: Float, holdMs: Long): Long {
        val token = nextToken.incrementAndGet()
        val at = SystemClock.elapsedRealtimeNanos()
        executor.execute { performTap(x, y, holdMs, at, token, recordResult = true) }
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
                Log.i(TAG, "adb TAP dilewati: frame basi token=$token")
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

    override fun isAlive(): Boolean = connection.isAlive()

    override fun close() {
        executor.shutdownNow()
        connection.close()
    }

    private fun performTap(
        x: Float,
        y: Float,
        holdMs: Long,
        queuedAt: Long,
        token: Long,
        recordResult: Boolean,
    ) {
        val ok = runCatching { connection.tap(x, y, holdMs) }.getOrDefault(false)
        if (recordResult && token > 0L) tapResults[token] = ok
        markComplete(token)
        Log.i(
            TAG,
            "adb TAP $x,$y token=$token ok=$ok hold=${holdMs}ms " +
                "send=${(SystemClock.elapsedRealtimeNanos() - queuedAt) / 1_000_000}ms",
        )
    }

    private fun markComplete(token: Long) {
        if (token > 0L) {
            completedToken.accumulateAndGet(token) { current, update ->
                if (current > update) current else update
            }
        }
    }

    companion object {
        private const val TAG = "FishBot"
        private const val TAP_HOLD_MS = 40L

        fun create(context: Context): AdbBackend {
            val prefs = AdbPrefs(context)
            val endpoint = prefs.endpoint()
                ?: throw IOException("Helper ADB belum terpasang. Pairing ulang.")
            val token = prefs.helperToken
                ?: throw IOException("Token helper ADB hilang. Pairing ulang.")
            val connection = HelperConnection(endpoint, token)
            if (!connection.connect()) {
                throw IOException("Helper ADB tidak merespons. Coba sambungkan ulang.")
            }
            return AdbBackend(connection)
        }

        private const val PROBE_TRUE_TTL_MS = 1_000L
        private const val PROBE_FALSE_TTL_MS = 250L
        private val probeLock = Any()
        private var probeKey: String? = null
        private var probeAt = 0L
        private var probeResult = false

        fun isStoredEndpointAlive(context: Context): Boolean {
            val prefs = AdbPrefs(context)
            val endpoint = prefs.endpoint() ?: return false
            val token = prefs.helperToken ?: return false
            val key = "${endpoint.host}:${endpoint.port}:$token"
            synchronized(probeLock) {
                val now = SystemClock.elapsedRealtime()
                val ttl = if (probeResult) PROBE_TRUE_TTL_MS else PROBE_FALSE_TTL_MS
                if (key == probeKey && now - probeAt < ttl) return probeResult
                val result = HelperConnection.probe(endpoint, token)
                probeKey = key
                probeAt = now
                probeResult = result
                return result
            }
        }

        /** Paksa probe berikutnya benar-benar membuka socket baru. */
        fun invalidateProbeCache() {
            synchronized(probeLock) {
                probeKey = null
                probeAt = 0L
                probeResult = false
            }
        }
    }
}
