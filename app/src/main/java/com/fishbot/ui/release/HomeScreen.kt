package com.fishbot.ui.release

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.R
import kotlin.math.roundToInt
import com.fishbot.design.FishTokens

@Composable
fun HomeScreen(
    vm: ReleaseViewModel,
    onRequestStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by vm.homeState.collectAsState()
    val backend by vm.backend.collectAsState()
    var tapDialog by remember { mutableStateOf(false) }
    val backendName = backend.tapLabel
    val disconnectDialogMessage =
        "Nyalakan Shizuku, beri akses root, atau pairing lewat FishBot di menu Tentang."
    val checkTap = {
        vm.refreshBackend { fresh ->
            vm.showToast(
                if (fresh.tapAlive) {
                    "${fresh.tapLabel} terhubung"
                } else if (fresh.activeName == null) {
                    "Metode tap belum aktif"
                } else {
                    "${fresh.tapLabel} masih mati"
                },
            )
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenIn {
            Column(Modifier.fillMaxSize()) {
                AppHeader(
                    title = "FishBot",
                    subtitle = "Auto-fisher untuk game mancing",
                    logo = true,
                    trailing = {
                        val alive = backend.tapAlive
                        val chipLabel = when {
                            alive -> "\u25CF $backendName"
                            backend.activeName == null -> "\u25CF Metode tap mati"
                            else -> "\u25CF $backendName mati"
                        }
                        AppChip(
                            text = chipLabel,
                            tone = if (alive) FishChipTone.Neutral else FishChipTone.Warn,
                            onClick = {
                                if (alive) {
                                    vm.showToast("$backendName terhubung")
                                } else {
                                    tapDialog = true
                                }
                            },
                        )
                    },
                )
                when (val content = state) {
                    is UiState.Loading -> Column(
                        Modifier.padding(FishDims.Edge),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SkeletonCard(height = 86)
                        SkeletonCard(height = 74)
                        SkeletonCard(height = 48)
                        SkeletonCard(height = 140)
                    }

                    is UiState.Error -> Column(Modifier.padding(FishDims.Edge)) {
                        FishCardFallback(
                            title = "Terjadi masalah",
                            message = content.message,
                            actionLabel = "Coba lagi",
                            onAction = { vm.refreshBackend() },
                        )
                    }

                    is UiState.Empty -> Unit

                    is UiState.Content -> HomeContent(
                        data = content.value,
                        tapMethodName = backendName,
                        tapMethodAlive = backend.tapAlive,
                        onRetryTap = checkTap,
                        onOpenSetup = { vm.reopenOnboarding(atTap = true) },
                        onStart = {
                            if (backend.tapAlive) onRequestStart() else tapDialog = true
                        },
                        onCloseOverlay = { vm.closeOverlay() },
                    )
                }
            }
        }
    }

    if (tapDialog) {
        ConfirmDialog(
            title = "Metode tap belum aktif",
            message = disconnectDialogMessage,
            confirmLabel = "Cek ulang",
            danger = false,
            onConfirm = {
                tapDialog = false
                checkTap()
            },
            onDismiss = { tapDialog = false },
        )
    }
}

@Composable
private fun HomeContent(
    data: HomeData,
    tapMethodName: String,
    tapMethodAlive: Boolean,
    onRetryTap: () -> Unit,
    onOpenSetup: () -> Unit,
    onStart: () -> Unit,
    onCloseOverlay: () -> Unit,
) {
    var confirmClose by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = FishDims.Edge)
            .padding(top = 14.dp, bottom = FishTokens.NAV_CLEARANCE_DP.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!tapMethodAlive) {
            val shape = FishShapes.Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(FishColors.Surface)
                    .border(FishDims.Border, FishColors.WarnBorder, shape)
                    .padding(12.dp),
            ) {
                Text(
                    text = "Metode tap tidak aktif",
                    color = FishColors.Warn,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Bot tidak bisa mengetuk layar. Pilih root, Shizuku, atau pairing lewat FishBot.",
                    color = FishColors.TextDim,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(10.dp))
                FishButton(
                    text = "Atur akses",
                    onClick = onOpenSetup,
                    variant = FishButtonVariant.Primary,
                )
                Spacer(Modifier.height(6.dp))
                FishButton(
                    text = "Cek ulang",
                    onClick = onRetryTap,
                    variant = FishButtonVariant.Secondary,
                )
            }
        }

        StatusCard(data = data)
        TimerCard(durationSec = data.durationSec)

        if (data.overlayShown) {
            FishButton(
                text = "Tutup overlay",
                icon = R.drawable.ic_stop,
                onClick = { confirmClose = true },
                variant = FishButtonVariant.Danger,
            )
        } else {
            FishButton(
                text = "Mulai",
                icon = R.drawable.ic_play,
                onClick = onStart,
                variant = FishButtonVariant.Primary,
            )
        }

        SectionCaption("Sesi ini")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Ikan", data.fishCount.toString(), Modifier.weight(1f))
                StatTile(
                    "Sukses minigame",
                    data.minigameRate?.let { "${(it * 100).roundToInt()}%" } ?: "\u2013",
                    Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Big bite", data.bigBiteCaught.toString(), Modifier.weight(1f))
                StatTile(
                    "Rata-rata per jam",
                    data.fishPerHour?.toString() ?: "\u2013",
                    Modifier.weight(1f),
                )
            }
        }

        Text(
            text = "Mulai membuka wibuku.app.wibuku dan menyalakan overlay otomatis. " +
                "Bot tetap mati sampai kamu menyalakannya dari overlay.",
            color = FishColors.TextDim,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }

    if (confirmClose) {
        ConfirmDialog(
            title = "Tutup overlay?",
            message = "Pil dan panel disembunyikan dan bot berhenti. Game tetap terbuka.",
            confirmLabel = "Tutup",
            onConfirm = {
                confirmClose = false
                onCloseOverlay()
            },
            onDismiss = { confirmClose = false },
        )
    }
}

@Composable
private fun StatusCard(data: HomeData) {
    val title = when {
        data.paused -> "Bot dijeda \u00B7 Terputus"
        data.botRunning -> "Bot aktif"
        data.overlayShown -> "Overlay aktif \u00B7 bot mati"
        else -> "Overlay mati"
    }
    val subtitle = when {
        data.paused -> "Koneksi tap terputus, bot lanjut otomatis saat tersambung"
        data.botRunning -> "Berjalan di wibuku.app.wibuku"
        data.overlayShown -> "Nyalakan bot dari overlay di dalam game"
        else -> "Tekan Mulai untuk membuka game"
    }
    val stage = when {
        data.paused -> "Terputus"
        data.botRunning -> data.stageLabel
        data.overlayShown -> "Siaga"
        else -> "Idle"
    }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(active = data.botRunning && !data.paused)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = FishColors.Text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = subtitle,
                    color = FishColors.TextDim,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 15.sp,
                )
            }
            Spacer(Modifier.size(8.dp))
            AppChip(stage, tone = if (data.paused) FishChipTone.Warn else FishChipTone.Neutral)
        }
    }
}

@Composable
private fun StatusDot(active: Boolean) {
    val motion = rememberMotionEnabled()
    val infinite = rememberInfiniteTransition(label = "dot")
    val halo by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "halo",
    )
    Box(contentAlignment = Alignment.Center) {
        if (active && motion) {
            Box(
                Modifier
                    .size(18.dp)
                    .alpha(0.18f * (1f - halo))
                    .clip(CircleShape)
                    .background(FishColors.Accent),
            )
        }
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (active) FishColors.Accent else FishColors.Track),
        )
    }
}

@Composable
private fun TimerCard(durationSec: Long) {
    AppCard {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
                .semantics { contentDescription = "Timer sesi ${formatClock(durationSec)}" },
        ) {
            Text(
                text = "Timer sesi",
                color = FishColors.TextDim,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = formatClock(durationSec),
                color = FishColors.Text,
                fontSize = 38.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** Kartu error sederhana tanpa komponen lama. */
@Composable
private fun FishCardFallback(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    AppCard {
        Text(title, color = FishColors.Text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            color = FishColors.TextDim,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(12.dp))
        FishButton(
            text = actionLabel,
            onClick = onAction,
            variant = FishButtonVariant.Secondary,
            fillWidth = false,
        )
    }
}
