package com.fishbot.input

import android.content.Context
import android.content.pm.PackageManager
import android.os.Process
import android.util.Log
import com.topjohnwu.superuser.Shell
import rikka.shizuku.Shizuku

enum class BackendPreference { AUTO, SHIZUKU, ROOT, ADB }

data class BackendStatus(
    val shizukuAlive: Boolean = false,
    val shizukuVersion: Int? = null,
    val shizukuUid: Int? = null,
    val shizukuPermission: Boolean = false,
    val rootGranted: Boolean? = null,
    val adbAvailable: Boolean = false,
    val activeName: String? = null,
    val message: String = "Belum tersambung",
)

object BackendManager {

    private const val TAG = "FishBot"

    @Volatile
    private var appContext: Context? = null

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

        // Cek root senyap: jangan panggil Shell.getShell() di sini karena bisa
        // memunculkan prompt superuser saat auto-check.
        val cachedRoot = runCatching { Shell.getCachedShell()?.isRoot == true }
            .getOrDefault(false)
        val root: Boolean? = when {
            Process.myUid() == 0 -> true
            cachedRoot -> true
            else -> runCatching { Shell.isAppGrantedRoot() }.getOrNull()
        }

        val currentBackend = backend
        val adb = when {
            currentBackend != null && currentBackend.name.startsWith("ADB", ignoreCase = true) ->
                currentBackend.isAlive()
            appContext != null -> runCatching {
                AdbBackend.isStoredEndpointAlive(appContext!!)
            }.getOrDefault(false)
            else -> status.adbAvailable
        }

        status = status.copy(
            shizukuAlive = alive,
            shizukuVersion = version,
            shizukuUid = uid,
            shizukuPermission = permission,
            rootGranted = root,
            adbAvailable = adb,
        )
        return status
    }

    @Synchronized
    fun connect(context: Context, preference: BackendPreference): BackendStatus {
        val app = context.applicationContext
        appContext = app
        closeCurrent()

        val base = refreshBaseStatus()
        val shizukuReady = base.shizukuAlive && base.shizukuPermission

        var lastError: String? = null

        fun connectShizuku(): Boolean {
            return try {
                val instance = ShizukuBackend.create()
                backend = instance
                status = status.copy(
                    activeName = instance.name,
                    message = "Siap: ${instance.name}",
                    shizukuAlive = true,
                    shizukuPermission = true,
                )
                true
            } catch (t: Throwable) {
                lastError = "Shizuku: ${t.message}"
                Log.e(TAG, "gagal init Shizuku", t)
                false
            }
        }

        fun connectRoot(): Boolean {
            return try {
                val instance = RootBackend.create(app)
                backend = instance
                status = status.copy(
                    activeName = instance.name,
                    message = "Siap: ${instance.name}",
                    rootGranted = true,
                )
                true
            } catch (t: Throwable) {
                lastError = "Root: ${t.message}"
                Log.e(TAG, "gagal init root", t)
                false
            }
        }

        fun connectAdb(): Boolean {
            return try {
                val instance = AdbBackend.create(app)
                backend = instance
                status = status.copy(
                    activeName = instance.name,
                    message = "Siap: ${instance.name}",
                    adbAvailable = true,
                )
                true
            } catch (t: Throwable) {
                lastError = "ADB: ${t.message}"
                Log.e(TAG, "gagal init ADB", t)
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

            BackendPreference.ADB -> {
                if (!base.adbAvailable) {
                    lastError = "Helper ADB belum aktif. Sambungkan ulang ADB di menu Tentang."
                } else {
                    connectAdb()
                }
            }

            BackendPreference.AUTO -> {
                var connected = false
                val order = BackendPolicy.autoOrder(
                    shizukuReady = shizukuReady,
                    rootGranted = base.rootGranted == true,
                    adbReady = base.adbAvailable,
                )
                for (kind in order) {
                    val ok = when (kind) {
                        BackendKind.SHIZUKU -> connectShizuku()
                        BackendKind.ROOT -> connectRoot()
                        BackendKind.ADB -> connectAdb()
                    }
                    if (ok) {
                        connected = true
                        break
                    }
                }
                if (!connected) {
                    lastError = BackendPolicy.fallbackMessage(
                        shizukuReady = shizukuReady,
                        rootGranted = base.rootGranted == true,
                        adbReady = base.adbAvailable,
                        lastError = lastError,
                    )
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
