package com.fishbot.ui.release

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    vm: ReleaseViewModel,
    modifier: Modifier = Modifier,
) {
    val entries by vm.history.collectAsState()
    val loaded by vm.loaded.collectAsState()
    val loadError by vm.loadError.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }
    val captureRunning by vm.captureRunning.collectAsState()

    Column(modifier = modifier.fillMaxSize()) {
        ScreenIn {
            Column(Modifier.fillMaxSize()) {
                ScreenHeader(
                    title = "Riwayat",
                    running = captureRunning,
                    statusLabel = if (captureRunning) "Capture aktif" else "Capture mati",
                )
                ScreenGate(
                    loaded = loaded,
                    error = loadError,
                    onRetry = { vm.refreshBackend() },
                    empty = entries.isEmpty(),
                    emptyTitle = "Belum ada riwayat",
                    emptyMessage = "Sesi yang sudah selesai akan muncul di sini.",
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = FishDims.Edge)
                            .padding(top = 12.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "${entries.size} sesi",
                                color = FishColors.TextDim,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            FishButton(
                                text = "Hapus riwayat",
                                icon = R.drawable.ic_trash,
                                onClick = { confirmClear = true },
                                variant = FishButtonVariant.Danger,
                                fillWidth = false,
                                modifier = Modifier.height(FishDims.TouchTarget),
                            )
                        }
                        entries.forEach { entry ->
                            FishCard {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = formatEntryDate(entry.epochMillis),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = FishColors.Text,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (showEntryStatus(entry.status)) {
                                        FishChip(entry.status, statusTone(entry.kind))
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Durasi ${formatClock(entry.durationSec)}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FishColors.TextDim,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        ConfirmDialog(
            title = "Hapus riwayat?",
            message = "Semua catatan sesi dihapus dan tidak bisa dikembalikan.",
            confirmLabel = "Hapus",
            onConfirm = {
                confirmClear = false
                vm.clearHistory()
            },
            onDismiss = { confirmClear = false },
        )
    }
}

/** Alasan berhenti otomatis ("Batas strike", "Tas penuh") tidak ditampilkan. */
private fun showEntryStatus(status: String): Boolean = when (status) {
    "Big bite", "Batas strike", "Tas penuh" -> false
    else -> true
}

private fun statusTone(kind: String): FishChipTone =
    if (kind == "r") FishChipTone.Negative else FishChipTone.Neutral

private fun formatEntryDate(epochMillis: Long): String {
    val format = SimpleDateFormat("d MMM yyyy \u00B7 HH:mm", Locale.forLanguageTag("id-ID"))
    return format.format(Date(epochMillis))
}
