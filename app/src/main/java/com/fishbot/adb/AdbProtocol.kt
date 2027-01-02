package com.fishbot.adb

import java.security.SecureRandom
import java.util.Base64
import kotlin.math.roundToInt

/**
 * Protokol line-based antara app dan helper ADB (127.0.0.1, token acak).
 * Semua fungsi murni supaya bisa diuji di JVM tanpa Android.
 */
object AdbProtocol {
    const val LOOPBACK = "127.0.0.1"
    const val TOKEN_BYTES = 32
    const val HEARTBEAT_INTERVAL_MS = 250L
    const val HEARTBEAT_TIMEOUT_MS = 1_500L
    const val HANDSHAKE_TIMEOUT_MS = 8_000L
    const val COMMAND_TIMEOUT_MS = 2_500L
    const val HELPER_IDLE_EXIT_MS = 10 * 60_000L

    private val pairingCodeRegex = Regex("^\\d{6}$")
    private val secureRandom = SecureRandom()

    fun isValidPairingCode(code: String): Boolean = pairingCodeRegex.matches(code.trim())

    fun newToken(): String {
        val bytes = ByteArray(TOKEN_BYTES)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun isValidToken(token: String): Boolean = token.length >= 16

    fun hello(token: String, port: Int): String = "HELLO $token $port"

    fun auth(token: String): String = "AUTH $token"

    fun ping(): String = "PING"

    fun pong(): String = "PONG"

    fun ok(): String = "OK"

    fun down(x: Float, y: Float): String =
        "DOWN ${formatCoord(x)} ${formatCoord(y)}"

    fun up(): String = "UP"

    fun shutdown(): String = "SHUTDOWN"

    fun tap(x: Float, y: Float, holdMs: Long): String =
        "TAP ${formatCoord(x)} ${formatCoord(y)} ${holdMs.coerceIn(1L, 2_000L)}"

    fun parseHello(line: String): Pair<String, Int>? {
        val parts = line.trim().split(' ')
        if (parts.size != 3 || parts[0] != "HELLO") return null
        val token = parts[1]
        val port = parts[2].toIntOrNull() ?: return null
        if (token.length < 16 || port !in 1..65535) return null
        return token to port
    }

    fun parseAuth(line: String): String? {
        val parts = line.trim().split(' ')
        if (parts.size != 2 || parts[0] != "AUTH") return null
        return parts[1].takeIf { it.length >= 16 }
    }

    fun parseDown(line: String, out: TouchTarget): Boolean {
        val parts = line.trim().split(' ')
        if (parts.size != 3 || parts[0] != "DOWN") return false
        val x = parts[1].toFloatOrNull() ?: return false
        val y = parts[2].toFloatOrNull() ?: return false
        if (!x.isFinite() || !y.isFinite()) return false
        out.x = x
        out.y = y
        return true
    }

    fun parseTap(line: String, out: TouchTarget): Long? {
        val parts = line.trim().split(' ')
        if (parts.size != 4 || parts[0] != "TAP") return null
        val x = parts[1].toFloatOrNull() ?: return null
        val y = parts[2].toFloatOrNull() ?: return null
        val hold = parts[3].toLongOrNull() ?: return null
        if (!x.isFinite() || !y.isFinite()) return null
        out.x = x
        out.y = y
        return hold.coerceIn(1L, 2_000L)
    }

    class TouchTarget {
        var x: Float = 0f
        var y: Float = 0f
    }

    private fun formatCoord(value: Float): String {
        // Preserve sub-pixel positions but avoid scientific notation/excess digits.
        val rounded = (value * 100f).roundToInt()
        return (rounded / 100f).toString()
    }
}
