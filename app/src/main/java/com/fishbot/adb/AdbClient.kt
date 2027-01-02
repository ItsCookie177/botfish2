package com.fishbot.adb

import android.os.Build
import android.util.Log
import android.content.Context
import android.content.pm.PackageManager
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbStream
import io.github.muntashirakon.adb.PairingConnectionCtx
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.net.SocketTimeoutException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.PrivateKey
import java.security.cert.Certificate
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Pembungkus libadb: koneksi TLS + shell + tcpip. */
class FishAdbManager(
    private val keys: AdbKeyStore.KeyMaterial,
    abortOnUnauthorised: Boolean = true,
    timeoutSeconds: Long = 6,
) : AbsAdbConnectionManager() {
    init {
        setApi(Build.VERSION.SDK_INT)
        setTimeout(timeoutSeconds, TimeUnit.SECONDS)
        setThrowOnUnauthorised(abortOnUnauthorised)
    }

    override fun getPrivateKey(): PrivateKey = keys.privateKey

    override fun getCertificate(): Certificate = keys.certificate

    override fun getDeviceName(): String = "FishBot"
}

object AdbClient {
    private const val TAG = "FishBot"
    private const val MAX_SHELL_OUTPUT = 64 * 1024

    /** Probe TCP singkat untuk membedakan adbd yang hidup dari port yang tertutup. */
    fun isPortOpen(host: String, port: Int, timeoutMs: Int = 500): Boolean {
        if (port !in 1..65535) return false
        val open = runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        }.getOrDefault(false)
        Log.i(TAG, "ADB port probe $host:$port open=$open timeout=${timeoutMs}ms")
        return open
    }

    /** Pairing dengan batas waktu supaya socket yang menggantung tidak mengunci UI. */
    fun pair(
        host: String,
        port: Int,
        code: String,
        keys: AdbKeyStore.KeyMaterial,
        timeoutMs: Long = 15_000L,
    ) {
        val ctx = PairingConnectionCtx(
            host,
            port,
            code.trim().toByteArray(Charsets.UTF_8),
            keys.privateKey,
            keys.certificate,
            "FishBot",
        )
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "FishBot-adb-pair").apply { isDaemon = true }
        }
        try {
            val future = executor.submit { ctx.start() }
            try {
                future.get(timeoutMs, TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                runCatching { ctx.close() }
                future.cancel(true)
                throw SocketTimeoutException("Pairing timeout")
            } catch (e: ExecutionException) {
                throw e.cause ?: e
            }
        } finally {
            runCatching { ctx.close() }
            executor.shutdownNow()
        }
    }

    fun connect(
        keys: AdbKeyStore.KeyMaterial,
        host: String,
        port: Int,
    ): FishAdbManager {
        val manager = FishAdbManager(keys)
        Log.i(TAG, "ADB connect start transport=$host:$port mode=${if (host == AdbProtocol.LOOPBACK) "plain" else "TLS"}")
        try {
            val ok = manager.connect(host, port)
            Log.i(TAG, "ADB connect response transport=$host:$port connected=$ok")
            if (!ok) {
                runCatching { manager.disconnect() }
                throw IOException("Koneksi ADB ditolak.")
            }
        } catch (t: Throwable) {
            Log.w(TAG, "ADB connect failed transport=$host:$port error=${t::class.java.simpleName}: ${t.message}")
            runCatching { manager.disconnect() }
            runCatching { manager.close() }
            throw t
        }
        return manager
    }

    /** Connect ulang sampai user menyetujui key pada dialog adbd. */
    fun connectWaitingForApproval(
        keys: AdbKeyStore.KeyMaterial,
        host: String,
        port: Int,
        deadlineMs: Long,
        onWaiting: () -> Unit,
    ): FishAdbManager {
        val timeoutSeconds = (deadlineMs / 1_000L).coerceAtLeast(30L)
        val manager = FishAdbManager(
            keys = keys,
            abortOnUnauthorised = false,
            timeoutSeconds = timeoutSeconds,
        )
        Log.i(TAG, "ADB approval connect start transport=$host:$port timeout=${timeoutSeconds}s")
        onWaiting()
        try {
            val ok = manager.connect(host, port)
            Log.i(TAG, "ADB approval connect response transport=$host:$port connected=$ok")
            if (ok) return manager
            throw SocketTimeoutException("Menunggu persetujuan debugging USB timeout")
        } catch (t: Throwable) {
            runCatching { manager.disconnect() }
            runCatching { manager.close() }
            throw t
        }
    }

    fun shell(manager: FishAdbManager, command: String, timeoutMs: Long = 10_000L): String {
        val wrapped = "($command) 2>&1; echo __RC=\$?"
        val stream = manager.openStream("shell:$wrapped")
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "FishBot-adb-shell").apply { isDaemon = true }
        }
        try {
            val future = executor.submit<String> {
                val input = stream.openInputStream()
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    output.write(buffer, 0, read)
                    total += read
                    if (total > MAX_SHELL_OUTPUT) break
                }
                output.toString(Charsets.UTF_8.name())
            }
            return try {
                future.get(timeoutMs, TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                runCatching { stream.close() }
                future.cancel(true)
                throw IOException("Perintah ADB timeout")
            } catch (e: ExecutionException) {
                throw e.cause ?: e
            }
        } finally {
            runCatching { stream.close() }
            executor.shutdownNow()
        }
    }

    /**
     * Jalankan helper di stream shell. Helper mencetak HELLO <token> <port>
     * lalu stream ditutup; shell sudah mengabaikan SIGHUP sehingga helper
     * tetap hidup terpisah dari sesi ADB.
     */
    fun launchHelper(
        manager: FishAdbManager,
        sourceDir: String,
        token: String,
    ): Int {
        val command =
            "trap '' HUP; " +
                "CLASSPATH=${shellQuote(sourceDir)} /system/bin/app_process /system/bin " +
                "com.fishbot.adb.HelperMain $token 2>/dev/null"
        val stream = manager.openStream("shell:$command")
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "FishBot-adb-helper-start").apply { isDaemon = true }
        }
        try {
            val future = executor.submit<Int> {
                val reader = BufferedReader(
                    InputStreamReader(stream.openInputStream(), Charsets.UTF_8),
                )
                val line = reader.readLine()
                    ?: throw IOException("Helper ADB tidak mengirim handshake.")
                val hello = AdbProtocol.parseHello(line)
                    ?: throw IOException("Handshake helper tidak valid.")
                if (hello.first != token) throw IOException("Token helper tidak cocok.")
                hello.second
            }
            return try {
                future.get(AdbProtocol.HANDSHAKE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                runCatching { stream.close() }
                future.cancel(true)
                throw IOException("Helper ADB timeout handshake")
            } catch (e: ExecutionException) {
                throw e.cause ?: e
            }
        } finally {
            runCatching { stream.close() }
            executor.shutdownNow()
        }
    }

    data class GrantResult(
        val success: Boolean,
        val permissionGranted: Boolean,
        val output: String,
    )

    fun grantWriteSecureSettings(
        manager: FishAdbManager,
        context: Context,
        packageName: String,
    ): GrantResult {
        val output = runCatching {
            shell(manager, "pm grant $packageName android.permission.WRITE_SECURE_SETTINGS")
        }.getOrElse {
            val detail = "exception=${it::class.java.simpleName}: ${it.message}"
            Log.e(TAG, "pm grant error $detail", it)
            return GrantResult(false, hasWriteSecureSettings(context), detail)
        }
        val permissionGranted = hasWriteSecureSettings(context)
        val rc = Regex("__RC=(-?\\d+)").find(output)?.groupValues?.get(1)?.toIntOrNull()
        val ok = rc == 0 && permissionGranted
        Log.i(
            TAG,
            "pm grant output=${output.trim().ifBlank { "<empty>" }} " +
                "rc=${rc ?: "unknown"} " +
                "checkSelfPermission=$permissionGranted",
        )
        return GrantResult(ok, permissionGranted, output)
    }

    private fun hasWriteSecureSettings(context: Context): Boolean =
        context.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    fun enableTcpip(manager: FishAdbManager, port: Int): Boolean = runCatching {
        val stream: AdbStream = manager.openStream("tcpip:$port")
        try {
            runCatching {
                val input = stream.openInputStream()
                input.read()
            }
        } finally {
            runCatching { stream.close() }
        }
        true
    }.getOrElse {
        Log.w(TAG, "tcpip:$port gagal: ${it.message}")
        false
    }

    fun disableTcpip(manager: FishAdbManager): Boolean = runCatching {
        val stream: AdbStream = manager.openStream("usb:")
        try {
            runCatching { stream.openInputStream().read() }
        } finally {
            runCatching { stream.close() }
        }
        true
    }.getOrElse {
        Log.w(TAG, "usb: gagal: ${it.message}")
        false
    }

    fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
