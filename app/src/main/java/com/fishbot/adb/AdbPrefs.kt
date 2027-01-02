package com.fishbot.adb

import android.content.Context

data class AdbEndpoint(val host: String, val port: Int)

/** Preferensi ADB lokal (SharedPreferences sinkron, ukuran kecil). */
class AdbPrefs(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("fishbot_adb", Context.MODE_PRIVATE)

    var helperPort: Int
        get() = prefs.getInt(KEY_PORT, -1)
        set(value) = prefs.edit().putInt(KEY_PORT, value).apply()

    var helperToken: String?
        get() = prefs.getString(KEY_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_TOKEN, value).apply()

    var tcpMode: Boolean
        get() = prefs.getBoolean(KEY_TCP, false)
        set(value) = prefs.edit().putBoolean(KEY_TCP, value).apply()

    var tcpPort: Int
        get() = prefs.getInt(KEY_TCP_PORT, AdbSetupManager.TCP_PORT)
            .takeIf { it in 1..65535 } ?: AdbSetupManager.TCP_PORT
        set(value) {
            if (value in 1..65535) prefs.edit().putInt(KEY_TCP_PORT, value).apply()
        }

    var experimentalNoWifi: Boolean
        get() = prefs.getBoolean(KEY_NO_WIFI, false)
        set(value) = prefs.edit().putBoolean(KEY_NO_WIFI, value).apply()

    var autoStart: Boolean
        get() = prefs.getBoolean(KEY_AUTO_START, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_START, value).apply()

    fun endpoint(): AdbEndpoint? {
        val port = helperPort
        val token = helperToken
        if (port !in 1..65535 || token.isNullOrBlank()) return null
        return AdbEndpoint(AdbProtocol.LOOPBACK, port)
    }

    fun saveHelper(endpoint: AdbEndpoint, token: String) {
        prefs.edit()
            .putInt(KEY_PORT, endpoint.port)
            .putString(KEY_TOKEN, token)
            .apply()
    }

    fun clearHelper() {
        prefs.edit()
            .remove(KEY_PORT)
            .remove(KEY_TOKEN)
            .apply()
    }

    var lastHost: String?
        get() = prefs.getString(KEY_LAST_HOST, null)
        set(value) = prefs.edit().putString(KEY_LAST_HOST, value).apply()

    var lastPort: Int
        get() = prefs.getInt(KEY_LAST_PORT, -1)
        set(value) = prefs.edit().putInt(KEY_LAST_PORT, value).apply()

    fun lastConnectEndpoint(): AdbEndpoint? {
        val host = lastHost
        val port = lastPort
        if (host.isNullOrBlank() || port !in 1..65535) return null
        return AdbEndpoint(host, port)
    }

    fun saveLastConnect(endpoint: AdbEndpoint) {
        prefs.edit()
            .putString(KEY_LAST_HOST, endpoint.host)
            .putInt(KEY_LAST_PORT, endpoint.port)
            .apply()
    }

    fun clearLastConnect() {
        prefs.edit()
            .remove(KEY_LAST_HOST)
            .remove(KEY_LAST_PORT)
            .apply()
    }

    fun resetAll() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val KEY_PORT = "helper_port"
        const val KEY_TOKEN = "helper_token"
        const val KEY_TCP = "tcp_mode"
        const val KEY_TCP_PORT = "tcp_port"
        const val KEY_NO_WIFI = "experimental_no_wifi"
        const val KEY_AUTO_START = "auto_start"
        const val KEY_LAST_HOST = "last_host"
        const val KEY_LAST_PORT = "last_port"
    }
}
