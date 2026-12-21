package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.MediaPlayerState
import com.example.audio.StudioMasterTelemetry
import com.example.model.MasterTonePreset
import com.example.ui.components.BassBoosterPulseBackdrop
import com.example.ui.components.MasterToneBarRow
import com.example.ui.components.MasterToneCurveCanvas
import com.example.ui.components.ProRotaryKnob
import com.example.ui.components.StudioCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.viewmodel.ApexTuneViewModel
import com.example.viewmodel.DspWorkbenchState

@Composable
fun MasterBassToneScreen(
    workbench: DspWorkbenchState,
    mediaState: MediaPlayerState,
    studioTelemetry: StudioMasterTelemetry,
    viewModel: ApexTuneViewModel
) {
    val cfg = workbench.masterBassTone
    val isPlaying = mediaState.isPlaying || mediaState.isExternalAudioActive
    val liveEnergy = if (isPlaying) {
        ((studioTelemetry.leftLevel + studioTelemetry.rightLevel) * 0.55f).coerceIn(0.2f, 1f)
    } else 0.28f

    val infiniteTransition = rememberInfiniteTransition(label = "master_bass_tone_anim")
    val animPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isPlaying) 2100 else 4600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mbt_phase"
    )

    val boosterGainDb = if (cfg.masterEnabled && cfg.bassBoosterEnabled) {
        (cfg.bassBoosterGainPercent / 100f) * 9.0f
    } else 0f
    val excursionLoad = (
        ((if (cfg.subBassEnabled) cfg.subBassDb.coerceAtLeast(0f) else 0f) +
            (if (cfg.deepBassEnabled) cfg.deepBassDb.coerceAtLeast(0f) else 0f) +
            boosterGainDb) / 26f
        ).coerceIn(0f, 1f)
    val animExcursion by animateFloatAsState(
        targetValue = if (cfg.masterEnabled) excursionLoad else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "sub_excursion"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Master Console Header + Animated Response Curve + One-Tap Presets
        item {
            StudioCard(accentColor = if (cfg.masterEnabled) NeonCyan.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Master Bass & Tone",
                            tint = if (cfg.masterEnabled) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column {
                            Text("Master Bass & Tone Console", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Live animated bass engine, booster knob & tone shaper",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = cfg.masterEnabled,
                        onCheckedChange = { viewModel.toggleMasterBassTonePower(it) },
                        modifier = Modifier.testTag("mbt_master_switch")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryPill("SUB", if (cfg.subBassEnabled) "${"%+.1f".format(cfg.subBassDb)}dB" else "OFF", NeonMagenta)
                    TelemetryPill("BOOST", if (cfg.bassBoosterEnabled) "+${"%.1f".format(boosterGainDb)}dB" else "OFF", NeonAmber)
                    TelemetryPill("VOCAL", if (cfg.vocalEnabled) "${"%+.1f".format(cfg.vocalDb)}dB" else "OFF", NeonLime)
                    TelemetryPill("GUARD", if (cfg.softClipGuardEnabled) "SAFE" else "RAW", NeonCyan)
                }

                MasterToneCurveCanvas(
                    config = cfg,
                    phase = animPhase,
                    liveEnergy = liveEnergy
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "QUICK SOUND PROFILES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { viewModel.resetMasterBassToneFlat() },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("mbt_reset_flat_button")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Flat", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MasterTonePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = cfg.activePreset == preset,
                            onClick = { viewModel.applyMasterTonePreset(preset) },
                            label = { Text(preset.label, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("mbt_preset_${preset.name}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonCyan.copy(alpha = 0.22f),
                                selectedLabelColor = NeonCyan
                            )
                        )
                    }
                }
            }
        }

        // Section (1): Bass Engine — 4 Individual ON/OFF Bars
        item {
            StudioCard(accentColor = NeonMagenta.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Speaker, contentDescription = null, tint = NeonMagenta)
                    Column {
                        Text("1. Bass Engine (4-Layer Control)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Independent boost/cut bars with ON/OFF bypass per bass band",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                MasterToneBarRow(
                    title = "Bass",
                    freqBadge = "80Hz",
                    subtitle = "Full warm mid-low bass weight & musical body",
                    valueDb = cfg.bassDb,
                    enabled = cfg.bassEnabled,
                    masterEnabled = cfg.masterEnabled,
                    accentColor = NeonMagenta,
                    phase = animPhase,
                    liveEnergy = liveEnergy,
                    switchTestTag = "mbt_bass_switch",
                    onToggle = { on -> viewModel.updateMasterBassTone { it.copy(bassEnabled = on) } },
                    onValueChange = { v -> viewModel.updateMasterBassTone { it.copy(bassDb = v) } }
                )

                MasterToneBarRow(
                    title = "Subwoofer Bass",
                    freqBadge = "48Hz",
                    subtitle = "Heavy car cabin subwoofer rumble & LFE impact",
                    valueDb = cfg.subBassDb,
                    enabled = cfg.subBassEnabled,
                    masterEnabled = cfg.masterEnabled,
                    accentColor = NeonAmber,
                    phase = animPhase + 0.18f,
                    liveEnergy = liveEnergy,
                    switchTestTag = "mbt_sub_switch",
                    onToggle = { on -> viewModel.updateMasterBassTone { it.copy(subBassEnabled = on) } },
                    onValueChange = { v -> viewModel.updateMasterBassTone { it.copy(subBassDb = v) } }
                )

                MasterToneBarRow(
                    title = "Punch Bass",
                    freqBadge = "140Hz",
                    subtitle = "Tight chest-kick attack for drums & bass guitar",
                    valueDb = cfg.punchBassDb,
                    enabled = cfg.punchBassEnabled,
                    masterEnabled = cfg.masterEnabled,
                    accentColor = NeonLime,
                    phase = animPhase + 0.34f,
                    liveEnergy = liveEnergy,
                    switchTestTag = "mbt_punch_switch",
                    onToggle = { on -> viewModel.updateMasterBassTone { it.copy(punchBassEnabled = on) } },
                    onValueChange = { v -> viewModel.updateMasterBassTone { it.copy(punchBassDb = v) } }
                )

                MasterToneBarRow(
                    title = "Deep Bass",
                    freqBadge = "30Hz",
                    subtitle = "Ultra-low seismic sub-bass extension & feel",
                    valueDb = cfg.deepBassDb,
                    enabled = cfg.deepBassEnabled,
                    masterEnabled = cfg.masterEnabled,
                    accentColor = NeonViolet,
                    phase = animPhase + 0.52f,
                    liveEnergy = liveEnergy,
                    switchTestTag = "mbt_deep_switch",
                    onToggle = { on -> viewModel.updateMasterBassTone { it.copy(deepBassEnabled = on) } },
                    onValueChange = { v -> viewModel.updateMasterBassTone { it.copy(deepBassDb = v) } }
                )
            }
        }

        // Section (2): Bass Volume Gain Booster Controller — Rotary Knob + Shockwave Animation
        item {
            StudioCard(accentColor = NeonAmber.copy(alpha = 0.55f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("2. Bass Volume Gain Booster", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Rotate the analog knob to drive subwoofer volume gain",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = cfg.bassBoosterEnabled,
                        onCheckedChange = { on -> viewModel.updateMasterBassTone { it.copy(bassBoosterEnabled = on) } },
                        modifier = Modifier.testTag("mbt_booster_switch")
                    )
                }

                BassBoosterPulseBackdrop(
                    enabled = cfg.masterEnabled && cfg.bassBoosterEnabled,
                    boostPercent = cfg.bassBoosterGainPercent,
                    phase = animPhase,
                    liveEnergy = liveEnergy
                ) {
                    ProRotaryKnob(
                        label = "BASS GAIN BOOST",
                        value = cfg.bassBoosterGainPercent,
                        valueRange = 0f..100f,
                        formattedValue = "+${"%.1f".format(boosterGainDb)} dB (${cfg.bassBoosterGainPercent.toInt()}%)",
                        onValueChange = { v ->
                            viewModel.updateMasterBassTone {
                                it.copy(bassBoosterEnabled = true, bassBoosterGainPercent = v)
                            }
                        },
                        accentColor = if (cfg.bassBoosterGainPercent > 75f) NeonMagenta else NeonAmber,
                        knobSize = 136.dp,
                        defaultValue = 40f,
                        modifier = Modifier.testTag("mbt_booster_knob")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(25f to "+25%", 50f to "+50%", 75f to "+75%", 100f to "MAX").forEach { (pct, lbl) ->
                        FilterChip(
                            selected = cfg.bassBoosterEnabled && kotlin.math.abs(cfg.bassBoosterGainPercent - pct) < 3f,
                            onClick = {
                                viewModel.updateMasterBassTone {
                                    it.copy(bassBoosterEnabled = true, bassBoosterGainPercent = pct)
                                }
                            },
                            label = { Text(lbl, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mbt_boost_chip_${pct.toInt()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonAmber.copy(alpha = 0.24f),
                                selectedLabelColor = NeonAmber
                            )
                        )
                    }
                }

                // Sub Excursion Meter & Soft-Clip Protector
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("SUBWOOFER EXCURSION LOAD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = when {
                                excursionLoad > 0.80f -> "HIGH DRIVE"
                                excursionLoad > 0.50f -> "PUNCHY OPTIMAL"
                                else -> "SAFE HEADROOM"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                excursionLoad > 0.80f -> NeonMagenta
                                excursionLoad > 0.50f -> NeonAmber
                                else -> NeonLime
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { animExcursion },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = when {
                            excursionLoad > 0.80f -> NeonMagenta
                            excursionLoad > 0.50f -> NeonAmber
                            else -> NeonLime
                        }
                    )
                }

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
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                        Column {
                            Text("Soft-Clip Bass Protector", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Prevents speaker distortion when pushing high bass gain",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = cfg.softClipGuardEnabled,
                        onCheckedChange = { on -> viewModel.updateMasterBassTone { it.copy(softClipGuardEnabled = on) } },
                        modifier = Modifier.testTag("mbt_soft_clip_switch")
                    )
                }
            }
        }

        // Section (3): Tone & Clarity Shaper — Treble, Mid, Vocal (Individual ON/OFF)
        item {
            StudioCard(accentColor = NeonCyan.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = NeonCyan)
                    Column {
                        Text("3. Treble, Mid & Vocal Shaper", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Fine-tune high sparkle, instrument body & singer presence",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                MasterToneBarRow(
                    title = "Treble",
                    freqBadge = "10kHz",
                    subtitle = "Crisp hi-hats, shimmer, air & sparkling detail",
                    valueDb = cfg.trebleDb,
                    enabled = cfg.trebleEnabled,
                    masterEnabled = cfg.masterEnabled,
                    accentColor = NeonCyan,
                    phase = animPhase + 0.12f,
                    liveEnergy = liveEnergy,
                    switchTestTag = "mbt_treble_switch",
                    onToggle = { on -> viewModel.updateMasterBassTone { it.copy(trebleEnabled = on) } },
                    onValueChange = { v -> viewModel.updateMasterBassTone { it.copy(trebleDb = v) } }
                )

                MasterToneBarRow(
                    title = "Mid",
                    freqBadge = "800Hz",
                    subtitle = "Guitars, keys, snare body & core musical balance",
                    valueDb = cfg.midDb,
                    enabled = cfg.midEnabled,
                    masterEnabled = cfg.masterEnabled,
                    accentColor = NeonLime,
                    phase = animPhase + 0.40f,
                    liveEnergy = liveEnergy,
                    switchTestTag = "mbt_mid_switch",
                    onToggle = { on -> viewModel.updateMasterBassTone { it.copy(midEnabled = on) } },
                    onValueChange = { v -> viewModel.updateMasterBassTone { it.copy(midDb = v) } }
                )

                MasterToneBarRow(
                    title = "Vocal",
                    freqBadge = "2.8kHz",
                    subtitle = "Forward singer clarity, speech & lead lyric focus",
                    valueDb = cfg.vocalDb,
                    enabled = cfg.vocalEnabled,
                    masterEnabled = cfg.masterEnabled,
                    accentColor = NeonViolet,
                    phase = animPhase + 0.68f,
                    liveEnergy = liveEnergy,
                    switchTestTag = "mbt_vocal_switch",
                    onToggle = { on -> viewModel.updateMasterBassTone { it.copy(vocalEnabled = on) } },
                    onValueChange = { v -> viewModel.updateMasterBassTone { it.copy(vocalDb = v) } }
                )
            }
        }
    }
}
