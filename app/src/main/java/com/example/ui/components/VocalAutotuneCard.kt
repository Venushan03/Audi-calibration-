package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MicExternalOn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.MusicalNote
import com.example.model.VocalAutotuneConfig
import com.example.model.VocalScale
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet

@Composable
fun VocalAutotuneStudioCard(
    config: VocalAutotuneConfig,
    livePitchHz: Float,
    onUpdateConfig: ((VocalAutotuneConfig) -> VocalAutotuneConfig) -> Unit,
    onApplyPreset: (String) -> Unit
) {
    val presets = listOf("Studio Natural", "Modern Pop", "Hard Trap (0ms)", "Warm Ballad")

    StudioCard(accentColor = NeonCyan.copy(alpha = 0.55f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.MicExternalOn, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(24.dp))
                Column {
                    Text("Vocal Autotune Pro Tools", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${config.keyNote.label} ${config.scale.label} · Retune ${config.retuneSpeedMs.toInt()}ms · Formant ${if (config.formantShiftSemitones >= 0) "+" else ""}${"%.1f".format(config.formantShiftSemitones)}st",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (config.enabled) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(
                checked = config.enabled,
                onCheckedChange = { on -> onUpdateConfig { it.copy(enabled = on) } },
                modifier = Modifier.testTag("vocal_autotune_enable_switch")
            )
        }

        // Pro Vocal Presets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { preset ->
                FilterChip(
                    selected = config.presetName == preset && config.enabled,
                    onClick = { onApplyPreset(preset) },
                    label = { Text(preset, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NeonCyan.copy(alpha = 0.22f),
                        selectedLabelColor = NeonCyan
                    )
                )
            }
        }

        // Real-Time Pitch Quantizer Scope
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.background)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
        ) {
            VocalPitchTrackerCanvas(
                incomingHz = livePitchHz,
                keyNote = config.keyNote,
                scale = config.scale,
                retuneSpeedMs = config.retuneSpeedMs,
                flexTunePercent = config.flexTunePercent,
                enabled = config.enabled
            )
        }

        // Musical Key Selector (C..B)
        Text("VOCAL KEY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MusicalNote.entries.forEach { note ->
                FilterChip(
                    selected = config.keyNote == note,
                    onClick = { onUpdateConfig { it.copy(keyNote = note) } },
                    label = { Text(note.label, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NeonLime.copy(alpha = 0.2f),
                        selectedLabelColor = NeonLime
                    )
                )
            }
        }

        // Musical Scale Selector
        Text("SCALE MODE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VocalScale.entries.forEach { scale ->
                FilterChip(
                    selected = config.scale == scale,
                    onClick = { onUpdateConfig { it.copy(scale = scale) } },
                    label = { Text(scale.label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NeonViolet.copy(alpha = 0.22f),
                        selectedLabelColor = NeonViolet
                    )
                )
            }
        }

        // 6 Pro Rotary Knobs (Retune, Humanize, Flex-Tune, Formant, De-Esser, Air)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.background)
                .padding(vertical = 10.dp, horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ProRotaryKnob(
                    label = "Retune Speed",
                    value = config.retuneSpeedMs,
                    valueRange = 0f..100f,
                    formattedValue = "${config.retuneSpeedMs.toInt()} ms",
                    onValueChange = { v -> onUpdateConfig { it.copy(retuneSpeedMs = v, presetName = "Custom") } },
                    accentColor = NeonCyan,
                    defaultValue = 22f
                )
                ProRotaryKnob(
                    label = "Humanize",
                    value = config.humanizePercent,
                    valueRange = 0f..100f,
                    formattedValue = "${config.humanizePercent.toInt()}%",
                    onValueChange = { v -> onUpdateConfig { it.copy(humanizePercent = v, presetName = "Custom") } },
                    accentColor = NeonLime,
                    defaultValue = 45f
                )
                ProRotaryKnob(
                    label = "Flex-Tune",
                    value = config.flexTunePercent,
                    valueRange = 0f..100f,
                    formattedValue = "${config.flexTunePercent.toInt()}%",
                    onValueChange = { v -> onUpdateConfig { it.copy(flexTunePercent = v, presetName = "Custom") } },
                    accentColor = NeonAmber,
                    defaultValue = 35f
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ProRotaryKnob(
                    label = "Formant",
                    value = config.formantShiftSemitones,
                    valueRange = -12f..12f,
                    formattedValue = "${if (config.formantShiftSemitones >= 0) "+" else ""}${"%.1f".format(config.formantShiftSemitones)}st",
                    onValueChange = { v -> onUpdateConfig { it.copy(formantShiftSemitones = ((v * 10f).toInt()) / 10f) } },
                    accentColor = NeonMagenta,
                    defaultValue = 0f
                )
                ProRotaryKnob(
                    label = "De-Esser",
                    value = config.deEsserDb,
                    valueRange = 0f..18f,
                    formattedValue = "-${"%.1f".format(config.deEsserDb)} dB",
                    onValueChange = { v -> onUpdateConfig { it.copy(deEsserDb = ((v * 10f).toInt()) / 10f) } },
                    accentColor = NeonViolet,
                    defaultValue = 6.5f
                )
                ProRotaryKnob(
                    label = "Vocal Air",
                    value = config.vocalAirGainDb,
                    valueRange = -6f..8f,
                    formattedValue = "${if (config.vocalAirGainDb >= 0) "+" else ""}${"%.1f".format(config.vocalAirGainDb)} dB",
                    onValueChange = { v -> onUpdateConfig { it.copy(vocalAirGainDb = ((v * 10f).toInt()) / 10f) } },
                    accentColor = NeonCyan,
                    defaultValue = 2.5f
                )
            }
        }
    }
}
