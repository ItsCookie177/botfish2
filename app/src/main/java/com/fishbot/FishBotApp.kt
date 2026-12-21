package com.fishbot

import android.app.Application
import android.util.Log
import com.fishbot.data.SessionRecorder
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.io.File

class FishBotApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val dir = getExternalFilesDir(null) ?: filesDir
                File(dir, "crash.txt").writeText(
                    "thread=${thread.name}\n${Log.getStackTraceString(error)}",
                )
            }
            previous?.uncaughtException(thread, error)
        }
        runCatching { HiddenApiBypass.addHiddenApiExemptions("") }
            .onFailure { Log.w("FishBot", "HiddenApiBypass gagal: ${it.message}") }
        SessionRecorder.start(this)
        if (!BuildConfig.DEBUG) {
            runCatching { File(getExternalFilesDir(null), "logs").deleteRecursively() }
        }
    }
}
