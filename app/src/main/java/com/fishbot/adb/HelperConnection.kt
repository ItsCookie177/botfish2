package com.fishbot.adb

import android.os.SystemClock
import android.util.Log
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.Closeable
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Koneksi persisten ke helper ADB di 127.0.0.1. Satu socket dipakai untuk
 * semua event sentuh; heartbeat dikirim berkala supaya helper tidak
 * melepas DOWN saat bot sedang menahan sentuhan.
 */
class HelperConnection(
    private val endpoint: AdbEndpoint,
    private val token: String,
) : Closeable {

    private val lock = Any()
    private var socket: Socket? = null
    private var reader: BufferedReader? = null
    private var writer: BufferedWriter? = null
    @Volatile private var alive = false
    @Volatile private var lastPongAt = 0L
    private var heartbeatThread: Thread? = null

    fun connect(connectTimeoutMs: Int = CONNECT_TIMEOUT_MS): Boolean {
        synchronized(lock) {
            if (alive) return true
            try {
                val s = Socket()
                s.tcpNoDelay = true
                s.connect(
                    InetSocketAddress(endpoint.host, endpoint.port),
                    connectTimeoutMs,
                )
                s.soTimeout = COMMAND_TIMEOUT_MS
                val r = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                val w = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
                w.write(AdbProtocol.auth(token))
                w.write("\n")
                w.flush()
                val reply = r.readLine()
                if (reply != AdbProtocol.ok()) {
                    runCatching { s.close() }
                    return false
                }
                socket = s
                reader = r
                writer = w
                alive = true
                lastPongAt = SystemClock.elapsedRealtime()
                startHeartbeat()
                Log.i(TAG, "adb helper connected ${endpoint.host}:${endpoint.port}")
                return true
            } catch (t: Throwable) {
                Log.w(TAG, "adb helper connect gagal: ${t.message}")
                closeLocked()
                return false
            }
        }
    }

    fun isAlive(): Boolean =
        alive &&
            SystemClock.elapsedRealtime() - lastPongAt < AdbProtocol.HEARTBEAT_TIMEOUT_MS * 2

    fun down(x: Float, y: Float): Boolean = command(AdbProtocol.down(x, y)) { it == AdbProtocol.ok() }

    fun up(): Boolean = command(AdbProtocol.up()) { it == AdbProtocol.ok() }

    fun tap(x: Float, y: Float, holdMs: Long): Boolean =
        command(AdbProtocol.tap(x, y, holdMs), AdbProtocol.COMMAND_TIMEOUT_MS * 2L) {
            it == AdbProtocol.ok()
        }

    fun shutdown(): Boolean = command(AdbProtocol.shutdown()) { it == AdbProtocol.ok() }

    private fun command(
        line: String,
        timeoutMs: Long = AdbProtocol.COMMAND_TIMEOUT_MS.toLong(),
        accept: (String) -> Boolean,
    ): Boolean {
        synchronized(lock) {
            if (!alive) return false
            return try {
                val s = socket ?: return false
                s.soTimeout = timeoutMs.toInt()
                val w = writer ?: return false
                val r = reader ?: return false
                w.write(line)
                w.write("\n")
                w.flush()
                val reply = r.readLine() ?: run {
                    closeLocked()
                    return false
                }
                if (line == AdbProtocol.ping()) {
                    lastPongAt = SystemClock.elapsedRealtime()
                }
                accept(reply)
            } catch (t: Throwable) {
                Log.w(TAG, "adb helper command gagal: ${t.message}")
                closeLocked()
                false
            }
        }
    }

    private fun startHeartbeat() {
        heartbeatThread?.interrupt()
        heartbeatThread = Thread({
            while (alive) {
                val ok = runCatching {
                    command(AdbProtocol.ping()) { it == AdbProtocol.pong() }
                }.getOrDefault(false)
                if (!ok) {
                    close()
                    break
                }
                runCatching { Thread.sleep(AdbProtocol.HEARTBEAT_INTERVAL_MS) }
            }
        }, "FishBot-adb-heartbeat").apply {
            isDaemon = true
            start()
        }
    }

    private fun closeLocked() {
        alive = false
        runCatching { socket?.close() }
        socket = null
        reader = null
        writer = null
    }

    override fun close() {
        synchronized(lock) {
            closeLocked()
            heartbeatThread?.interrupt()
            heartbeatThread = null
        }
    }

    companion object {
        private const val TAG = "FishBot"
        private const val CONNECT_TIMEOUT_MS = 1_200
        private const val COMMAND_TIMEOUT_MS = 1_500

        /** Cek cepat apakah endpoint helper masih hidup (untuk auto-deteksi). */
        fun probe(endpoint: AdbEndpoint, token: String): Boolean {
            val connection = HelperConnection(endpoint, token)
            return try {
                if (!connection.connect(PROBE_CONNECT_TIMEOUT_MS)) return false
                connection.command(AdbProtocol.ping(), 600L) { it == AdbProtocol.pong() }
            } catch (t: Throwable) {
                false
            } finally {
                connection.close()
            }
        }

        private const val PROBE_CONNECT_TIMEOUT_MS = 350
    }
}
