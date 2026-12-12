package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.DspMathEngine
import com.example.data.EngineSettings
import com.example.model.CalibrationPreset
import com.example.model.SaturationMode
import com.example.ui.auth.OptionalCloudSyncCard
import com.example.ui.components.HarmonicOvertoneCanvas
import com.example.ui.components.StudioCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.viewmodel.ApexTuneViewModel
import com.example.viewmodel.CloudUiState
import com.example.viewmodel.DspWorkbenchState

@Composable
fun MasteringVaultScreen(
    workbench: DspWorkbenchState,
    presetsState: CloudUiState<List<CalibrationPreset>>,
    engineSettings: EngineSettings,
    cacheUsedBytes: Long,
    measuredLatencyMs: Float,
    userEmail: String?,
    viewModel: ApexTuneViewModel,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onAuthSuccess: () -> Unit,
    onSignOut: () -> Unit
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("${workbench.activeGenre} Custom") }
    var vehicleInput by remember { mutableStateOf(workbench.vehicleName) }

    val harmonics = remember(workbench.saturation) {
        DspMathEngine.computeHarmonicProfile(workbench.saturation)
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Calibration Preset") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = presetNameInput,
                        onValueChange = { presetNameInput = it },
                        label = { Text("Preset Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = vehicleInput,
                        onValueChange = { vehicleInput = it },
                        label = { Text("Vehicle / Cabin Setup") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCurrentPreset(presetNameInput, vehicleInput)
                        showSaveDialog = false
                    },
                    modifier = Modifier.testTag("confirm_save_preset_button")
                ) {
                    Text(if (viewModel.isCloudSignedIn) "Save to Cloud" else "Save Locally")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }

    val genreProfiles = listOf(
        "SQ Competition",
        "Reference Flat",
        "EDM / Club Bass",
        "Jazz / Acoustic SQ",
        "Hip-Hop / 808",
        "Rock / Live Stage",
        "Vocal Studio"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. 4-Band Multi-Band Compressor
        item {
            StudioCard(accentColor = NeonCyan.copy(alpha = 0.4f)) {
                Text("4-Band Multi-Band Compressor", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Independent dynamics control per band to overcome cabin road noise",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                workbench.compressorBands.forEach { band ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("${band.name} (${band.rangeLabel})", style = MaterialTheme.typography.titleSmall, color = NeonCyan)
                                Text(
                                    "Thresh ${band.thresholdDb.toInt()}dB · ${"%.1f".format(band.ratio)}:1 · Atk ${band.attackMs.toInt()}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "-${"%.1f".format(band.gainReductionDb)}dB GR",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (band.gainReductionDb > 4f) NeonAmber else NeonLime
                                )
                                Spacer(Modifier.width(8.dp))
                                Switch(
                                    checked = !band.bypassed,
                                    onCheckedChange = { active ->
                                        viewModel.updateCompressorBand(band.index) { it.copy(bypassed = !active) }
                                    }
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { (band.gainReductionDb / 14f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = if (band.gainReductionDb > 6f) NeonMagenta else NeonAmber
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Threshold", style = MaterialTheme.typography.labelSmall)
                                Slider(
                                    value = band.thresholdDb,
                                    onValueChange = { v -> viewModel.updateCompressorBand(band.index) { it.copy(thresholdDb = v) } },
                                    valueRange = -36f..-2f
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Ratio", style = MaterialTheme.typography.labelSmall)
                                Slider(
                                    value = band.ratio,
                                    onValueChange = { v -> viewModel.updateCompressorBand(band.index) { it.copy(ratio = v) } },
                                    valueRange = 1.0f..12.0f
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Harmonic Saturation & True-Peak Limiter
        item {
            StudioCard(accentColor = NeonMagenta.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Harmonic Saturation & Exciter", style = MaterialTheme.typography.titleMedium)
                        Text(workbench.saturation.mode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = workbench.saturation.enabled,
                        onCheckedChange = { enabled -> viewModel.updateSaturation { it.copy(enabled = enabled) } }
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SaturationMode.entries.forEach { mode ->
                        FilterChip(
                            selected = workbench.saturation.mode == mode,
                            onClick = { viewModel.updateSaturation { it.copy(mode = mode) } },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonMagenta.copy(alpha = 0.22f),
                                selectedLabelColor = NeonMagenta
                            )
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(125.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                ) {
                    HarmonicOvertoneCanvas(harmonics = harmonics)
                }

                Column {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Text("Saturation Drive", style = MaterialTheme.typography.bodySmall)
                        Text("${workbench.saturation.drivePercent.toInt()}%", style = MaterialTheme.typography.labelMedium, color = NeonMagenta)
                    }
                    Slider(
                        value = workbench.saturation.drivePercent,
                        onValueChange = { v -> viewModel.updateSaturation { it.copy(drivePercent = v) } },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(thumbColor = NeonMagenta, activeTrackColor = NeonMagenta)
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Even Harmonics (${workbench.saturation.evenHarmonicMix.toInt()}%)", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = workbench.saturation.evenHarmonicMix,
                            onValueChange = { v -> viewModel.updateSaturation { it.copy(evenHarmonicMix = v) } },
                            valueRange = 0f..100f
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Odd Harmonics (${workbench.saturation.oddHarmonicMix.toInt()}%)", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = workbench.saturation.oddHarmonicMix,
                            onValueChange = { v -> viewModel.updateSaturation { it.copy(oddHarmonicMix = v) } },
                            valueRange = 0f..100f
                        )
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("True-Peak Limiter (${"%.1f".format(workbench.limiter.ceilingDb)} dBTP)", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = workbench.limiter.ceilingDb,
                            onValueChange = { v -> viewModel.updateLimiter { it.copy(ceilingDb = v) } },
                            valueRange = -3.0f..-0.1f
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text("M-S Stereo Width (${workbench.limiter.stereoWidthPercent.toInt()}%)", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = workbench.limiter.stereoWidthPercent,
                            onValueChange = { v -> viewModel.updateLimiter { it.copy(stereoWidthPercent = v) } },
                            valueRange = 75f..145f
                        )
                    }
                }
            }
        }

        // 3. Genre Profiles, Saved Cloud Presets & Export/Restore Backup
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Genre Profiles & Cloud Vault", style = MaterialTheme.typography.titleMedium)
                    Button(
                        onClick = { showSaveDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color(0xFF001C20)),
                        modifier = Modifier.testTag("save_preset_dialog_button")
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    genreProfiles.forEach { genre ->
                        FilterChip(
                            selected = workbench.activeGenre == genre,
                            onClick = { viewModel.applyGenreProfile(genre) },
                            label = { Text(genre, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonLime.copy(alpha = 0.2f),
                                selectedLabelColor = NeonLime
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportBackup,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_backup_button")
                    ) {
                        Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Backup JSON")
                    }
                    OutlinedButton(
                        onClick = onImportBackup,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("restore_backup_button")
                    ) {
                        Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore")
                    }
                }

                when (presetsState) {
                    is CloudUiState.Loading -> Text("Syncing cloud presets...", style = MaterialTheme.typography.bodySmall)
                    is CloudUiState.Error -> Text(presetsState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    is CloudUiState.Success -> {
                        if (presetsState.data.isEmpty()) {
                            Text(
                                "No saved presets yet. Tune EQ/Time Alignment and tap Save to store in cloud.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                presetsState.data.forEach { preset ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.background,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                            .clickable { viewModel.loadPreset(preset) }
                                            .padding(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(preset.name, style = MaterialTheme.typography.titleSmall, color = NeonCyan)
                                                Text(
                                                    "${preset.genre} · ${preset.vehicleName} · ${preset.speakerCount}ch",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(onClick = { viewModel.deletePreset(preset.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Preset", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Low-Latency Engine & 500 MB Cache Memory Manager
        item {
            val usedMb = cacheUsedBytes / (1024f * 1024f)
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = NeonViolet)
                        Text("Low-Latency Engine & Cache Memory", style = MaterialTheme.typography.titleMedium)
                    }
                    TelemetryPill("LATENCY", "${measuredLatencyMs}ms", NeonLime)
                }

                // Buffer Size Selection
                Text("DSP AUDIO BUFFER (LOW LATENCY)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(64, 128, 256, 512).forEach { frames ->
                        FilterChip(
                            selected = engineSettings.bufferSizeFrames == frames,
                            onClick = { viewModel.setBufferFrames(frames) },
                            label = { Text("${frames}f", style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }

                // Sample Rate Selection
                Text("MASTER SAMPLE RATE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(44100, 48000, 96000).forEach { sr ->
                        FilterChip(
                            selected = engineSettings.sampleRateHz == sr,
                            onClick = { viewModel.setSampleRate(sr) },
                            label = { Text("${sr / 1000f}kHz", style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }

                // 500 MB Sweep & Impulse Cache Manager
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Text("Impulse & Sweep Cache Quota", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${"%.2f".format(usedMb)} MB / ${engineSettings.cacheBudgetMb} MB",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonViolet
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (usedMb / engineSettings.cacheBudgetMb.coerceAtLeast(1)).coerceIn(0.01f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = NeonViolet
                    )
                    Slider(
                        value = engineSettings.cacheBudgetMb.toFloat(),
                        onValueChange = { viewModel.setCacheBudgetMb(it.toInt()) },
                        valueRange = 50f..500f,
                        steps = 8
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Dark Neon Studio Mode", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.width(10.dp))
                        Switch(
                            checked = engineSettings.darkTheme,
                            onCheckedChange = { viewModel.setDarkTheme(it) }
                        )
                    }
                    OutlinedButton(
                        onClick = { viewModel.clearCache() },
                        modifier = Modifier.testTag("clear_cache_button")
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear Cache")
                    }
                }

                OptionalCloudSyncCard(
                    isSignedIn = viewModel.isCloudSignedIn,
                    userEmail = userEmail,
                    onAuthSuccess = onAuthSuccess,
                    onSignOut = onSignOut
                )
            }
        }
    }
}
