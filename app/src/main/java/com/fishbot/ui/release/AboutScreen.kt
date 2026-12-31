package com.fishbot.ui.release

import android.os.Build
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.BuildConfig
import com.fishbot.R
import com.fishbot.design.FishTokens

@Composable
fun AboutScreen(
    vm: ReleaseViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val loaded by vm.loaded.collectAsState()
    val loadError by vm.loadError.collectAsState()
    val overlayPermission by vm.overlayPermission.collectAsState()
    val captureGranted by vm.captureGranted.collectAsState()
    val captureRunning by vm.captureRunning.collectAsState()
    val overlayShown by vm.overlayShown.collectAsState()
    val backend by vm.backend.collectAsState()
    val glass by vm.glass.collectAsState()
    var confirmReset by remember { mutableStateOf(false) }
    var helpOpen by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenIn {
            Column(Modifier.fillMaxSize()) {
                AppHeader(
                    title = "Tentang",
                    subtitle = "Versi, izin, dan bantuan",
                )
                when {
                    !loaded -> Column(
                        Modifier.padding(FishDims.Edge),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SkeletonCard(height = 120)
                        SkeletonCard(height = 64)
                        SkeletonCard(height = 64)
                    }

                    loadError != null -> Column(Modifier.padding(FishDims.Edge)) {
                        AppCard {
                            Text(
                                text = "Terjadi masalah",
                                color = FishColors.Text,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = loadError.orEmpty(),
                                color = FishColors.TextDim,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(12.dp))
                            FishButton(
                                text = "Coba lagi",
                                onClick = { vm.refreshBackend() },
                                variant = FishButtonVariant.Secondary,
                                fillWidth = false,
                            )
                        }
                    }

                    else -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = FishDims.Edge)
                            .padding(top = 14.dp, bottom = FishTokens.NAV_CLEARANCE_DP.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ProfileCard()
                        SectionCaption("Status")
                        StatusRow(
                            icon = R.drawable.ic_layers,
                            title = "Tampil di atas aplikasi lain",
                            detail = if (overlayPermission) "Diizinkan" else "Belum diizinkan",
                            ready = overlayPermission,
                        )
                        StatusRow(
                            icon = R.drawable.ic_capture,
                            title = "Rekam layar",
                            detail = if (captureGranted || captureRunning) {
                                if (captureRunning) "Aktif" else "Diizinkan"
                            } else {
                                "Belum diizinkan"
                            },
                            ready = captureGranted || captureRunning,
                        )
                        StatusRow(
                            icon = R.drawable.ic_tap,
                            title = "Metode tap",
                            detail = "${backend.tapLabel} \u00B7 " +
                                if (backend.tapAlive) "terhubung" else "mati",
                            ready = backend.tapAlive,
                        )
                        SectionCaption("Perangkat")
                        AppCard {
                            val dm = context.resources.displayMetrics
                            KvRow("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                            Divider()
                            KvRow("Layar", "${dm.widthPixels} \u00D7 ${dm.heightPixels}")
                            Divider()
                            KvRow("Overlay", if (overlayShown) "Aktif" else "Mati")
                        }
                        SectionCaption("Tampilan")
                        AppCard {
                            val glassDetail = when {
                                glass.autoOffReason != null -> glass.autoOffReason.orEmpty()
                                !glass.supported -> "Butuh Android 12 atau lebih baru"
                                else -> "Efek kaca pada aplikasi dan overlay"
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                ) {
                                    Text(
                                        text = "Liquid glass",
                                        color = FishColors.Text,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                    Text(
                                        text = glassDetail,
                                        color = FishColors.TextDim,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                AppToggle(
                                    checked = glass.userEnabled,
                                    onCheckedChange = { vm.setLiquidGlass(it) },
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        FishButton(
                            text = "Pusat bantuan",
                            icon = R.drawable.ic_help,
                            onClick = { helpOpen = true },
                            variant = FishButtonVariant.Secondary,
                        )
                        FishButton(
                            text = "Reset pengaturan overlay",
                            icon = R.drawable.ic_trash,
                            onClick = { confirmReset = true },
                            variant = FishButtonVariant.Danger,
                        )
                    }
                }
            }
        }
    }

    if (confirmReset) {
        ConfirmDialog(
            title = "Reset pengaturan overlay?",
            message = "Tema, ukuran pil, posisi panel, dan fitur overlay kembali ke nilai bawaan. " +
                "Overlay yang sedang tampil akan ditutup.",
            confirmLabel = "Reset",
            onConfirm = {
                confirmReset = false
                vm.resetOverlaySettings()
            },
            onDismiss = { confirmReset = false },
        )
    }

    if (helpOpen) {
        AppInfoDialog(
            title = "Pusat bantuan",
            message = "1. Pastikan Shizuku berjalan dan izinnya diberikan, atau beri akses root.\n" +
                "2. Tekan Mulai di Home: game wibuku.app.wibuku terbuka dan overlay muncul.\n" +
                "3. Nyalakan bot dari pil overlay. Pengaturan bot ada di panel overlay.\n" +
                "4. Kalau metode tap putus, bot dijeda dan lanjut otomatis saat tersambung.",
            onDismiss = { helpOpen = false },
        )
    }
}

@Composable
private fun ProfileCard() {
    val versionLabel = if (BuildConfig.DEBUG) "Debug" else "Release"
    AppCard {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(FishColors.ChipBg)
                    .border(FishDims.Border, FishColors.Line, RoundedCornerShape(18.dp)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_fish),
                    contentDescription = null,
                    tint = FishColors.Text,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "FishBot",
                color = FishColors.Text,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = "Versi ${BuildConfig.VERSION_NAME} \u00B7 $versionLabel",
                color = FishColors.TextDim,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun StatusRow(
    icon: Int,
    title: String,
    detail: String,
    ready: Boolean,
) {
    AppRow(
        title = title,
        subtitle = detail,
        leadingIcon = icon,
        trailing = {
            AppTag(
                text = if (ready) "Siap" else "Belum",
                warn = !ready,
            )
        },
    )
}

@Composable
private fun Divider() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(FishColors.Line),
    )
}
