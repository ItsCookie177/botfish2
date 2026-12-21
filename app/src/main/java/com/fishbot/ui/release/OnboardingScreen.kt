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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.fishbot.input.BackendPreference
import rikka.shizuku.Shizuku

private const val SHIZUKU_REQUEST = 1001

@Composable
fun OnboardingScreen(
    vm: ReleaseViewModel,
    onRequestOverlay: () -> Unit,
    onRequestCapture: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by remember { mutableIntStateOf(0) }

    val overlay by vm.overlayPermission.collectAsState()
    val captureGranted by vm.captureGranted.collectAsState()
    val captureRunning by vm.captureRunning.collectAsState()
    val backend by vm.backend.collectAsState()

    val captureReady = captureGranted || captureRunning
    val askShizuku = {
        if (runCatching { Shizuku.pingBinder() }.getOrDefault(false) &&
            runCatching { Shizuku.checkSelfPermission() }.getOrDefault(-1) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { Shizuku.requestPermission(SHIZUKU_REQUEST) }
        }
        vm.refreshBackend()
    }

    LaunchedEffect(step) {
        if (step == 1) vm.refreshBackend()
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
                    1 -> "Metode tap"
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
                    1 -> "Pilih cara bot mengetuk layar game."
                    else -> "Semua sudah beres. Pengaturan bisa diubah kapan saja di overlay."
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
                    val shizukuConnected = backend.activeName
                        ?.startsWith("Shizuku", ignoreCase = true) == true &&
                        backend.shizukuAvailable
                    BackendAppRow(
                        name = "Shizuku",
                        detail = "Disarankan \u00B7 tanpa root",
                        interactive = backend.shizukuAlive || backend.shizukuAvailable,
                        selected = shizukuConnected,
                        statusText = when {
                            shizukuConnected -> "Terhubung"
                            backend.shizukuAvailable -> "Tersedia"
                            backend.shizukuAlive -> "Izin belum ada"
                            else -> "Tidak terdeteksi"
                        },
                        onClick = {
                            if (backend.shizukuAvailable) {
                                vm.connectBackend(BackendPreference.SHIZUKU)
                            } else {
                                askShizuku()
                            }
                        },
                    )
                    val rootConnected = backend.activeName
                        ?.startsWith("Root", ignoreCase = true) == true &&
                        backend.rootAvailable
                    BackendAppRow(
                        name = "Root",
                        detail = "Butuh perangkat ter-root",
                        interactive = backend.rootAvailable,
                        selected = rootConnected,
                        statusText = when {
                            rootConnected -> "Terhubung"
                            backend.rootAvailable -> "Tersedia"
                            else -> "Tidak terdeteksi"
                        },
                        onClick = { vm.connectBackend(BackendPreference.ROOT) },
                    )
                    Spacer(Modifier.height(2.dp))
                    FishButton(
                        text = "Cek ulang",
                        onClick = askShizuku,
                        variant = FishButtonVariant.Secondary,
                    )
                }

                else -> {
                    val rows = listOf(
                        "Tampil di atas aplikasi lain" to overlay,
                        "Rekam layar" to captureReady,
                        "Metode tap: ${backend.tapLabel}" to backend.tapAlive,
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
            if (step < 2) {
                FishButton(
                    text = "Lewati",
                    onClick = onFinished,
                    variant = FishButtonVariant.Secondary,
                    modifier = Modifier.weight(1f),
                )
            }
            FishButton(
                text = if (step < 2) "Lanjut" else "Mulai",
                onClick = {
                    if (step < 2) {
                        step++
                    } else {
                        onFinished()
                    }
                },
                variant = FishButtonVariant.Primary,
                modifier = Modifier.weight(1f),
            )
        }
    }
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
                color = if (interactive) FishColors.Text else FishColors.TextDim,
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
            warn = !selected && !interactive,
            dim = selected || (interactive && !selected),
        )
    }
}
