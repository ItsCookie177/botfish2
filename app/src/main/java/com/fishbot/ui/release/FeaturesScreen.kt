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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.R
import com.fishbot.control.AutoFeatures

private data class FeatureSpec(
    val key: String,
    val label: String,
    val icon: Int,
    /** Fitur terkunci: selalu aktif, tile ditampilkan tapi tidak bisa diubah. */
    val locked: Boolean = false,
    val checked: (AutoFeatures, Boolean) -> Boolean,
)

private val Features = listOf(
    FeatureSpec("lempar", "Lempar", R.drawable.ic_lempar) { f, _ -> f.lempar },
    FeatureSpec("mini", "Minigame", R.drawable.ic_minigame) { f, _ -> f.minigame },
    FeatureSpec("tutup", "Tutup hasil", R.drawable.ic_tutup) { f, _ -> f.tutup },
    FeatureSpec("anti", "Anti-stuck", R.drawable.ic_stuck) { f, _ -> f.antiStuck },
    FeatureSpec("tas", "Tas penuh", R.drawable.ic_tas, locked = true) { f, _ -> f.bagPenuh },
    FeatureSpec("garis", "Garis debug", R.drawable.ic_garis) { f, _ -> f.garis },
    FeatureSpec("cap", "Capture", R.drawable.ic_capture) { _, capture -> capture },
)

@Composable
fun FeaturesScreen(
    vm: ReleaseViewModel,
    onToggleCapture: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val features by vm.features.collectAsState()
    val captureRunning by vm.captureRunning.collectAsState()
    val delay by vm.delayMs.collectAsState()
    val loaded by vm.loaded.collectAsState()
    val loadError by vm.loadError.collectAsState()

    Column(modifier = modifier.fillMaxSize()) {
        ScreenIn {
            Column(Modifier.fillMaxSize()) {
                ScreenHeader(
                    title = "Fitur",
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
                            .padding(top = 12.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FishCard {
                            Text(
                                text = "Fitur otomatis",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = FishColors.Text,
                            )
                            Spacer(Modifier.height(10.dp))
                            Features.chunked(3).forEach { row ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    row.forEach { spec ->
                                        val checked = if (spec.locked) true else {
                                            spec.checked(features, captureRunning)
                                        }
                                        FeatureTile(
                                            label = spec.label,
                                            icon = spec.icon,
                                            checked = checked,
                                            enabled = !spec.locked,
                                            onCheckedChange = { value ->
                                                if (spec.key == "cap") {
                                                    onToggleCapture()
                                                } else {
                                                    vm.setFeature(spec.key, value)
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    repeat(3 - row.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        FishCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Casting Duration",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = FishColors.Text,
                                    modifier = Modifier.weight(1f),
                                )
                                FishChip("$delay ms")
                            }
                            Spacer(Modifier.height(4.dp))
                            DelaySlider(
                                value = delay,
                                onValueChange = { vm.setDelay(it) },
                                onValueChangeFinished = { vm.persistDelay() },
                                min = 200,
                                max = 3_000,
                                step = 50,
                            )
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    "200",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FishColors.TextDim,
                                )
                                Text(
                                    "3000 ms",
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
}
