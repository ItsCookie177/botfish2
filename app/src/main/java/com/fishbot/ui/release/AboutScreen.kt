package com.fishbot.ui.release

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.BuildConfig
import com.fishbot.R

@Composable
fun AboutScreen(
    vm: ReleaseViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val loaded by vm.loaded.collectAsState()
    val loadError by vm.loadError.collectAsState()
    val captureRunning by vm.captureRunning.collectAsState()

    Column(modifier = modifier.fillMaxSize()) {
        ScreenIn {
            Column(Modifier.fillMaxSize()) {
                ScreenHeader(
                    title = "Tentang",
                    running = captureRunning,
                    statusLabel = if (captureRunning) "Capture aktif" else "Capture mati",
                )
                ScreenGate(
                    loaded = loaded,
                    error = loadError,
                    onRetry = { vm.refreshBackend() },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = FishDims.Edge)
                            .padding(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FishCard {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_fishbot_horizontal),
                                    contentDescription = "FishBot",
                                    modifier = Modifier
                                        .width(148.dp)
                                        .height(52.dp),
                                    contentScale = ContentScale.Fit,
                                )
                                Text(
                                    text = "FishBot",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = FishColors.Ink,
                                )
                                Text(
                                    text = "Versi ${BuildConfig.VERSION_NAME} (release)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FishColors.Ink.copy(alpha = 0.75f),
                                )
                            }
                        }

                        FishCard {
                            Text(
                                text = "Cara kerja",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = FishColors.Ink,
                            )
                            Spacer(Modifier.height(6.dp))
                            NumberedItem(1, "Merekam layar untuk membaca keadaan game dari warna piksel.")
                            NumberedItem(2, "Mengenali tahap: Idle, Melempar, Menunggu, Minigame, Hasil.")
                            NumberedItem(3, "Menyuntik tap/tahan lewat Shizuku atau root.")
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(FishShapes.Card)
                                .background(FishColors.Chip)
                                .padding(12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_warn),
                                    contentDescription = null,
                                    tint = FishColors.Ink,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "Peringatan",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = FishColors.Ink,
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Memakai bot di game online dapat melanggar Syarat Layanan " +
                                    "dan berisiko membuat akun diblokir. Gunakan dengan risiko sendiri.",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = FishColors.Ink,
                            )
                        }

                        FishButton(
                            text = "Buka izin sistem",
                            icon = R.drawable.ic_nav_fitur,
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.parse("package:${context.packageName}"),
                                        ),
                                    )
                                }
                            },
                            variant = FishButtonVariant.Blue,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NumberedItem(number: Int, text: String) {
    Row(
        modifier = Modifier.padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "$number.",
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            color = FishColors.Ink,
            textAlign = TextAlign.End,
            modifier = Modifier.padding(end = 6.dp),
        )
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = FishColors.Ink,
            modifier = Modifier.weight(1f),
        )
    }
}
