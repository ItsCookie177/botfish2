package com.fishbot.ui.release

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.ui.unit.dp
import com.fishbot.R
import com.fishbot.data.ChartPoint

@Preview(showBackground = true, backgroundColor = 0xFF0B0B0D, widthDp = 340)
@Composable
private fun PreviewButtons() {
    FishTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FishButton("Mulai", {}, icon = R.drawable.ic_play, fillWidth = true)
            FishButton("Tutup overlay", {}, variant = FishButtonVariant.Danger, icon = R.drawable.ic_stop)
            FishButton("Cek ulang", {}, variant = FishButtonVariant.Secondary)
            FishButton("Nonaktif", {}, enabled = false)
            FishButton("Memuat\u2026", {}, loading = true)
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0B0B0D, widthDp = 340)
@Composable
private fun PreviewCards() {
    FishTheme {
        Column(
            Modifier.background(FishColors.Bg).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppSegmented(listOf("7 hari", "24 jam"), 0, {})
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Ikan", "128", Modifier.weight(1f))
                StatTile("Sukses minigame", "91%", Modifier.weight(1f))
            }
            AppRow(
                title = "20 Des \u00B7 19:42",
                subtitle = "1j 12m \u00B7 128 ikan",
                trailing = { AppTag("Selesai") },
            )
            AppChip("\u25CF Shizuku")
            AppChip("\u25CF Shizuku mati", tone = FishChipTone.Warn)
            AppToggle(checked = false, onCheckedChange = {})
            StatsLineChart(
                points = listOf(
                    ChartPoint("Sen", 84),
                    ChartPoint("Sel", 112),
                    ChartPoint("Rab", 97),
                    ChartPoint("Kam", 140),
                    ChartPoint("Jum", 128),
                    ChartPoint("Sab", 171),
                    ChartPoint("Min", 119),
                ),
                average = 121f,
            )
            SkeletonCard(height = 56)
            EmptyState("Riwayat kosong", "Sesi yang selesai akan muncul di sini")
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0B0B0D, widthDp = 340)
@Composable
private fun PreviewNav() {
    FishTheme {
        BottomNav(currentRoute = FishTab.Home.route, onSelect = {}, backdrop = rememberLayerBackdrop())
    }
}
