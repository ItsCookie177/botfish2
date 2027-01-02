package com.fishbot.ui.release

import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.R
import com.fishbot.adb.AdbEnvironment
import com.fishbot.adb.AdbSetupManager
import com.fishbot.input.BackendPreference
import kotlinx.coroutines.delay
import rikka.shizuku.Shizuku

private const val SHIZUKU_REQUEST = 1001

@Composable
fun OnboardingScreen(
    vm: ReleaseViewModel,
    onRequestOverlay: () -> Unit,
    onRequestCapture: () -> Unit,
    onRequestNotification: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val startAtTap by vm.onboardingStartAtTap.collectAsState()
    var step by remember { mutableIntStateOf(if (startAtTap) 1 else 0) }
    var checking by remember { mutableStateOf(true) }
    var showAdbInstructions by remember { mutableStateOf(false) }
    var adbFlowActive by remember { mutableStateOf(false) }
    var confirmMethod by remember { mutableStateOf<String?>(null) }

    val overlay by vm.overlayPermission.collectAsState()
    val captureGranted by vm.captureGranted.collectAsState()
    val captureRunning by vm.captureRunning.collectAsState()
    val backend by vm.backend.collectAsState()
    val backendBusy by vm.backendBusy.collectAsState()
    val notificationGranted by vm.notificationGranted.collectAsState()
    val adbState by vm.adbState.collectAsState()
    val adbUi by vm.adbUi.collectAsState()

    val captureReady = captureGranted || captureRunning
    val adbPhase = adbState.phase
    val pairingStateVisible = adbPhase != AdbSetupManager.Phase.IDLE &&
        adbPhase != AdbSetupManager.Phase.CONNECTED &&
        adbPhase != AdbSetupManager.Phase.ERROR
    val inAdbFlow = showAdbInstructions || adbFlowActive || pairingStateVisible

    val startPairing = {
        showAdbInstructions = false
        adbFlowActive = true
        vm.startAdbPairing()
    }
    val leaveAdbFlow = {
        if (inAdbFlow) vm.cancelAdbPairing()
        showAdbInstructions = false
        adbFlowActive = false
    }
    val runAutoCheck = {
        checking = true
        vm.autoCheckTapAccess { checking = false }
    }

    val requestShizuku = {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val granted = alive && runCatching {
            !Shizuku.isPreV11() &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (alive && !granted) {
            runCatching { Shizuku.requestPermission(SHIZUKU_REQUEST) }
            vm.showToast("Setujui permintaan izin Shizuku")
        } else {
            vm.connectBackend(BackendPreference.SHIZUKU)
        }
    }

    LaunchedEffect(step) {
        if (step == 1) {
            checking = true
            vm.autoCheckTapAccess { checking = false }
            vm.refreshAdbPortState()
        }
    }

    LaunchedEffect(step, backend.tapAlive, backend.activeName) {
        // Auto-skip hanya untuk onboarding awal / setelah reset. Saat pengguna
        // membuka ulang "Atur akses", biarkan dia memilih metode tap sendiri.
        if (step == 1 && backend.tapAlive && !startAtTap) {
            delay(800)
            if (step == 1) step = 2
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(top = 14.dp, start = 16.dp, end = 16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { index ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            if (index <= step) FishColors.Accent else FishColors.Line,
                        ),
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0x14FFFFFF))
                    .border(FishDims.Border, FishColors.Line, RoundedCornerShape(18.dp)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_fish),
                    contentDescription = null,
                    tint = FishColors.Text,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = when (step) {
                    0 -> "Izin yang dibutuhkan"
                    1 -> "Akses tap"
                    else -> "Siap memancing"
                },
                color = FishColors.Text,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = when (step) {
                    0 -> "FishBot perlu dua izin agar bisa bekerja di atas game."
                    1 -> "Kalau root atau Shizuku sudah memberi akses, langkah ini dilewati otomatis."
                    else -> "Pengaturan bisa diubah kapan saja."
                },
                color = FishColors.TextDim,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                lineHeight = 17.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 14.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (step) {
                0 -> {
                    PermissionAppRow(
                        icon = R.drawable.ic_layers,
                        title = "Tampil di atas aplikasi lain",
                        detail = "Untuk pil dan panel overlay",
                        granted = overlay,
                        onRequest = onRequestOverlay,
                    )
                    PermissionAppRow(
                        icon = R.drawable.ic_capture,
                        title = "Rekam layar",
                        detail = "Membaca layar game via MediaProjection",
                        granted = captureReady,
                        onRequest = onRequestCapture,
                    )
                }

                1 -> {
                    if (showAdbInstructions) {
                        AdbInstructions(
                            onOpenWirelessDebugging = {
                                AdbEnvironment.openWirelessDebuggingSettings(context)
                            },
                            onStartPairing = startPairing,
                        )
                    } else if (inAdbFlow) {
                        AdbPairingContent(
                            state = adbState,
                            notificationGranted = notificationGranted,
                            onRetry = startPairing,
                            onRequestNotification = onRequestNotification,
                            onOpenNotificationSettings = {
                                AdbEnvironment.openAppNotificationSettings(context)
                            },
                            onOpenWifiSettings = {
                                AdbEnvironment.openWifiSettings(context)
                            },
                            onOpenWirelessDebugging = {
                                AdbEnvironment.openWirelessDebuggingSettings(context)
                            },
                        )
                    } else if (checking) {
                        SkeletonCard(height = 64)
                        Text(
                            text = "Mengecek root, Shizuku, dan ADB…",
                            color = FishColors.TextDim,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                        )
                    } else {
                        val rootConnected = backend.activeName
                            ?.startsWith("Root", ignoreCase = true) == true &&
                            backend.tapAlive
                        val shizukuConnected = backend.activeName
                            ?.startsWith("Shizuku", ignoreCase = true) == true &&
                            backend.tapAlive
                        val adbConnected = backend.activeName
                            ?.startsWith("ADB", ignoreCase = true) == true &&
                            backend.tapAlive
                        val interactive = !backendBusy && !checking

                        BackendAppRow(
                            name = "Root",
                            detail = "Untuk HP yang sudah di-root",
                            interactive = interactive,
                            selected = rootConnected,
                            statusText = when {
                                rootConnected -> "Terhubung"
                                backendBusy -> "Memproses…"
                                backend.rootAvailable -> "Tersedia"
                                else -> "Tidak terdeteksi"
                            },
                            onClick = { confirmMethod = "Root" },
                        )
                        BackendAppRow(
                            name = "Shizuku",
                            detail = "Shizuku harus sudah berjalan",
                            interactive = interactive,
                            selected = shizukuConnected,
                            statusText = when {
                                shizukuConnected -> "Terhubung"
                                backendBusy -> "Memproses…"
                                backend.shizukuAvailable -> "Tersedia"
                                backend.shizukuAlive -> "Izin belum ada"
                                else -> "Tidak terdeteksi"
                            },
                            onClick = { confirmMethod = "Shizuku" },
                        )
                        BackendAppRow(
                            name = "Pairing manual via FishBot",
                            detail = when (adbUi.portState) {
                                AdbSetupManager.PortState.CHECKING -> "Mengecek port ADB…"
                                AdbSetupManager.PortState.OPEN_APPROVAL -> "Tekan Oke di dialog debugging USB"
                                AdbSetupManager.PortState.OPEN_AUTHORIZED -> "ADB lokal siap"
                                AdbSetupManager.PortState.OPEN_REJECTED -> "Kunci ADB ditolak · pairing diperlukan"
                                else -> "Tanpa app tambahan · Android 11+"
                            },
                            interactive = interactive,
                            selected = adbConnected,
                            statusText = when {
                                adbConnected -> "Terhubung"
                                backendBusy -> "Memproses…"
                                backend.adbAvailable -> "Tersedia"
                                adbUi.portState == AdbSetupManager.PortState.CHECKING -> "Mengecek"
                                adbUi.portState == AdbSetupManager.PortState.OPEN_APPROVAL -> "Izinkan"
                                adbUi.portState == AdbSetupManager.PortState.OPEN_AUTHORIZED -> "Siap"
                                adbUi.paired -> "Helper belum aktif"
                                else -> "Pairing"
                            },
                            onClick = {
                                vm.dismissAdbError()
                                if (adbUi.portState == AdbSetupManager.PortState.OPEN_APPROVAL ||
                                    adbUi.portState == AdbSetupManager.PortState.OPEN_AUTHORIZED
                                ) {
                                    vm.startAdbPairing()
                                } else if (adbUi.paired && !backend.adbAvailable) {
                                    vm.reconnectAdb()
                                } else {
                                    showAdbInstructions = true
                                    adbFlowActive = false
                                }
                            },
                        )

                        val showError = !backendBusy &&
                            !backend.tapAlive &&
                            backend.activeName == null &&
                            backend.message.isNotBlank() &&
                            backend.message != "Belum tersambung" &&
                            backend.message != "Backend dimatikan."
                        if (showError) {
                            ErrorCard(
                                title = "Akses tap belum tersambung",
                                message = backend.message,
                            )
                        }
                        if (backendBusy) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = FishColors.Accent,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = "Menghubungkan…",
                                    color = FishColors.TextDim,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                else -> {
                    val rows = listOf(
                        "Tampil di atas aplikasi lain" to overlay,
                        "Rekam layar" to captureReady,
                        (
                            "Akses tap" +
                                if (backend.tapAlive) ": ${backend.tapLabel}" else ""
                            ) to backend.tapAlive,
                    )
                    rows.forEach { (label, ready) ->
                        AppRow(
                            title = label,
                            trailing = {
                                AppTag(
                                    text = if (ready) "Siap" else "Belum",
                                    warn = !ready,
                                )
                            },
                        )
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
        ) {
            when {
                step == 0 -> {
                    FishButton(
                        text = "Lewati",
                        onClick = onFinished,
                        variant = FishButtonVariant.Secondary,
                        modifier = Modifier.weight(1f),
                    )
                    FishButton(
                        text = "Lanjut",
                        onClick = { step = 1 },
                        variant = FishButtonVariant.Primary,
                        modifier = Modifier.weight(1f),
                    )
                }

                step == 1 && inAdbFlow -> {
                    FishButton(
                        text = "Kembali",
                        onClick = leaveAdbFlow,
                        variant = FishButtonVariant.Secondary,
                        modifier = Modifier.weight(1f),
                    )
                    if (backend.tapAlive) {
                        FishButton(
                            text = "Lanjut",
                            onClick = { step = 2 },
                            variant = FishButtonVariant.Primary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                step == 1 -> {
                    FishButton(
                        text = "Lewati",
                        onClick = onFinished,
                        variant = FishButtonVariant.Secondary,
                        modifier = Modifier.weight(1f),
                    )
                    if (backend.tapAlive) {
                        FishButton(
                            text = "Lanjut",
                            onClick = { step = 2 },
                            variant = FishButtonVariant.Primary,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        FishButton(
                            text = "Cek ulang",
                            onClick = { runAutoCheck() },
                            variant = FishButtonVariant.Secondary,
                            enabled = !backendBusy && !checking,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                else -> {
                    FishButton(
                        text = "Selesai",
                        onClick = onFinished,
                        variant = FishButtonVariant.Primary,
                    )
                }
            }
        }
    }

    confirmMethod?.let { method ->
        ConfirmDialog(
            title = if (method == "Root") {
                "Izinkan akses superuser?"
            } else {
                "Izinkan lewat Shizuku?"
            },
            message = "FishBot akan memakai akses ini untuk mengetuk layar game.",
            confirmLabel = "Izinkan",
            danger = false,
            onConfirm = {
                confirmMethod = null
                if (method == "Root") {
                    vm.connectBackend(BackendPreference.ROOT)
                } else {
                    requestShizuku()
                }
            },
            onDismiss = { confirmMethod = null },
        )
    }
}

@Composable
private fun AdbInstructions(
    onOpenWirelessDebugging: () -> Unit,
    onStartPairing: () -> Unit,
) {
    AppCard {
        Text(
            text = "Siapkan Wireless debugging",
            color = FishColors.Text,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Spacer(Modifier.height(8.dp))
        val steps = listOf(
            "Aktifkan Opsi developer",
            "Nyalakan Wireless debugging (perlu Wi-Fi)",
            "Pilih \u201CPair device with pairing code\u201D",
            "Isi kode di notifikasi FishBot",
        )
        steps.forEachIndexed { index, text ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
            ) {
                Text(
                    text = "${index + 1}",
                    color = FishColors.TextDim,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.size(width = 20.dp, height = 20.dp),
                )
                Text(
                    text = text,
                    color = FishColors.Text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
    Spacer(Modifier.height(2.dp))
    FishButton(
        text = "Buka Wireless debugging",
        icon = R.drawable.ic_settings,
        onClick = onOpenWirelessDebugging,
        variant = FishButtonVariant.Secondary,
    )
    FishButton(
        text = "Mulai pairing",
        icon = R.drawable.ic_tap,
        onClick = onStartPairing,
        variant = FishButtonVariant.Primary,
    )
}

@Composable
private fun AdbPairingContent(
    state: AdbSetupManager.State,
    notificationGranted: Boolean,
    onRetry: () -> Unit,
    onRequestNotification: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onOpenWirelessDebugging: () -> Unit,
) {
    when (state.phase) {
        AdbSetupManager.Phase.CHECKING,
        AdbSetupManager.Phase.SEARCHING,
        AdbSetupManager.Phase.CONNECTING,
        AdbSetupManager.Phase.WAITING_APPROVAL,
        AdbSetupManager.Phase.SETTING_UP,
        -> LoadingCard(state.message.ifBlank { "Menyiapkan pairing…" })

        AdbSetupManager.Phase.WAITING_CODE -> {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = FishColors.Accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.size(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (state.error != null) {
                                "Kode pairing belum benar"
                            } else {
                                "Masukkan kode pairing"
                            },
                            color = if (state.error != null) FishColors.Warn else FishColors.Text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = state.message.ifBlank {
                                "Kode 6 digit ada di notifikasi FishBot."
                            },
                            color = FishColors.TextDim,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 16.sp,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Tarik notifikasi \u201CMasukkan kode pairing\u201D, ketik 6 digit dari layar Wireless debugging, lalu tekan Pasangkan.",
                    color = FishColors.TextDim,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 16.sp,
                )
            }
            FishButton(
                text = "Buka pengaturan Wireless debugging",
                icon = R.drawable.ic_settings,
                onClick = onOpenWirelessDebugging,
                variant = FishButtonVariant.Secondary,
            )
        }

        AdbSetupManager.Phase.CONNECTED -> {
            LoadingCard(
                message = state.message.ifBlank { "ADB FishBot terhubung" },
            )
        }

        AdbSetupManager.Phase.ERROR -> {
            val error = state.error
            ErrorCard(
                title = adbErrorTitle(error),
                message = state.message.ifBlank { "Pairing gagal. Coba lagi." },
            )
            when (error) {
                AdbSetupManager.ErrorKind.WIFI_OFF -> {
                    FishButton(
                        text = "Coba lagi",
                        onClick = onRetry,
                        variant = FishButtonVariant.Primary,
                    )
                    FishButton(
                        text = "Buka pengaturan Wi-Fi",
                        icon = R.drawable.ic_settings,
                        onClick = onOpenWifiSettings,
                        variant = FishButtonVariant.Secondary,
                    )
                }

                AdbSetupManager.ErrorKind.DEVELOPER_OPTIONS_OFF,
                AdbSetupManager.ErrorKind.WIRELESS_DEBUGGING_OFF,
                -> {
                    FishButton(
                        text = "Buka Wireless debugging",
                        icon = R.drawable.ic_settings,
                        onClick = onOpenWirelessDebugging,
                        variant = FishButtonVariant.Primary,
                    )
                    FishButton(
                        text = "Coba lagi",
                        onClick = onRetry,
                        variant = FishButtonVariant.Secondary,
                    )
                }

                AdbSetupManager.ErrorKind.NOTIFICATION_DENIED -> {
                    if (notificationGranted) {
                        FishButton(
                            text = "Coba lagi",
                            onClick = onRetry,
                            variant = FishButtonVariant.Primary,
                        )
                    } else {
                        FishButton(
                            text = "Izinkan notifikasi",
                            onClick = onRequestNotification,
                            variant = FishButtonVariant.Primary,
                        )
                    }
                    FishButton(
                        text = "Buka pengaturan notifikasi",
                        icon = R.drawable.ic_settings,
                        onClick = onOpenNotificationSettings,
                        variant = FishButtonVariant.Secondary,
                    )
                }

                else -> {
                    FishButton(
                        text = "Coba lagi",
                        onClick = onRetry,
                        variant = FishButtonVariant.Primary,
                    )
                }
            }
        }

        else -> Unit
    }
}

@Composable
private fun LoadingCard(message: String) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                color = FishColors.Accent,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.size(10.dp))
            Text(
                text = message,
                color = FishColors.Text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun ErrorCard(title: String, message: String) {
    val shape = FishShapes.Card
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(FishColors.Surface)
            .border(FishDims.Border, FishColors.WarnBorder, shape)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_warn),
                contentDescription = null,
                tint = FishColors.Warn,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.size(8.dp))
            Text(
                text = title,
                color = FishColors.Warn,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = message,
            color = FishColors.TextDim,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 16.sp,
        )
    }
}

private fun adbErrorTitle(kind: AdbSetupManager.ErrorKind?): String = when (kind) {
    AdbSetupManager.ErrorKind.WIFI_OFF -> "Wi-Fi belum tersambung"
    AdbSetupManager.ErrorKind.DEVELOPER_OPTIONS_OFF -> "Opsi developer mati"
    AdbSetupManager.ErrorKind.WIRELESS_DEBUGGING_OFF -> "Wireless debugging mati"
    AdbSetupManager.ErrorKind.NOTIFICATION_DENIED -> "Izin notifikasi belum ada"
    AdbSetupManager.ErrorKind.PAIRING_PORT_NOT_FOUND -> "Port pairing tidak ditemukan"
    AdbSetupManager.ErrorKind.CONNECT_PORT_NOT_FOUND -> "Port ADB tidak ditemukan"
    AdbSetupManager.ErrorKind.PAIRING_TIMEOUT -> "Pairing timeout"
    AdbSetupManager.ErrorKind.APPROVAL_TIMEOUT -> "Persetujuan debugging timeout"
    AdbSetupManager.ErrorKind.WRONG_CODE -> "Kode salah"
    AdbSetupManager.ErrorKind.PAIRING_FAILED -> "Pairing ditolak"
    AdbSetupManager.ErrorKind.AUTH_FAILED -> "Kunci ADB ditolak"
    AdbSetupManager.ErrorKind.CONNECT_FAILED -> "Koneksi ADB gagal"
    AdbSetupManager.ErrorKind.GRANT_FAILED -> "Izin tidak diberikan"
    AdbSetupManager.ErrorKind.HELPER_FAILED -> "Helper ADB gagal"
    AdbSetupManager.ErrorKind.NO_HELPER -> "Helper ADB belum ada"
    AdbSetupManager.ErrorKind.UNSUPPORTED -> "Android tidak didukung"
    else -> "Akses ADB gagal"
}

@Composable
private fun PermissionAppRow(
    icon: Int,
    title: String,
    detail: String,
    granted: Boolean,
    onRequest: () -> Unit,
) {
    AppRow(
        title = title,
        subtitle = detail,
        leadingIcon = icon,
        trailing = {
            if (granted) {
                AppTag(text = "Diizinkan")
            } else {
                FishButton(
                    text = "Izinkan",
                    onClick = onRequest,
                    variant = FishButtonVariant.Primary,
                    fillWidth = false,
                )
            }
        },
    )
}

@Composable
private fun BackendAppRow(
    name: String,
    detail: String,
    interactive: Boolean,
    selected: Boolean,
    statusText: String,
    onClick: () -> Unit,
) {
    val shape = FishShapes.Card
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(FishColors.Surface)
            .border(
                width = FishDims.Border,
                color = if (selected) FishColors.Accent else FishColors.Line,
                shape = shape,
            )
            .semantics {
                role = Role.RadioButton
                this.selected = selected
            }
            .then(
                if (interactive) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.RadioButton,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                color = if (interactive || selected) FishColors.Text else FishColors.TextDim,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = detail,
                color = FishColors.TextDim,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        AppTag(
            text = statusText,
            warn = !selected && statusText == "Tidak terdeteksi",
            dim = selected || statusText == "Tersedia" || statusText == "Pairing" ||
                statusText == "Izin belum ada",
        )
    }
}
