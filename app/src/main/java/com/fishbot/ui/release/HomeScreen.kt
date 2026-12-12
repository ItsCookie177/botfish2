package com.fishbot.ui.release

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.R
import com.fishbot.vision.GameState

@Composable
fun HomeScreen(
    vm: ReleaseViewModel,
    onStartSession: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenFeatures: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by vm.homeState.collectAsState()
    val gameState by vm.gameState.collectAsState()
    val buttonMismatch by vm.buttonMismatch.collectAsState()
    var confirmStop by remember { mutableStateOf(false) }
    var verifyButton by remember { mutableStateOf(false) }
    LaunchedEffect(buttonMismatch) {
        verifyButton = buttonMismatch
    }

    val data = state.contentOrNull()
    val running = data?.running == true
    val label = if (running) "Bot jalan \u00B7 " + gameStateLabel(gameState) else "Bot mati"

    Column(modifier = modifier.fillMaxSize()) {
        val content = state
        ScreenIn {
            Column(Modifier.fillMaxSize()) {
                ScreenHeader(
                    title = "FishBot",
                    running = running,
                    statusLabel = label,
                )
                when {
                    content is UiState.Loading -> Column(
                        Modifier.padding(FishDims.Edge),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SkeletonCard(height = 120)
                        SkeletonCard(height = 84)
                        SkeletonCard(height = 84)
                    }

                    content is UiState.Error -> Column(Modifier.padding(FishDims.Edge)) {
                        StateCard(
                            error = true,
                            icon = R.drawable.ic_warn,
                            title = "Terjadi masalah",
                            message = content.message,
                            actionLabel = "Coba lagi",
                            onAction = onOpenPermissions,
                        )
                    }

                    content is UiState.Empty -> Column(Modifier.padding(FishDims.Edge)) {
                        StateCard(
                            error = false,
                            icon = R.drawable.ic_fish,
                            title = "Masih kosong",
                            message = "Belum ada sesi. Tekan Mulai untuk memulai.",
                            actionLabel = "Muat ulang",
                            onAction = { vm.refreshBackend() },
                        )
                    }

                    data != null -> HomeContent(
                        data = data,
                        onOverlay = { vm.toggleOverlay() },
                        onOpenFeatures = onOpenFeatures,
                        onStart = {
                            if (data.running) {
                                confirmStop = true
                            } else {
                                onStartSession()
                            }
                        },
                    )
                }
            }
        }
    }

    if (verifyButton) {
        ConfirmDialog(
            title = "Periksa tombol lempar",
            message = "Posisi tombol lempar tidak cocok. Buka menu overlay lalu " +
                "tekan Deteksi HUD.",
            confirmLabel = "OK",
            onConfirm = {
                verifyButton = false
                vm.clearButtonMismatch()
                if (data?.overlayShown == false) vm.toggleOverlay()
            },
            onDismiss = {
                verifyButton = false
                vm.clearButtonMismatch()
            },
        )
    }

    if (confirmStop) {
        ConfirmDialog(
            title = "Berhenti total?",
            message = "Sesi diakhiri dan disimpan ke riwayat. Capture dan overlay ikut berhenti.",
            confirmLabel = "Berhenti",
            onConfirm = {
                confirmStop = false
                vm.stopBot()
            },
            onDismiss = { confirmStop = false },
        )
    }
}

@Composable
private fun HomeContent(
    data: HomeData,
    onOverlay: () -> Unit,
    onOpenFeatures: () -> Unit,
    onStart: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = FishDims.Edge)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatusBanner(
            ready = data.ready && data.buttonDetected,
            title = if (data.ready && data.buttonDetected) "Siap digunakan" else "Belum siap",
            message = if (!data.buttonDetected) {
                "Tombol lempar belum terdeteksi. Tekan Deteksi HUD di overlay."
            } else {
                "Versi 1.0.0 (release)" +
                    if (data.ready) "" else "\nIzin atau backend belum lengkap"
            },
        )

        FishCard {
            InfoRow(
                label = "Capture",
                value = if (data.captureRunning) "Aktif" else "Mati",
                chipColor = if (data.captureRunning) FishColors.ChipGreen else FishColors.ChipRed,
            )
            InfoRow(
                label = "Backend",
                value = data.backendName ?: "Belum ada",
                chipColor = if (data.backendName != null) FishColors.ChipGreen else FishColors.ChipRed,
            )
        }

        FishCard {
            Text(
                text = "Ringkasan sesi",
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = FishColors.Ink,
            )
            Spacer(Modifier.height(8.dp))
            val duration = data.durationSec
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryTile("Durasi", formatClock(duration), Modifier.weight(1f))
                SummaryTile("Status tas", data.bagStatus, Modifier.weight(1f))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FishButton(
                text = "Overlay",
                icon = R.drawable.ic_layers,
                onClick = onOverlay,
                variant = if (data.overlayShown) FishButtonVariant.Blue else FishButtonVariant.Sand,
                modifier = Modifier.weight(1f),
            )
            FishButton(
                text = "Pengaturan",
                icon = R.drawable.ic_nav_fitur,
                onClick = onOpenFeatures,
                variant = FishButtonVariant.Sand,
                modifier = Modifier.weight(1f),
            )
        }

        if (data.starting) {
            FishButton(
                text = "Menyiapkan\u2026",
                onClick = {},
                enabled = false,
                big = true,
                loading = true,
            )
        } else {
            FishButton(
                text = if (data.running) "Berhenti" else "Mulai",
                icon = if (data.running) R.drawable.ic_stop else R.drawable.ic_play,
                onClick = onStart,
                variant = if (data.running) FishButtonVariant.Red else FishButtonVariant.Green,
                enabled = data.running || data.startAllowed,
                big = true,
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, chipColor: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = FishColors.Ink)
        FishChip(value, chipColor)
    }
}

@Composable
private fun SummaryTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(FishColors.Sand)
            .padding(10.dp),
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FishColors.Ink.copy(alpha = 0.75f))
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = FishColors.Ink)
    }
}

fun gameStateLabel(state: GameState?): String = when (state) {
    GameState.IDLE -> "Idle"
    GameState.CASTING -> "Melempar"
    GameState.WAITING -> "Menunggu"
    GameState.BIG_BITE -> "Ikan besar"
    GameState.MINIGAME -> "Minigame"
    GameState.RESULT -> "Hasil"
    null -> "Idle"
}

fun formatClock(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return "%d:%02d:%02d".format(h, m, s)
}
