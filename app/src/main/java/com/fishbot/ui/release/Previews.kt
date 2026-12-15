package com.fishbot.ui.release

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.fishbot.R

@Preview(showBackground = true, backgroundColor = 0xFF0B0B0D, widthDp = 340)
@Composable
private fun PreviewButtons() {
    FishTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FishButton("Mulai Mancing", {}, icon = R.drawable.ic_play, fillWidth = true)
            FishButton("Berhenti", {}, variant = FishButtonVariant.Danger, icon = R.drawable.ic_stop, fillWidth = true)
            FishButton("Sedang dimuat…", {}, loading = true, fillWidth = true)
            FishButton("Nonaktif", {}, enabled = false, fillWidth = true)
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0B0B0D, widthDp = 340)
@Composable
private fun PreviewBanner() {
    FishTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StatusBanner(ready = true, title = "Siap memancing", message = "Overlay & backend aktif")
            StatusBanner(ready = false, title = "Belum siap", message = "Izin overlay belum aktif")
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0B0B0D, widthDp = 340)
@Composable
private fun PreviewTiles() {
    FishTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FeatureTile("Minigame", R.drawable.ic_minigame, true, {}, Modifier.weight(1f))
                FeatureTile("Anti-stuck", R.drawable.ic_stuck, false, {}, Modifier.weight(1f))
            }
            FishCard {
                StatusPill(running = true, label = "Bot jalan")
                DelaySlider(value = 1_400, onValueChange = {}, onValueChangeFinished = {})
            }
            SkeletonCard()
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0B0B0D, widthDp = 340)
@Composable
private fun PreviewStates() {
    FishTheme {
        Column(
            Modifier.padding(16.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StateCard(error = true, icon = R.drawable.ic_warn, title = "Gagal memuat", message = "Data tidak terbaca", actionLabel = "Coba lagi", onAction = {})
            StateCard(error = false, icon = R.drawable.ic_fish, title = "Belum ada riwayat", message = "Sesi akan muncul di sini", actionLabel = "Muat ulang", onAction = {})
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0B0B0D, widthDp = 340)
@Composable
private fun PreviewNav() {
    FishTheme {
        BottomNav(currentRoute = FishTab.Home.route, onSelect = {})
    }
}
