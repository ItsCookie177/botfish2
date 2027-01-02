package com.fishbot.adb

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.Closeable
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** Abstraction injeksi sentuhan supaya watchdog bisa diuji di JVM. */
interface TouchInjector {
    fun injectDown(x: Float, y: Float): Boolean
    fun injectUp(): Boolean
    fun injectTap(x: Float, y: Float, holdMs: Long): Boolean
}

/**
 * Server helper yang berjalan sebagai proses shell (app_process).
 * Listen hanya di 127.0.0.1, wajib token, dan selalu melepas sentuhan
 * saat socket pemilik putus atau heartbeat-nya berhenti.
 *
 * Koneksi dilayani paralel supaya probe/health-check tidak memblokir
 * koneksi utama; hanya pemilik sentuhan yang sedang ditahan yang boleh
 * melepas UP saat socket-nya putus.
 */
class HelperServer(
    private val token: String,
    private val injector: TouchInjector,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val heartbeatTimeoutMs: Long = AdbProtocol.HEARTBEAT_TIMEOUT_MS,
    private val idleExitMs: Long = AdbProtocol.HELPER_IDLE_EXIT_MS,
    private val onHello: (String) -> Unit = { line ->
        println(line)
        System.out.flush()
    },
    private val log: (String) -> Unit = { },
) : Closeable {

    private val running = AtomicBoolean(true)
    private val shutdownRequested = AtomicBoolean(false)
    private val injectLock = Any()
    private val clients = LinkedHashSet<Socket>()
    private val lastActivityAt = AtomicLong(0L)

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var held = false
    @Volatile private var heldOwner: Socket? = null

    fun start() {
        val server = ServerSocket(0, 16, InetAddress.getByName(AdbProtocol.LOOPBACK))
        server.soTimeout = 1_000
        serverSocket = server
        lastActivityAt.set(clock())
        val port = server.localPort
        log("helper listen port=$port")
        onHello(AdbProtocol.hello(token, port))
        Thread({ acceptLoop(server) }, "FishBot-adb-helper").apply { isDaemon = true }.start()
    }

    fun isRunning(): Boolean = running.get()

    private fun acceptLoop(server: ServerSocket) {
        while (running.get() && !shutdownRequested.get()) {
            try {
                val socket = server.accept()
                if (!running.get() || shutdownRequested.get()) {
                    runCatching { socket.close() }
                    break
                }
                lastActivityAt.set(clock())
                synchronized(clients) { clients.add(socket) }
                Thread({ serveClient(socket) }, "FishBot-adb-client").apply {
                    isDaemon = true
                }.start()
            } catch (e: SocketTimeoutException) {
                if (!running.get() || shutdownRequested.get()) break
                val idle = synchronized(clients) { clients.isEmpty() } &&
                    clock() - lastActivityAt.get() > idleExitMs
                if (idle) {
                    log("helper idle exit")
                    break
                }
            } catch (t: Throwable) {
                if (running.get() && !shutdownRequested.get()) {
                    log("helper accept error: ${t.message}")
                }
            }
        }
        stop()
    }

    private fun serveClient(socket: Socket) {
        var authed = false
        try {
            // Batas waktu auth cukup longgar; setelah auth baru pakai polling
            // pendek supaya watchdog heartbeat cepat bereaksi.
            socket.soTimeout = maxOf(heartbeatTimeoutMs, 2_000L).toInt()
            socket.tcpNoDelay = true
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))

            val authLine = reader.readLine() ?: return
            val supplied = AdbProtocol.parseAuth(authLine)
            if (supplied == null || !constantTimeEquals(supplied, token)) {
                log("helper auth ditolak")
                return
            }
            authed = true
            var lastSeenAt = clock()
            reply(writer, AdbProtocol.ok())
            socket.soTimeout = minOf(heartbeatTimeoutMs, 250L).coerceAtLeast(50L).toInt()

            val target = AdbProtocol.TouchTarget()
            while (running.get() && !shutdownRequested.get()) {
                val line = try {
                    reader.readLine()
                } catch (e: SocketTimeoutException) {
                    // Tidak ada data dalam heartbeat timeout: lepas sentuhan milik socket ini.
                    if (clock() - lastSeenAt >= heartbeatTimeoutMs) {
                        releaseIfOwner(socket)
                    }
                    continue
                } ?: break
                lastSeenAt = clock()

                try {
                    when {
                        line == AdbProtocol.ping() -> reply(writer, AdbProtocol.pong())

                        line == AdbProtocol.up() -> {
                            releaseIfOwner(socket)
                            reply(writer, AdbProtocol.ok())
                        }

                        line == AdbProtocol.shutdown() -> {
                            releaseIfOwner(socket)
                            reply(writer, AdbProtocol.ok())
                            shutdownRequested.set(true)
                            break
                        }

                        line.startsWith("DOWN ") -> {
                            if (!AdbProtocol.parseDown(line, target)) {
                                reply(writer, "ERR bad-down")
                                continue
                            }
                            val ok = synchronized(injectLock) {
                                if (held) releaseLocked()
                                val result = runCatching {
                                    injector.injectDown(target.x, target.y)
                                }.getOrDefault(false)
                                if (result) {
                                    held = true
                                    heldOwner = socket
                                }
                                result
                            }
                            if (ok) {
                                reply(writer, AdbProtocol.ok())
                            } else {
                                reply(writer, "ERR inject")
                            }
                        }

                        line.startsWith("TAP ") -> {
                            val hold = AdbProtocol.parseTap(line, target)
                            if (hold == null) {
                                reply(writer, "ERR bad-tap")
                                continue
                            }
                            val ok = synchronized(injectLock) {
                                if (held) releaseLocked()
                                runCatching {
                                    injector.injectTap(target.x, target.y, hold)
                                }.getOrDefault(false)
                            }
                            reply(writer, if (ok) AdbProtocol.ok() else "ERR inject")
                        }

                        else -> reply(writer, "ERR unknown")
                    }
                } catch (t: Throwable) {
                    log("helper command error: ${t.message}")
                    break
                }
            }
        } catch (t: Throwable) {
            if (authed) log("helper client error: ${t.message}")
        } finally {
            releaseIfOwner(socket)
            synchronized(clients) { clients.remove(socket) }
            lastActivityAt.set(clock())
            runCatching { socket.close() }
            if (shutdownRequested.get()) {
                stop()
            }
        }
    }

    private fun reply(writer: BufferedWriter, text: String) {
        writer.write(text)
        writer.write("\n")
        writer.flush()
    }

    private fun releaseIfOwner(socket: Socket) {
        synchronized(injectLock) {
            if (held && heldOwner === socket) {
                releaseLocked()
                log("helper auto-release UP")
            }
        }
    }

    private fun releaseLocked() {
        if (!held) return
        held = false
        heldOwner = null
        runCatching { injector.injectUp() }
            .onFailure { log("helper release gagal: ${it.message}") }
    }

    private fun stop() {
        if (!running.getAndSet(false)) return
        shutdownRequested.set(true)
        runCatching { serverSocket?.close() }
        val snapshot = synchronized(clients) {
            val copy = clients.toList()
            clients.clear()
            copy
        }
        snapshot.forEach { socket -> runCatching { socket.close() } }
        synchronized(injectLock) {
            if (held) {
                releaseLocked()
                log("helper auto-release UP")
            }
        }
    }

    override fun close() = stop()

    private fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
}
