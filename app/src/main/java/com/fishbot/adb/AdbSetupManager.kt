package com.fishbot.adb

import android.content.Context
import android.os.Build
import android.util.Log
import com.fishbot.input.AdbBackend
import io.github.muntashirakon.adb.AdbAuthenticationFailedException
import io.github.muntashirakon.adb.AdbPairingRequiredException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Orkestrator setup ADB: pairing lewat mDNS + kode dari notifikasi RemoteInput,
 * koneksi TLS, pm grant WRITE_SECURE_SETTINGS, lalu menjalankan helper shell
 * yang terpisah dari sesi ADB.
 */
object AdbSetupManager {
    private const val TAG = "FishBot"
    const val TCP_PORT = 5555
    const val DISCOVERY_TIMEOUT_MS = 20_000L
    private const val WIFI_WAIT_TIMEOUT_MS = 120_000L
    private const val APPROVAL_TIMEOUT_MS = 120_000L

    enum class Phase {
        IDLE,
        CHECKING,
        SEARCHING,
        WAITING_CODE,
        CONNECTING,
        WAITING_APPROVAL,
        SETTING_UP,
        CONNECTED,
        ERROR,
    }

    enum class ErrorKind {
        UNSUPPORTED,
        WIFI_OFF,
        DEVELOPER_OPTIONS_OFF,
        WIRELESS_DEBUGGING_OFF,
        NOTIFICATION_DENIED,
        PAIRING_PORT_NOT_FOUND,
        CONNECT_PORT_NOT_FOUND,
        WRONG_CODE,
        PAIRING_TIMEOUT,
        APPROVAL_TIMEOUT,
        AUTH_FAILED,
        CONNECT_FAILED,
        GRANT_FAILED,
        HELPER_FAILED,
        NO_HELPER,
        PAIRING_FAILED,
        UNKNOWN,
    }

    data class State(
        val phase: Phase = Phase.IDLE,
        val message: String = "",
        val error: ErrorKind? = null,
        val host: String? = null,
        val port: Int? = null,
        /** True untuk alur pairing manual: VM otomatis memilih backend ADB setelah sukses. */
        val selectAdb: Boolean = false,
    ) {
        val busy: Boolean
            get() = phase == Phase.CHECKING ||
                phase == Phase.SEARCHING ||
                phase == Phase.WAITING_CODE ||
                phase == Phase.CONNECTING ||
                phase == Phase.WAITING_APPROVAL ||
                phase == Phase.SETTING_UP
    }

    enum class PortState {
        UNKNOWN,
        CHECKING,
        CLOSED,
        OPEN_APPROVAL,
        OPEN_AUTHORIZED,
        OPEN_REJECTED,
    }

    suspend fun probeLocalPort(context: Context): PortState = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val prefs = AdbPrefs(app)
        val port = prefs.tcpPort
        if (!AdbClient.isPortOpen(AdbProtocol.LOOPBACK, port)) {
            Log.i(TAG, "ADB probe result port=$port state=CLOSED")
            return@withContext PortState.CLOSED
        }
        val keys = AdbKeyStore(app).loadExisting()
        if (keys == null) {
            Log.i(TAG, "ADB probe result port=$port state=OPEN_REJECTED reason=no-stored-key")
            return@withContext PortState.OPEN_REJECTED
        }
        try {
            val manager = AdbClient.connect(keys, AdbProtocol.LOOPBACK, port)
            disconnectQuietly(manager)
            Log.i(TAG, "ADB probe result port=$port state=OPEN_AUTHORIZED")
            PortState.OPEN_AUTHORIZED
        } catch (t: AdbAuthenticationFailedException) {
            Log.i(TAG, "ADB probe result port=$port state=OPEN_APPROVAL reason=auth-pending")
            PortState.OPEN_APPROVAL
        } catch (t: Throwable) {
            Log.w(TAG, "ADB probe result port=$port state=OPEN_REJECTED error=${t.message}")
            PortState.OPEN_REJECTED
        }
    }

    private class SetupFailure(
        val kind: ErrorKind,
        override val message: String,
    ) : Exception(message)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private var activeJob: Job? = null

    @Volatile
    private var codeWaiter: CompletableDeferred<String>? = null

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    fun startPairing(context: Context) {
        val app = context.applicationContext
        synchronized(lock) {
            activeJob?.cancel()
            codeWaiter?.cancel()
            codeWaiter = null
            _state.value = State(
                phase = Phase.CHECKING,
                message = "Mengecek akses ADB…",
                selectAdb = true,
            )
            activeJob = scope.launch { runPairing(app) }
        }
        AdbPairingService.start(app)
    }

    fun submitCode(code: String) {
        val waiter = codeWaiter
        if (waiter != null && !waiter.isCompleted) {
            waiter.complete(code.trim())
        } else {
            Log.w(TAG, "kode pairing diterima tanpa sesi yang menunggu")
        }
    }

    fun cancelPairing(context: Context? = null) {
        synchronized(lock) {
            activeJob?.cancel()
            activeJob = null
            codeWaiter?.cancel()
            codeWaiter = null
            _state.value = State()
        }
        if (context != null) AdbPairingService.stop(context.applicationContext)
    }

    fun dismissError() {
        if (_state.value.phase == Phase.ERROR || _state.value.phase == Phase.CONNECTED) {
            _state.value = State()
        }
    }

    /** Reconnect dipanggil oleh [AdbReconnectService] (boot / tombol sambungkan ulang). */
    suspend fun reconnect(
        context: Context,
        waitForWifi: Boolean,
        experimentalNoWifi: Boolean,
    ) {
        val app = context.applicationContext
        val pairingActive = synchronized(lock) {
            activeJob?.isActive == true && _state.value.selectAdb
        }
        if (pairingActive) {
            _state.value = State(
                phase = Phase.ERROR,
                message = "Pairing sedang berjalan. Selesaikan atau batalkan dulu.",
                error = ErrorKind.UNKNOWN,
            )
            return
        }
        _state.value = State(phase = Phase.SEARCHING, message = "Menyambungkan ulang ADB…")
        try {
            withContext(Dispatchers.IO) {
                runReconnect(app, waitForWifi, experimentalNoWifi)
            }
        } catch (c: CancellationException) {
            throw c
        } catch (f: SetupFailure) {
            _state.value = State(phase = Phase.ERROR, message = f.message, error = f.kind)
        } catch (t: Throwable) {
            Log.e(TAG, "reconnect ADB gagal", t)
            _state.value = State(
                phase = Phase.ERROR,
                message = "Gagal menyambungkan ulang ADB: ${t.message ?: "kesalahan tidak dikenal"}",
                error = ErrorKind.UNKNOWN,
            )
        }
    }

    suspend fun reset(context: Context) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        cancelPairing(app)
        AdbReconnectService.stop(app)
        val prefs = AdbPrefs(app)
        val endpoint = prefs.endpoint()
        val token = prefs.helperToken
        if (endpoint != null && token != null) {
            val connection = HelperConnection(endpoint, token)
            runCatching {
                if (connection.connect()) connection.shutdown()
            }
            runCatching { connection.close() }
        }
        AdbKeyStore(app).delete()
        prefs.resetAll()
        com.fishbot.input.AdbBackend.invalidateProbeCache()
        _state.value = State()
    }

    suspend fun setTcpMode(context: Context, enabled: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching { applyTcpMode(context.applicationContext, enabled) }
        }

    fun setExperimentalNoWifi(context: Context, enabled: Boolean) {
        val prefs = AdbPrefs(context.applicationContext)
        if (enabled && !prefs.tcpMode) return
        prefs.experimentalNoWifi = enabled
    }

    private suspend fun runPairing(app: Context) {
        try {
            val prefs = AdbPrefs(app)
            if (tryLoopbackFirst(app, prefs)) return
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                fail(ErrorKind.UNSUPPORTED, "Pairing ADB butuh Android 11 atau lebih baru.")
                return
            }
            if (!AdbEnvironment.hasWifiConnection(app)) {
                fail(ErrorKind.WIFI_OFF, "Wi-Fi mati atau belum tersambung. Nyalakan Wi-Fi lalu coba lagi.")
                return
            }
            if (!AdbEnvironment.isDeveloperOptionsEnabled(app)) {
                fail(
                    ErrorKind.DEVELOPER_OPTIONS_OFF,
                    "Opsi developer belum aktif. Aktifkan di Pengaturan > Tentang ponsel.",
                )
                return
            }
            if (!AdbEnvironment.hasNotificationPermission(app)) {
                fail(
                    ErrorKind.NOTIFICATION_DENIED,
                    "Izin notifikasi diperlukan untuk mengisi kode pairing di notifikasi FishBot.",
                )
                return
            }
            if (!AdbEnvironment.isWirelessDebuggingEnabled(app)) {
                fail(
                    ErrorKind.WIRELESS_DEBUGGING_OFF,
                    "Wireless debugging belum aktif. Buka pengaturan Wireless debugging lalu coba lagi.",
                )
                return
            }

            _state.value = State(
                phase = Phase.CHECKING,
                message = "Menyiapkan kunci ADB…",
                selectAdb = true,
            )
            val keys = AdbKeyStore(app).loadOrCreate()

            // Wireless debugging may already trust this key. Test the TLS connect before
            // opening the pairing screen; pairing is only needed after adbd rejects the key.
            _state.value = State(
                phase = Phase.SEARCHING,
                message = "Mencari port Wireless debugging…",
                selectAdb = true,
            )
            val existingConnectEndpoint = runCatching {
                AdbDiscovery.find(app, AdbDiscovery.SERVICE_CONNECT, DISCOVERY_TIMEOUT_MS)
            }.getOrNull()
            if (existingConnectEndpoint != null) {
                Log.i(TAG, "wireless port found host=${existingConnectEndpoint.host} port=${existingConnectEndpoint.port} transport=TLS")
                val manager = try {
                    AdbClient.connect(keys, existingConnectEndpoint.host, existingConnectEndpoint.port)
                } catch (c: CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    Log.w(TAG, "wireless TLS rejected/error: ${t.message}")
                    null
                }
                if (manager != null) {
                    var activeManager = manager
                    var grantWarning = false
                    try {
                        _state.value = State(
                            phase = Phase.SETTING_UP,
                            message = "Memberi izin yang dibutuhkan…",
                            selectAdb = true,
                        )
                        val grant = grantWithReconnect(
                            app, prefs, keys, existingConnectEndpoint, activeManager,
                        )
                        if (grant == null) {
                            grantWarning = true
                            Log.w(TAG, "WRITE_SECURE_SETTINGS gagal; lanjut tanpa auto start")
                        } else {
                            activeManager = grant.manager
                            grantWarning = !grant.granted
                        }
                        _state.value = State(
                            phase = Phase.SETTING_UP,
                            message = "Memasang helper ADB…",
                            selectAdb = true,
                        )
                        startHelperVia(app, prefs, activeManager)
                    } finally {
                        disconnectQuietly(activeManager)
                    }
                    prefs.saveLastConnect(existingConnectEndpoint)
                    _state.value = State(
                        phase = Phase.CONNECTED,
                        message = if (grantWarning) {
                            "ADB terhubung, tetapi auto start belum diizinkan"
                        } else {
                            "ADB FishBot terhubung lewat Wireless debugging"
                        },
                        selectAdb = true,
                    )
                    return
                }
            } else {
                Log.w(TAG, "wireless port not found via mDNS")
            }

            _state.value = State(
                phase = Phase.SEARCHING,
                message = "Mencari port pairing…",
                selectAdb = true,
            )
            val pairEndpoint = try {
                AdbDiscovery.find(app, AdbDiscovery.SERVICE_PAIRING, DISCOVERY_TIMEOUT_MS)
            } catch (c: CancellationException) {
                throw c
            } catch (e: IOException) {
                fail(
                    ErrorKind.PAIRING_PORT_NOT_FOUND,
                    "Port pairing tidak ditemukan. Pastikan layar \"Pair device with pairing code\" terbuka di Wireless debugging.",
                )
                return
            }

            val paired = pairWithCodeLoop(app, pairEndpoint, keys)
            if (!paired) return
            currentCoroutineContext().ensureActive()

            _state.value = State(
                phase = Phase.CONNECTING,
                message = "Mencari port ADB…",
                selectAdb = true,
            )
            val connectEndpoint = try {
                AdbDiscovery.find(app, AdbDiscovery.SERVICE_CONNECT, DISCOVERY_TIMEOUT_MS)
            } catch (c: CancellationException) {
                throw c
            } catch (e: IOException) {
                fail(
                    ErrorKind.CONNECT_PORT_NOT_FOUND,
                    "Port ADB tidak ditemukan. Buka layar Wireless debugging lalu coba lagi.",
                )
                return
            }
            prefs.saveLastConnect(connectEndpoint)

            val manager = try {
                AdbClient.connect(keys, connectEndpoint.host, connectEndpoint.port)
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                throw mapConnectFailure(t)
            }
            var activeManager = manager
            var activeEndpoint = connectEndpoint
            var grantWarning = false
            try {
                if (prefs.tcpMode) {
                    activeManager = prepareTcpMode(app, prefs, keys, activeManager)
                    activeEndpoint = AdbEndpoint(AdbProtocol.LOOPBACK, prefs.tcpPort)
                }
                _state.value = State(
                    phase = Phase.SETTING_UP,
                    message = "Memberi izin yang dibutuhkan…",
                    selectAdb = true,
                )
                val grant = grantWithReconnect(
                    app, prefs, keys, activeEndpoint, activeManager,
                )
                if (grant == null) {
                    grantWarning = true
                    Log.w(TAG, "WRITE_SECURE_SETTINGS gagal; lanjut tanpa auto start")
                } else {
                    activeManager = grant.manager
                    grantWarning = !grant.granted
                }
                _state.value = State(
                    phase = Phase.SETTING_UP,
                    message = "Memasang helper ADB…",
                    selectAdb = true,
                )
                startHelperVia(app, prefs, activeManager)
            } finally {
                disconnectQuietly(activeManager)
            }
            _state.value = State(
                phase = Phase.CONNECTED,
                message = if (grantWarning) {
                    "ADB terhubung, tetapi auto start belum diizinkan"
                } else {
                    "ADB FishBot terhubung"
                },
                selectAdb = true,
            )
        } catch (c: CancellationException) {
            throw c
        } catch (f: SetupFailure) {
            fail(f.kind, f.message)
        } catch (t: Throwable) {
            Log.e(TAG, "pairing ADB gagal", t)
            fail(ErrorKind.UNKNOWN, "Pairing gagal: ${t.message ?: "kesalahan tidak dikenal"}")
        }
    }

    /** Coba adbd TCP lokal sebelum meminta user membuka layar pairing. */
    private suspend fun tryLoopbackFirst(app: Context, prefs: AdbPrefs): Boolean {
        val port = prefs.tcpPort
        if (!AdbClient.isPortOpen(AdbProtocol.LOOPBACK, port)) return false

        _state.value = State(
            phase = Phase.CONNECTING,
            message = "ADB lokal ditemukan di 127.0.0.1:$port…",
            selectAdb = true,
        )
        val keys = AdbKeyStore(app).loadOrCreate()
        val manager = try {
            AdbClient.connectWaitingForApproval(
                keys,
                AdbProtocol.LOOPBACK,
                port,
                APPROVAL_TIMEOUT_MS,
            ) {
                _state.value = State(
                    phase = Phase.WAITING_APPROVAL,
                    message = "Setujui dialog \"Izinkan debugging USB\" di perangkat…",
                    host = AdbProtocol.LOOPBACK,
                    port = port,
                    selectAdb = true,
                )
            }
        } catch (c: CancellationException) {
            throw c
        } catch (t: SocketTimeoutException) {
            fail(
                ErrorKind.APPROVAL_TIMEOUT,
                "Persetujuan debugging USB belum diberikan. Setujui dialog lalu coba lagi.",
            )
            return true
        } catch (t: Throwable) {
            // Port terbuka tetapi koneksi bukan adbd yang bisa dipakai key ini.
            // Jatuhkan ke pairing lama agar user tetap mendapat jalur pemulihan.
            Log.w(TAG, "loopback ADB tidak bisa dipakai: ${t.message}")
            return false
        }
        var activeManager = manager
        var grantWarning = false
        try {
            _state.value = State(
                phase = Phase.SETTING_UP,
                message = "Memberi izin yang dibutuhkan…",
                selectAdb = true,
            )
            val grant = grantWithReconnect(
                app,
                prefs,
                keys,
                AdbEndpoint(AdbProtocol.LOOPBACK, port),
                activeManager,
            )
            if (grant == null) {
                grantWarning = true
                Log.w(TAG, "WRITE_SECURE_SETTINGS gagal; lanjut tanpa auto start")
            } else {
                activeManager = grant.manager
                grantWarning = !grant.granted
            }
            _state.value = State(
                phase = Phase.SETTING_UP,
                message = "Memasang helper ADB…",
                selectAdb = true,
            )
            startHelperVia(app, prefs, activeManager)
        } finally {
            disconnectQuietly(activeManager)
        }
        prefs.tcpPort = port
        prefs.tcpMode = true
        prefs.saveLastConnect(AdbEndpoint(AdbProtocol.LOOPBACK, port))
        _state.value = State(
            phase = Phase.CONNECTED,
            message = if (grantWarning) {
                "ADB terhubung, tetapi auto start belum diizinkan"
            } else {
                "ADB FishBot terhubung"
            },
            selectAdb = true,
        )
        return true
    }

    private suspend fun pairWithCodeLoop(
        app: Context,
        endpoint: AdbEndpoint,
        keys: AdbKeyStore.KeyMaterial,
    ): Boolean {
        while (currentCoroutineContext().isActive) {
            val waiter = CompletableDeferred<String>()
            codeWaiter = waiter
            if (_state.value.error == null) {
                _state.value = State(
                    phase = Phase.WAITING_CODE,
                    message = "Masukkan kode 6 digit di notifikasi FishBot.",
                    host = endpoint.host,
                    port = endpoint.port,
                    selectAdb = true,
                )
            }
            val raw = try {
                waiter.await()
            } finally {
                if (codeWaiter === waiter) codeWaiter = null
            }
            val code = raw.trim()
            if (!AdbProtocol.isValidPairingCode(code)) {
                _state.value = State(
                    phase = Phase.WAITING_CODE,
                    message = "Kode harus 6 digit angka. Isi ulang di notifikasi FishBot.",
                    error = ErrorKind.WRONG_CODE,
                    host = endpoint.host,
                    port = endpoint.port,
                    selectAdb = true,
                )
                continue
            }
            _state.value = State(
                phase = Phase.WAITING_CODE,
                message = "Memasangkan dengan perangkat…",
                host = endpoint.host,
                port = endpoint.port,
                selectAdb = true,
            )
            try {
                AdbClient.pair(endpoint.host, endpoint.port, code, keys)
                return true
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                val timedOut = t is SocketTimeoutException
                Log.w(TAG, "adb pairing gagal: ${t.message}")
                _state.value = State(
                    phase = Phase.WAITING_CODE,
                    message = if (timedOut) {
                        "Pairing timeout. Isi ulang kode di notifikasi FishBot."
                    } else {
                        "Kode salah atau pairing ditolak. Isi ulang kode di notifikasi FishBot."
                    },
                    error = if (timedOut) {
                        ErrorKind.PAIRING_TIMEOUT
                    } else {
                        ErrorKind.WRONG_CODE
                    },
                    host = endpoint.host,
                    port = endpoint.port,
                    selectAdb = true,
                )
            }
        }
        return false
    }

    private suspend fun runReconnect(
        app: Context,
        waitForWifi: Boolean,
        experimentalNoWifi: Boolean,
    ) {
        val prefs = AdbPrefs(app)
        if (!prefs.autoStart) {
            throw SetupFailure(ErrorKind.NO_HELPER, "ADB FishBot belum diatur.")
        }
        if (AdbBackend.isStoredEndpointAlive(app)) {
            _state.value = State(phase = Phase.CONNECTED, message = "ADB FishBot terhubung")
            return
        }
        val keys = AdbKeyStore(app).loadExisting()
            ?: throw SetupFailure(
                ErrorKind.NO_HELPER,
                "Kunci ADB belum ada. Lakukan pairing ulang.",
            )

        // Fase eksperimen terpisah: coba loopback tanpa menunggu Wi-Fi.
        if (experimentalNoWifi && prefs.tcpMode) {
            _state.value = State(
                phase = Phase.CONNECTING,
                message = "Eksperimen: mencoba 127.0.0.1:${prefs.tcpPort} tanpa Wi-Fi…",
            )
            if (tryReconnectVia(app, prefs, keys, AdbEndpoint(AdbProtocol.LOOPBACK, prefs.tcpPort), false)) {
                _state.value = State(phase = Phase.CONNECTED, message = "ADB FishBot terhubung")
                return
            }
        }

        if (waitForWifi && !AdbEnvironment.hasWifiConnection(app)) {
            _state.value = State(phase = Phase.SEARCHING, message = "Menunggu Wi-Fi…")
            if (!awaitWifi(app, WIFI_WAIT_TIMEOUT_MS)) {
                throw SetupFailure(
                    ErrorKind.WIFI_OFF,
                    "Wi-Fi belum tersambung. Nyalakan Wi-Fi lalu coba lagi.",
                )
            }
        }

        // Mode TCP: coba loopback dulu.
        if (prefs.tcpMode) {
            _state.value = State(
                phase = Phase.CONNECTING,
                message = "Menyambungkan ke 127.0.0.1:${prefs.tcpPort}…",
            )
            if (tryReconnectVia(
                    app,
                    prefs,
                    keys,
                    AdbEndpoint(AdbProtocol.LOOPBACK, prefs.tcpPort),
                    false,
                )
            ) {
                _state.value = State(phase = Phase.CONNECTED, message = "ADB FishBot terhubung")
                return
            }
        }

        // Aktifkan lagi wireless debugging setelah reboot bila perlu (adb_wifi_enabled).
        if (!AdbEnvironment.isWirelessDebuggingEnabled(app)) {
            AdbEnvironment.setAdbWifiEnabled(app, true)
            delay(700)
        }

        _state.value = State(phase = Phase.SEARCHING, message = "Mencari port ADB…")
        val endpoint = try {
            AdbDiscovery.find(app, AdbDiscovery.SERVICE_CONNECT, DISCOVERY_TIMEOUT_MS)
        } catch (c: CancellationException) {
            throw c
        } catch (e: IOException) {
            throw SetupFailure(
                ErrorKind.CONNECT_PORT_NOT_FOUND,
                "Port ADB tidak ditemukan. Pastikan Wireless debugging aktif lalu coba lagi.",
            )
        }
        connectAndStartHelper(app, prefs, keys, endpoint)
        prefs.saveLastConnect(endpoint)
        _state.value = State(phase = Phase.CONNECTED, message = "ADB FishBot terhubung")
    }

    private suspend fun tryReconnectVia(
        app: Context,
        prefs: AdbPrefs,
        keys: AdbKeyStore.KeyMaterial,
        endpoint: AdbEndpoint,
        saveLast: Boolean,
    ): Boolean {
        return try {
            connectAndStartHelper(app, prefs, keys, endpoint)
            if (saveLast) prefs.saveLastConnect(endpoint)
            true
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Log.w(TAG, "reconnect via ${endpoint.host}:${endpoint.port} gagal: ${t.message}")
            false
        }
    }

    private suspend fun connectAndStartHelper(
        app: Context,
        prefs: AdbPrefs,
        keys: AdbKeyStore.KeyMaterial,
        endpoint: AdbEndpoint,
    ) {
        val manager = try {
            AdbClient.connect(keys, endpoint.host, endpoint.port)
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            throw mapConnectFailure(t)
        }
        try {
            startHelperVia(app, prefs, manager)
        } finally {
            disconnectQuietly(manager)
        }
    }

    private suspend fun startHelperVia(
        app: Context,
        prefs: AdbPrefs,
        manager: FishAdbManager,
    ): AdbEndpoint {
        val token = AdbProtocol.newToken()
        val port = try {
            AdbClient.launchHelper(manager, app.applicationInfo.sourceDir, token)
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            throw SetupFailure(
                ErrorKind.HELPER_FAILED,
                "Helper ADB gagal dijalankan: ${t.message ?: "tidak diketahui"}",
            )
        }
        val endpoint = AdbEndpoint(AdbProtocol.LOOPBACK, port)
        var alive = false
        for (attempt in 0 until 8) {
            if (HelperConnection.probe(endpoint, token)) {
                alive = true
                break
            }
            delay(150)
        }
        if (!alive) {
            throw SetupFailure(
                ErrorKind.HELPER_FAILED,
                "Helper ADB tidak merespons setelah dijalankan.",
            )
        }
        prefs.saveHelper(endpoint, token)
        prefs.autoStart = true
        com.fishbot.input.AdbBackend.invalidateProbeCache()
        return endpoint
    }

    private suspend fun applyTcpMode(app: Context, enabled: Boolean) {
        val prefs = AdbPrefs(app)
        if (!enabled) {
            val keys = AdbKeyStore(app).loadExisting()
            if (keys != null) {
                runCatching {
                    val manager = AdbClient.connect(keys, AdbProtocol.LOOPBACK, prefs.tcpPort)
                    try {
                        AdbClient.disableTcpip(manager)
                    } finally {
                        disconnectQuietly(manager)
                    }
                }.onFailure { Log.w(TAG, "nonaktifkan tcpip gagal: ${it.message}") }
            }
            prefs.tcpMode = false
            prefs.experimentalNoWifi = false
            prefs.clearLastConnect()
            return
        }
        if (prefs.tcpMode) return
        val keys = AdbKeyStore(app).loadExisting()
            ?: throw IllegalStateException("Pairing ADB dulu sebelum mengaktifkan Mode TCP.")
        val last = prefs.lastConnectEndpoint()
        val current = if (last != null && last.host != AdbProtocol.LOOPBACK) {
            last
        } else {
            try {
                AdbDiscovery.find(app, AdbDiscovery.SERVICE_CONNECT, DISCOVERY_TIMEOUT_MS)
            } catch (c: CancellationException) {
                throw c
            } catch (e: IOException) {
                throw IllegalStateException(
                    "Tidak menemukan koneksi ADB aktif. Pastikan Wireless debugging menyala.",
                )
            }
        }
        val manager = try {
            AdbClient.connect(keys, current.host, current.port)
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            throw IllegalStateException("Gagal terhubung ke ADB: ${t.message ?: "koneksi ditolak"}")
        }
        try {
            if (!AdbClient.enableTcpip(manager, prefs.tcpPort)) {
                throw IllegalStateException("Perangkat menolak tcpip ${prefs.tcpPort}.")
            }
        } finally {
            disconnectQuietly(manager)
        }
        delay(800)
        var tcpManager: FishAdbManager? = null
        for (attempt in 0 until 12) {
            try {
                tcpManager = AdbClient.connect(keys, AdbProtocol.LOOPBACK, prefs.tcpPort)
                break
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                delay(350)
            }
        }
        val connected = tcpManager
            ?: throw IllegalStateException(
                "Tidak bisa terhubung ke 127.0.0.1:${prefs.tcpPort} setelah tcpip.",
            )
        try {
            if (!AdbBackend.isStoredEndpointAlive(app)) {
                startHelperVia(app, prefs, connected)
            }
        } finally {
            disconnectQuietly(connected)
        }
        prefs.tcpMode = true
        prefs.saveLastConnect(AdbEndpoint(AdbProtocol.LOOPBACK, prefs.tcpPort))
        com.fishbot.input.AdbBackend.invalidateProbeCache()
        _state.value = State(phase = Phase.CONNECTED, message = "ADB FishBot siap (Mode TCP)")
    }

    private suspend fun awaitWifi(app: Context, timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (AdbEnvironment.hasWifiConnection(app)) return true
            delay(500)
        }
        return AdbEnvironment.hasWifiConnection(app)
    }

    private data class GrantAttempt(
        val manager: FishAdbManager,
        val granted: Boolean,
    )

    private suspend fun grantWithReconnect(
        app: Context,
        prefs: AdbPrefs,
        keys: AdbKeyStore.KeyMaterial,
        endpoint: AdbEndpoint,
        initial: FishAdbManager,
    ): GrantAttempt? {
        var manager = initial
        for (attempt in 0 until 3) {
            val result = AdbClient.grantWriteSecureSettings(manager, app, app.packageName)
            if (result.success) return GrantAttempt(manager, granted = true)
            Log.w(TAG, "pm grant attempt=${attempt + 1}/3 failed output=${result.output.trim()}")
            if (attempt == 2) return GrantAttempt(manager, granted = false)
            disconnectQuietly(manager)
            delay(350L)
            manager = try {
                AdbClient.connect(keys, endpoint.host, endpoint.port)
            } catch (t: Throwable) {
                Log.w(TAG, "grant reconnect attempt=${attempt + 2}/3 failed: ${t.message}")
                return null
            }
        }
        return GrantAttempt(manager, granted = false)
    }

    private suspend fun prepareTcpMode(
        app: Context,
        prefs: AdbPrefs,
        keys: AdbKeyStore.KeyMaterial,
        manager: FishAdbManager,
    ): FishAdbManager {
        val tcpPort = prefs.tcpPort
        Log.i(TAG, "sending adbd tcpip:$tcpPort before WRITE_SECURE_SETTINGS")
        if (!AdbClient.enableTcpip(manager, tcpPort)) {
            throw SetupFailure(ErrorKind.CONNECT_FAILED, "adbd menolak tcpip:$tcpPort.")
        }
        disconnectQuietly(manager)
        if (!awaitPortOpen(AdbProtocol.LOOPBACK, tcpPort)) {
            throw SetupFailure(
                ErrorKind.CONNECT_FAILED,
                "adbd tidak membuka 127.0.0.1:$tcpPort setelah tcpip.",
            )
        }
        Log.i(TAG, "adbd TCP port ready 127.0.0.1:$tcpPort; reconnecting")
        return AdbClient.connect(keys, AdbProtocol.LOOPBACK, tcpPort)
    }

    private suspend fun awaitPortOpen(host: String, port: Int, timeoutMs: Long = 15_000L): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            currentCoroutineContext().ensureActive()
            if (AdbClient.isPortOpen(host, port, 400)) return true
            delay(300)
        }
        return AdbClient.isPortOpen(host, port, 400)
    }

    private fun mapConnectFailure(t: Throwable): SetupFailure {
        val (kind, message) = mapAdbConnectFailure(t)
        return SetupFailure(kind, message)
    }

    private fun fail(kind: ErrorKind, message: String) {
        _state.value = State(
            phase = Phase.ERROR,
            message = message,
            error = kind,
            selectAdb = true,
        )
    }

    private fun disconnectQuietly(manager: FishAdbManager) {
        runCatching { manager.disconnect() }
        runCatching { manager.close() }
    }
}

/** Dipisah supaya pemetaan error koneksi bisa diuji tanpa Android runtime. */
fun mapAdbConnectFailure(
    t: Throwable,
): Pair<AdbSetupManager.ErrorKind, String> = when (t) {
    is AdbPairingRequiredException ->
        AdbSetupManager.ErrorKind.PAIRING_FAILED to
            "Perangkat meminta pairing ulang. Atur ulang metode tap lalu pairing lagi."

    is AdbAuthenticationFailedException ->
        AdbSetupManager.ErrorKind.AUTH_FAILED to
            "Kunci ADB ditolak. Atur ulang metode tap lalu pairing ulang."

    is SocketTimeoutException, is InterruptedException ->
        AdbSetupManager.ErrorKind.PAIRING_TIMEOUT to
            "Koneksi ADB timeout. Coba lagi."

    else ->
        AdbSetupManager.ErrorKind.CONNECT_FAILED to
            "Gagal terhubung ke ADB: ${t.message ?: "koneksi ditolak"}"
}
