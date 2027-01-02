package com.fishbot.adb

import android.util.Log

/**
 * Entry point helper ADB. Dijalankan dari shell lewat app_process:
 * CLASSPATH=<apk> app_process /system/bin com.fishbot.adb.HelperMain <token>
 *
 * Helper mencetak satu baris HELLO <token> <port> ke stdout untuk handshake,
 * lalu tetap hidup setelah stream ADB ditutup (SIGHUP diabaikan oleh shell).
 */
object HelperMain {
    private const val TAG = "FishBot"

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            if (args.isEmpty()) {
                Log.e(TAG, "adb helper butuh token")
                return
            }
            val token = args[0]
            if (!AdbProtocol.isValidToken(token)) {
                Log.e(TAG, "adb helper token tidak valid")
                return
            }
            val injector = AndroidTouchInjector()
            val server = HelperServer(
                token = token,
                injector = injector,
                log = { message -> Log.i(TAG, "adb $message") },
            )
            server.start()
            while (server.isRunning()) {
                Thread.sleep(500)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "adb helper fatal: ${t.message}", t)
        }
    }
}
