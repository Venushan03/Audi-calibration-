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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.model.CrossoverSlope
import com.example.model.FilterType
import com.example.model.RewPlotMode
import com.example.ui.components.RewSpectrumCanvas
import com.example.ui.components.StudioCard
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NeonMagenta
import com.example.viewmodel.ApexTuneViewModel
import com.example.viewmodel.DspWorkbenchState

@Composable
fun EqualizerScreen(
    workbench: DspWorkbenchState,
    viewModel: ApexTuneViewModel
) {
    val activeChannel = workbench.channels.first { it.channel == workbench.selectedChannel }
    var focusedBandIndex by remember { mutableIntStateOf(2) }
    val focusedBand = activeChannel.eqBands.getOrElse(focusedBandIndex) { activeChannel.eqBands.first() }

    val eqTransferDb = remember(activeChannel) {
        DspMathEngine.computeChannelTransferDb(activeChannel, workbench.measurement.freqsHz)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Per-Speaker Selector Strip
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Per-Speaker Parametric EQ", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Separate calibration for ${activeChannel.channel.displayName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${if (workbench.masterGainDb >= 0) "+" else ""}${"%.1f".format(workbench.masterGainDb)} dB",
                        style = MaterialTheme.typography.labelLarge,
                        color = NeonCyan
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    workbench.channels.forEach { ch ->
                        val isSelected = ch.channel == workbench.selectedChannel
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.selectChannel(ch.channel) },
                            label = {
                                Text(
                                    text = "${ch.channel.shortLabel}${if (!ch.detected) " (Off)" else ""}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonCyan.copy(alpha = 0.22f),
                                selectedLabelColor = NeonCyan
                            ),
                            modifier = Modifier.testTag("eq_speaker_chip_${ch.channel.shortLabel.lowercase()}")
                        )
                    }
                }

                // Live Biquad Transfer + Target Curve Graph
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                ) {
                    RewSpectrumCanvas(
                        freqsHz = workbench.measurement.freqsHz,
                        measuredDb = workbench.measurement.measuredDb,
                        targetDb = workbench.measurement.targetDb,
                        eqTransferDb = eqTransferDb,
                        phaseDeg = workbench.measurement.phaseDeg,
                        rt60Ms = workbench.measurement.rt60DecayMs,
                        impulseSamples = workbench.measurement.impulseResponse,
                        plotMode = RewPlotMode.FREQ_RESPONSE
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.generateAutoEqCurve() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonLime,
                            contentColor = Color(0xFF062100)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("eq_auto_curve_button")
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Auto-EQ", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { viewModel.resetSelectedChannelEq() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("eq_reset_flat_button")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Flat Reset")
                    }
                }
            }
        }

        // 2. 10-Band Parametric Fader Bank + Selected Band Fine Q & Filter Controls
        item {
            StudioCard {
                Text("10-Band Parametric Bank (${activeChannel.channel.shortLabel})", style = MaterialTheme.typography.titleMedium)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeChannel.eqBands.forEach { band ->
                        val isFocused = band.index == focusedBandIndex
                        val freqLabel = if (band.freqHz >= 1000f) "${(band.freqHz / 1000f).toInt()}k" else "${band.freqHz.toInt()}"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isFocused) NeonCyan.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
                            modifier = Modifier
                                .width(66.dp)
                                .border(
                                    1.dp,
                                    if (isFocused) NeonCyan else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { focusedBandIndex = band.index }
                                .padding(vertical = 8.dp, horizontal = 6.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(freqLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = "${if (band.gainDb >= 0) "+" else ""}${"%.1f".format(band.gainDb)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = when {
                                        !band.enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                                        band.gainDb > 0.2f -> NeonLime
                                        band.gainDb < -0.2f -> NeonMagenta
                                        else -> NeonCyan
                                    }
                                )
                                Text("Q${"%.1f".format(band.qFactor)}", style = MaterialTheme.typography.labelSmall, color = NeonAmber)
                            }
                        }
                    }
                }

                // Fine control panel for focused EQ band
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Band ${focusedBand.index + 1} · ${focusedBand.freqHz.toInt()} Hz",
                            style = MaterialTheme.typography.titleSmall,
                            color = NeonCyan
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Enable", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.width(6.dp))
                            Switch(
                                checked = focusedBand.enabled,
                                onCheckedChange = { viewModel.toggleBandEnabled(focusedBand.index) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Gain", style = MaterialTheme.typography.bodySmall)
                        Text("${if (focusedBand.gainDb >= 0) "+" else ""}${"%.1f".format(focusedBand.gainDb)} dB", style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = focusedBand.gainDb,
                        onValueChange = { viewModel.updateBandGain(focusedBand.index, it) },
                        valueRange = -12f..12f,
                        colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonCyan),
                        modifier = Modifier.testTag("eq_band_gain_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Q Bandwidth", style = MaterialTheme.typography.bodySmall)
                        Text("Q = ${"%.1f".format(focusedBand.qFactor)}", style = MaterialTheme.typography.labelMedium, color = NeonAmber)
                    }
                    Slider(
                        value = focusedBand.qFactor,
                        onValueChange = { viewModel.updateBandQ(focusedBand.index, it) },
                        valueRange = 0.5f..8.0f,
                        colors = SliderDefaults.colors(thumbColor = NeonAmber, activeTrackColor = NeonAmber)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterType.entries.forEach { ft ->
                            FilterChip(
                                selected = focusedBand.filterType == ft,
                                onClick = { viewModel.updateBandFilterType(focusedBand.index, ft) },
                                label = { Text(ft.label, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                }
            }
        }

        // 3. Per-Speaker Crossover, Phase & Trim Controls
        item {
            StudioCard {
                Text("Crossover, Phase & Trim · ${activeChannel.channel.displayName}", style = MaterialTheme.typography.titleMedium)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeChannel.phaseInverted,
                        onClick = { viewModel.updateChannelControls(phaseInverted = !activeChannel.phaseInverted) },
                        label = { Text(if (activeChannel.phaseInverted) "Phase 180°" else "Phase 0°") },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonMagenta.copy(alpha = 0.2f),
                            selectedLabelColor = NeonMagenta
                        )
                    )
                    FilterChip(
                        selected = activeChannel.solo,
                        onClick = { viewModel.updateChannelControls(solo = !activeChannel.solo) },
                        label = { Text("Solo") },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonLime.copy(alpha = 0.2f),
                            selectedLabelColor = NeonLime
                        )
                    )
                    FilterChip(
                        selected = activeChannel.muted,
                        onClick = { viewModel.updateChannelControls(muted = !activeChannel.muted) },
                        label = { Text("Mute") },
                        modifier = Modifier.weight(1f)
                    )
                }

                Column {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Text("Channel Trim Gain", style = MaterialTheme.typography.bodySmall)
                        Text("${"%.1f".format(activeChannel.gainDb)} dB", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                    }
                    Slider(
                        value = activeChannel.gainDb,
                        onValueChange = { viewModel.updateChannelControls(gainDb = ((it * 10f).toInt()) / 10f) },
                        valueRange = -18f..12f
                    )
                }

                Column {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Text("High-Pass Crossover (HPF)", style = MaterialTheme.typography.bodySmall)
                        Text("${activeChannel.hpfHz.toInt()} Hz", style = MaterialTheme.typography.labelMedium, color = NeonLime)
                    }
                    Slider(
                        value = activeChannel.hpfHz,
                        onValueChange = { viewModel.updateChannelControls(hpfHz = it) },
                        valueRange = 20f..500f
                    )
                }

                Column {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Text("Low-Pass Crossover (LPF)", style = MaterialTheme.typography.bodySmall)
                        Text(
                            if (activeChannel.lpfHz >= 19500f) "Bypass (20kHz)" else "${activeChannel.lpfHz.toInt()} Hz",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonMagenta
                        )
                    }
                    Slider(
                        value = activeChannel.lpfHz,
                        onValueChange = { viewModel.updateChannelControls(lpfHz = it) },
                        valueRange = 45f..20000f
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CrossoverSlope.entries.forEach { slope ->
                        FilterChip(
                            selected = activeChannel.slope == slope,
                            onClick = { viewModel.updateChannelControls(slope = slope) },
                            label = { Text(slope.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Column {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Text("Master Preamp Output Gain", style = MaterialTheme.typography.bodySmall)
                        Text("${"%.1f".format(workbench.masterGainDb)} dB", style = MaterialTheme.typography.labelMedium, color = NeonAmber)
                    }
                    Slider(
                        value = workbench.masterGainDb,
                        onValueChange = { viewModel.updateMasterGain(it) },
                        valueRange = -12f..6f
                    )
                }
            }
        }
    }
}
