package com.fishbot.input

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.topjohnwu.superuser.Shell
import rikka.shizuku.Shizuku

enum class BackendPreference { AUTO, SHIZUKU, ROOT }

data class BackendStatus(
    val shizukuAlive: Boolean = false,
    val shizukuVersion: Int? = null,
    val shizukuUid: Int? = null,
    val shizukuPermission: Boolean = false,
    val rootGranted: Boolean? = null,
    val activeName: String? = null,
    val message: String = "Belum tersambung",
)

object BackendManager {

    private const val TAG = "FishBot"

    @Volatile
    private var backend: InputBackend? = null

    @Volatile
    private var status = BackendStatus()

    fun current(): InputBackend? = backend

    fun status(): BackendStatus = status

    fun refreshBaseStatus(): BackendStatus {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val version = if (alive) runCatching { Shizuku.getVersion() }.getOrNull() else null
        val uid = if (alive) runCatching { Shizuku.getUid() }.getOrNull() else null
        val permission = if (alive) {
            runCatching {
                !Shizuku.isPreV11() &&
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        } else {
            false
        }
        val root = runCatching { Shell.isAppGrantedRoot() }.getOrNull()

        status = status.copy(
            shizukuAlive = alive,
            shizukuVersion = version,
            shizukuUid = uid,
            shizukuPermission = permission,
            rootGranted = root,
        )
        return status
    }

    @Synchronized
    fun connect(context: Context, preference: BackendPreference): BackendStatus {
        val appContext = context.applicationContext
        closeCurrent()

        val base = refreshBaseStatus()
        val shizukuReady = base.shizukuAlive && base.shizukuPermission

        var lastError: String? = null

        fun connectShizuku(): Boolean {
            return try {
                val instance = ShizukuBackend.create()
                backend = instance
                status = status.copy(activeName = instance.name, message = "Siap: ${instance.name}")
                true
            } catch (t: Throwable) {
                lastError = "Shizuku: ${t.message}"
                Log.e(TAG, "gagal init Shizuku", t)
                false
            }
        }

        fun connectRoot(): Boolean {
            return try {
                val instance = RootBackend.create(appContext)
                backend = instance
                status = status.copy(activeName = instance.name, message = "Siap: ${instance.name}")
                true
            } catch (t: Throwable) {
                lastError = "Root: ${t.message}"
                Log.e(TAG, "gagal init root", t)
                false
            }
        }

        when (preference) {
            BackendPreference.SHIZUKU -> {
                if (!shizukuReady) {
                    lastError = if (!base.shizukuAlive) {
                        "Shizuku binder tidak hidup."
                    } else {
                        "Izin Shizuku belum diberikan."
                    }
                } else {
                    connectShizuku()
                }
            }

            BackendPreference.ROOT -> connectRoot()

            BackendPreference.AUTO -> {
                if (shizukuReady) {
                    if (!connectShizuku()) connectRoot()
                } else {
                    if (!connectRoot()) {
                        lastError =
                            "Tidak ada backend. Aktifkan Shizuku + izin, atau beri izin root."
                    }
                }
            }
        }

        if (backend == null) {
            status = status.copy(
                activeName = null,
                message = lastError ?: "Backend tidak tersedia.",
            )
        }
        return status
    }

    @Synchronized
    fun disconnect() {
        closeCurrent()
        status = status.copy(activeName = null, message = "Backend dimatikan.")
    }

    private fun closeCurrent() {
        runCatching { backend?.close() }
        backend = null
    }
}
