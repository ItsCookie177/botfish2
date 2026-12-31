package com.fishbot.ui.release

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.R
import com.fishbot.data.SessionRecord
import com.fishbot.data.SessionStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.fishbot.design.FishTokens

private val FILTERS = listOf("Semua", "Selesai", "Dihentikan", "Error")

@Composable
fun HistoryScreen(
    vm: ReleaseViewModel,
    modifier: Modifier = Modifier,
) {
    val sessions by vm.sessions.collectAsState()
    val ready by vm.sessionsReady.collectAsState()
    var filter by remember { mutableIntStateOf(0) }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    val selected = sessions.firstOrNull { it.id == selectedId }
    BackHandler(enabled = selected != null) { selectedId = null }
    if (selected != null) {
        SessionDetail(
            record = selected,
            onBack = { selectedId = null },
            modifier = modifier,
        )
    } else {
        Column(modifier = modifier.fillMaxSize()) {
            ScreenIn {
                Column(Modifier.fillMaxSize()) {
                    AppHeader(
                        title = "Riwayat",
                        subtitle = "Sesi memancing sebelumnya",
                        trailing = {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(FishColors.Surface)
                                    .border(FishDims.Border, FishColors.Line, CircleShape)
                                    .clickable(role = Role.Button) { confirmClear = true }
                                    .semantics { contentDescription = "Hapus semua riwayat" },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_trash),
                                    contentDescription = null,
                                    tint = FishColors.Text,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        },
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = FishDims.Edge)
                            .padding(top = 14.dp, bottom = FishTokens.NAV_CLEARANCE_DP.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AppSegmented(
                            items = FILTERS,
                            selected = filter,
                            onSelect = { filter = it },
                        )
                        if (!ready) {
                            SkeletonCard(height = 64)
                            SkeletonCard(height = 64)
                            SkeletonCard(height = 64)
                        } else {
                            val filtered = sessions.filter { record ->
                                filter == 0 || record.status.label == FILTERS[filter]
                            }
                            if (filtered.isEmpty()) {
                                EmptyState(
                                    title = if (sessions.isEmpty()) "Riwayat kosong" else "Tidak ada sesi",
                                    message = if (sessions.isEmpty()) {
                                        "Sesi yang selesai akan muncul di sini"
                                    } else {
                                        "Tidak ada sesi dengan status ini"
                                    },
                                )
                            } else {
                                filtered.forEach { record ->
                                    HistoryRow(record = record, onClick = { selectedId = record.id })
                                }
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
            message = "Semua sesi akan dihapus dan tidak bisa dikembalikan.",
            confirmLabel = "Hapus",
            onConfirm = {
                confirmClear = false
                selectedId = null
                vm.clearHistory()
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun HistoryRow(record: SessionRecord, onClick: () -> Unit) {
    AppRow(
        title = entryTitle(record),
        subtitle = "${formatDurationShort(record.durationSec)} \u00B7 ${record.fish} ikan",
        onClick = onClick,
        trailing = {
            AppTag(
                text = record.status.label,
                warn = record.status == SessionStatus.ERROR,
                dim = record.status == SessionStatus.DIHENTIKAN,
            )
            Spacer(Modifier.size(6.dp))
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = FishColors.TextDim,
                modifier = Modifier.size(16.dp),
            )
        },
    )
}

@Composable
private fun SessionDetail(
    record: SessionRecord,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenIn {
            Column(Modifier.fillMaxSize()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(FishColors.Surface)
                            .border(FishDims.Border, FishColors.Line, CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = onBack,
                            )
                            .semantics { contentDescription = "Kembali" },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_left),
                            contentDescription = null,
                            tint = FishColors.Text,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.size(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = entryTitle(record),
                            color = FishColors.Text,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = "Detail sesi",
                            color = FishColors.TextDim,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    AppTag(
                        text = record.status.label,
                        warn = record.status == SessionStatus.ERROR,
                        dim = record.status == SessionStatus.DIHENTIKAN,
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(FishDims.Border)
                        .background(FishColors.Line),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = FishDims.Edge)
                        .padding(top = 14.dp, bottom = FishTokens.NAV_CLEARANCE_DP.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile("Durasi", formatDurationShort(record.durationSec), Modifier.weight(1f))
                        StatTile("Ikan", record.fish.toString(), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(
                            "Sukses minigame",
                            if (record.minigameAttempts > 0) {
                                "${(record.minigameRate * 100).roundToInt()}%"
                            } else {
                                "\u2013"
                            },
                            Modifier.weight(1f),
                        )
                        StatTile("Big bite", record.bigBite.toString(), Modifier.weight(1f))
                    }
                    AppCard {
                        KvRow(
                            label = "Rata-rata per jam",
                            value = if (record.durationSec > 0) "${record.fishPerHour} ikan" else "\u2013",
                        )
                        Box(Modifier.fillMaxWidth().height(1.dp).background(FishColors.Line))
                        KvRow(label = "Mode", value = record.mode)
                        Box(Modifier.fillMaxWidth().height(1.dp).background(FishColors.Line))
                        KvRow(label = "Metode tap", value = record.tapMethod)
                        if (record.status == SessionStatus.ERROR && record.cause != null) {
                            Box(Modifier.fillMaxWidth().height(1.dp).background(FishColors.Line))
                            KvRow(
                                label = "Penyebab",
                                value = record.cause,
                                valueColor = FishColors.Warn,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val dayFormat = SimpleDateFormat("d MMM", Locale.forLanguageTag("id-ID"))
private val timeFormat = SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID"))

private fun entryTitle(record: SessionRecord): String {
    val date = Date(record.startedAt)
    return "${dayFormat.format(date)} \u00B7 ${timeFormat.format(date)}"
}
