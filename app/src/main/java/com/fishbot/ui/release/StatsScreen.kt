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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.data.SessionStats
import com.fishbot.data.StatsData
import com.fishbot.data.StatsRange
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import com.fishbot.design.FishTokens

@Composable
fun StatsScreen(
    vm: ReleaseViewModel,
    modifier: Modifier = Modifier,
) {
    val ready by vm.sessionsReady.collectAsState()
    val sessions by vm.sessions.collectAsState()
    var rangeIndex by remember { mutableIntStateOf(0) }
    var switching by remember { mutableStateOf(true) }
    val range = if (rangeIndex == 0) StatsRange.WEEK else StatsRange.DAY

    LaunchedEffect(rangeIndex, ready) {
        switching = true
        if (ready) delay(280)
        switching = false
    }

    val data: StatsData? = remember(sessions, range, ready, switching) {
        if (ready && !switching) {
            SessionStats.build(sessions, range, System.currentTimeMillis())
        } else {
            null
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenIn {
            Column(Modifier.fillMaxSize()) {
                AppHeader(
                    title = "Statistik",
                    subtitle = "Tangkapan dan performa bot",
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
                        items = StatsRange.entries.map { it.label },
                        selected = rangeIndex,
                        onSelect = { rangeIndex = it },
                    )
                    if (data == null) {
                        SkeletonCard(height = 260)
                        SkeletonCard(height = 56)
                        SkeletonCard(height = 56)
                        SkeletonCard(height = 56)
                    } else {
                        ChartCard(data)
                        SummaryRow(
                            title = "Rasio sukses minigame",
                            subtitle = "Rata-rata periode ini",
                            value = if (data.summary.minigameAttempts > 0) {
                                "${(data.summary.minigameRate * 100).roundToInt()}%"
                            } else {
                                "\u2013"
                            },
                        )
                        SummaryRow(
                            title = "Rata-rata per jam",
                            subtitle = "Saat bot aktif",
                            value = if (data.summary.durationSec > 0) {
                                "${data.summary.fishPerHour} ikan"
                            } else {
                                "\u2013"
                            },
                        )
                        SummaryRow(
                            title = "Big bite tertangkap",
                            subtitle = "Ikon diketuk otomatis",
                            value = data.summary.bigBite.toString(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartCard(data: StatsData) {
    AppCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = data.title,
                color = FishColors.Text,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.height(0.dp))
            AppChip("${data.summary.totalFish} ikan")
        }
        Spacer(Modifier.height(6.dp))
        StatsLineChart(points = data.points, average = data.average)
    }
}

@Composable
private fun SummaryRow(title: String, subtitle: String, value: String) {
    AppRow(title = title, subtitle = subtitle) {
        AppChip(value)
    }
}
