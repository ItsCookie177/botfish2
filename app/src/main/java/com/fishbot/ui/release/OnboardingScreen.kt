package com.fishbot.ui.release

import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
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
    val loaded by vm.loaded.collectAsState()
    val askShizuku = {
        if (runCatching { Shizuku.pingBinder() }.getOrDefault(false) &&
            runCatching { Shizuku.checkSelfPermission() }.getOrDefault(-1) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { Shizuku.requestPermission(SHIZUKU_REQUEST) }
        }
        vm.refreshBackend()
    }
    val loadError by vm.loadError.collectAsState()

    LaunchedEffect(step) {
        if (step == 1) vm.refreshBackend()
    }

    val captureReady = captureGranted || captureRunning
    val canContinue = when (step) {
        0 -> overlay && captureReady
        1 -> backend.activeName != null
        else -> true
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 10.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = FishDims.Edge),
        ) {
            Text(
                text = "Langkah ${step + 1} dari 3",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = FishColors.Text,
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(FishColors.Secondary),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((step + 1) / 3f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(FishColors.AccentBrush),
                )
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(FishDims.Border)
                    .background(FishColors.Line),
            )
        }
        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FishDims.Edge)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ScreenGate(
                loaded = loaded,
                error = loadError,
                onRetry = { vm.refreshBackend() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                when (step) {
                    0 -> FishCard {
                        Text(
                            text = "Izinkan akses",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = FishColors.Text,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Dua izin ini dibutuhkan agar FishBot bisa tampil dan " +
                                "melihat layar game.",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = FishColors.TextDim,
                        )
                        Spacer(Modifier.height(10.dp))
                        PermissionRow(
                            icon = R.drawable.ic_layers,
                            title = "Tampil di atas aplikasi lain",
                            message = "Untuk tombol kontrol overlay",
                            granted = overlay,
                            onRequest = onRequestOverlay,
                        )
                        PermissionRow(
                            icon = R.drawable.ic_capture,
                            title = "Rekam layar",
                            message = "Untuk membaca keadaan game",
                            granted = captureReady,
                            onRequest = onRequestCapture,
                        )
                    }

                    1 -> FishCard {
                        Text(
                            text = "Pilih backend",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = FishColors.Text,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Cara FishBot mengirim tap ke game.",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = FishColors.TextDim,
                        )
                        Spacer(Modifier.height(10.dp))
                        BackendOption(
                            name = "Shizuku",
                            detail = "Terdeteksi \u00B7 berjalan",
                            available = backend.shizukuAvailable,
                            selected = backend.activeName?.equals("Shizuku", ignoreCase = true) == true,
                            onClick = { vm.connectBackend(BackendPreference.SHIZUKU) },
                        )
                        Spacer(Modifier.height(8.dp))
                        BackendOption(
                            name = "Root",
                            detail = if (backend.rootAvailable) {
                                "Akses root diberikan"
                            } else {
                                "Belum diizinkan"
                            },
                            available = backend.rootAvailable,
                            selected = backend.activeName?.equals("Root", ignoreCase = true) == true,
                            onClick = { vm.connectBackend(BackendPreference.ROOT) },
                        )
                        if (!backend.anyAvailable) {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(com.fishbot.design.FishTokens.RADIUS_CONTROL.dp))
                                    .background(FishColors.DangerBg)
                                    .padding(10.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_warn),
                                    contentDescription = null,
                                    tint = FishColors.DangerText,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Tidak ada backend tersedia. Pasang dan jalankan " +
                                        "Shizuku, lalu cek ulang.",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FishColors.DangerText,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        FishButton(
                            text = "Cek ulang",
                            onClick = askShizuku,
                            variant = FishButtonVariant.Secondary,
                        )
                        if (backend.activeName != null) {
                            Spacer(Modifier.height(8.dp))
                            FishChip(
                                text = "Tersambung: ${backend.activeName}",
                                tone = FishChipTone.Positive,
                                icon = R.drawable.ic_check,
                            )
                        }
                    }

                    else -> FishCard {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = FishColors.Text,
                                modifier = Modifier.size(52.dp),
                            )
                            Text(
                                text = "Semua siap!",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = FishColors.Text,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Izin aktif dan backend ${backend.activeName ?: "-"} " +
                                    "terhubung. Kamu bisa mulai kapan saja.",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = FishColors.TextDim,
                            )
                        }
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = FishDims.Edge)
                .padding(bottom = 14.dp),
        ) {
            FishButton(
                text = "Kembali",
                onClick = { if (step > 0) step-- },
                variant = FishButtonVariant.Secondary,
                enabled = step > 0,
                modifier = Modifier.weight(1f),
            )
            FishButton(
                text = if (step == 2) "Mulai" else "Lanjut",
                onClick = {
                    if (step < 2) {
                        step++
                    } else {
                        onFinished()
                    }
                },
                enabled = canContinue,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PermissionRow(
    icon: Int,
    title: String,
    message: String,
    granted: Boolean,
    onRequest: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = FishColors.TextDim,
            modifier = Modifier.size(22.dp),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
        ) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = FishColors.Text)
            Text(
                message,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = FishColors.TextDim,
            )
        }
        if (granted) {
            FishChip("Diizinkan", FishChipTone.Positive, icon = R.drawable.ic_check)
        } else {
            FishButton(
                text = "Izinkan",
                onClick = onRequest,
                fillWidth = false,
                modifier = Modifier.height(FishDims.TouchTarget),
            )
        }
    }
}

@Composable
private fun BackendOption(
    name: String,
    detail: String,
    available: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(com.fishbot.design.FishTokens.RADIUS_CONTROL.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) FishColors.Accent.copy(alpha = 0.18f) else FishColors.Secondary)
            .border(
                width = FishDims.Border,
                color = if (selected) FishColors.Accent else FishColors.Line,
                shape = shape,
            )
            .clickable(role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onClick)
            .padding(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = FishColors.Text)
            Text(
                text = detail,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = FishColors.TextDim,
            )
        }
        FishChip(
            text = if (available) "Tersedia" else "Tidak ada",
            tone = if (available) FishChipTone.Positive else FishChipTone.Negative,
        )
    }
}
