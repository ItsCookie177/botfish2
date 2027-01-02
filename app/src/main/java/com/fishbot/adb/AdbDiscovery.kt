package com.fishbot.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Discovery mDNS ADB lewat NsdManager (Android 11+). */
object AdbDiscovery {
    const val SERVICE_PAIRING = "_adb-tls-pairing._tcp."
    const val SERVICE_CONNECT = "_adb-tls-connect._tcp."

    suspend fun find(
        context: Context,
        serviceType: String,
        timeoutMs: Long,
    ): AdbEndpoint = withContext(Dispatchers.Main.immediate) {
        val result = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<AdbEndpoint> { cont ->
                val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
                if (nsd == null) {
                    cont.resumeWithException(IOException("NsdManager tidak tersedia"))
                    return@suspendCancellableCoroutine
                }
                val handler = Handler(Looper.getMainLooper())
                val resolving = AtomicBoolean(false)
                val stopped = AtomicBoolean(false)
                var pending: NsdServiceInfo? = null
                lateinit var discovery: NsdManager.DiscoveryListener

                fun stopDiscovery() {
                    if (!stopped.compareAndSet(false, true)) return
                    runCatching { nsd.stopServiceDiscovery(discovery) }
                }

                val resolveListener = object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        resolving.set(false)
                        if (stopped.get()) return
                        val retry = pending
                        if (retry != null) {
                            handler.postDelayed({
                                if (!stopped.get() && resolving.compareAndSet(false, true)) {
                                    runCatching { nsd.resolveService(retry, this) }
                                        .onFailure { resolving.set(false) }
                                }
                            }, 300L)
                        }
                    }

                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        if (stopped.get()) return
                        val host = resolveHost(serviceInfo)
                        val port = serviceInfo.port
                        if (host == null || port !in 1..65535) {
                            resolving.set(false)
                            return
                        }
                        if (cont.isActive) {
                            stopDiscovery()
                            cont.resume(AdbEndpoint(host, port))
                        }
                    }
                }

                discovery = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(serviceType: String) = Unit

                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        if (stopped.get()) return
                        pending = serviceInfo
                        if (resolving.compareAndSet(false, true)) {
                            runCatching { nsd.resolveService(serviceInfo, resolveListener) }
                                .onFailure { resolving.set(false) }
                        }
                    }

                    override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                        if (pending?.serviceName == serviceInfo.serviceName) pending = null
                    }

                    override fun onDiscoveryStopped(serviceType: String) = Unit

                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                        stopDiscovery()
                        if (cont.isActive) {
                            cont.resumeWithException(
                                IOException("Gagal memulai pencarian ADB (kode $errorCode)"),
                            )
                        }
                    }

                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                        stopped.set(true)
                    }
                }

                cont.invokeOnCancellation { stopDiscovery() }
                runCatching {
                    nsd.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, discovery)
                }.onFailure {
                    stopped.set(true)
                    if (cont.isActive) {
                        cont.resumeWithException(
                            IOException("NsdManager gagal: ${it.message}"),
                        )
                    }
                }
            }
        }
        result ?: throw IOException("Port ADB tidak ditemukan (timeout)")
    }

    private fun resolveHost(info: NsdServiceInfo): String? {
        val candidates: List<InetAddress> = if (Build.VERSION.SDK_INT >= 34) {
            info.hostAddresses
        } else {
            @Suppress("DEPRECATION")
            listOfNotNull(info.host)
        }
        val preferred = candidates.firstOrNull { it is java.net.Inet4Address } ?: candidates.firstOrNull()
        return preferred?.hostAddress
    }
}
