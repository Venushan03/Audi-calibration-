package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.LiveMicTelemetry
import com.example.audio.MediaPlayerState
import com.example.model.InstrumentFocusMode
import com.example.model.SpatialEngineMode
import com.example.model.VocalStudioConfig
import com.example.ui.components.ProFaderBar
import com.example.ui.components.ProRotaryKnob
import com.example.ui.components.StudioCard
import com.example.ui.components.TelemetryPill
import com.example.ui.components.VocalAutotuneStudioCard
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.viewmodel.ApexTuneViewModel
import com.example.viewmodel.DspWorkbenchState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun VocalStudioScreen(
    workbench: DspWorkbenchState,
    mediaState: MediaPlayerState,
    micTelemetry: LiveMicTelemetry,
    viewModel: ApexTuneViewModel
) {
    val vs = workbench.vocalStudio
    val liveVocalPitchHz = if (micTelemetry.isListening && micTelemetry.vocalPitchHz > 40f) {
        micTelemetry.vocalPitchHz
    } else {
        mediaState.simulatedVocalHz
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Singer Voice Clarity Adjustment
        item {
            StudioCard(accentColor = NeonCyan.copy(alpha = 0.5f)) {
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
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = NeonCyan)
                        Column {
                            Text("Singer Voice Clarity", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Isolates & sharpens lead vocal intelligibility above road & instrument layers",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TelemetryPill("CLARITY", "${vs.singerVoiceClarityPercent.toInt()}%", NeonCyan)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .padding(vertical = 10.dp, horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ProRotaryKnob(
                        label = "Voice Clarity",
                        value = vs.singerVoiceClarityPercent,
                        valueRange = 0f..100f,
                        formattedValue = "${vs.singerVoiceClarityPercent.toInt()}%",
                        onValueChange = { v -> viewModel.updateVocalStudio { it.copy(singerVoiceClarityPercent = v) } },
                        accentColor = NeonCyan,
                        defaultValue = 68f
                    )
                    ProRotaryKnob(
                        label = "Presence 3k",
                        value = vs.voicePresenceDb,
                        valueRange = -3f..8f,
                        formattedValue = "${if (vs.voicePresenceDb >= 0) "+" else ""}${"%.1f".format(vs.voicePresenceDb)} dB",
                        onValueChange = { v -> viewModel.updateVocalStudio { it.copy(voicePresenceDb = ((v * 10f).toInt()) / 10f) } },
                        accentColor = NeonLime,
                        defaultValue = 3.0f
                    )
                    ProRotaryKnob(
                        label = "Chest Warmth",
                        value = vs.voiceWarmthDb,
                        valueRange = -4f..6f,
                        formattedValue = "${if (vs.voiceWarmthDb >= 0) "+" else ""}${"%.1f".format(vs.voiceWarmthDb)} dB",
                        onValueChange = { v -> viewModel.updateVocalStudio { it.copy(voiceWarmthDb = ((v * 10f).toInt()) / 10f) } },
                        accentColor = NeonAmber,
                        defaultValue = 1.2f
                    )
                }

                ProFaderBar(
                    label = "Vocal Breath & Sibilance De-Ess",
                    valueText = "${vs.breathDeEssPercent.toInt()}%",
                    value = vs.breathDeEssPercent,
                    valueRange = 0f..100f,
                    onValueChange = { v -> viewModel.updateVocalStudio { it.copy(breathDeEssPercent = v) } },
                    accentColor = NeonViolet
                )
            }
        }

        // 2. Music Instrument Micro-Beats Clarity & Focus
        item {
            StudioCard(accentColor = NeonLime.copy(alpha = 0.45f)) {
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
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = NeonLime)
                        Column {
                            Text("Instrument & Micro-Beats Focus", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Crisp hi-hats, snare snap, strings & tight percussive transient separation",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TelemetryPill("BEATS", "${vs.microBeatsClarityPercent.toInt()}%", NeonLime)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InstrumentFocusMode.entries.forEach { mode ->
                        FilterChip(
                            selected = vs.instrumentFocusMode == mode,
                            onClick = { viewModel.updateVocalStudio { it.copy(instrumentFocusMode = mode) } },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonLime.copy(alpha = 0.22f),
                                selectedLabelColor = NeonLime
                            ),
                            modifier = Modifier.testTag("instrument_focus_${mode.name}")
                        )
                    }
                }

                ProFaderBar(
                    label = "Micro-Beats Clarity & Transient Snap",
                    valueText = "${vs.microBeatsClarityPercent.toInt()}%",
                    value = vs.microBeatsClarityPercent,
                    valueRange = 0f..100f,
                    onValueChange = { v -> viewModel.updateVocalStudio { it.copy(microBeatsClarityPercent = v) } },
                    accentColor = NeonLime
                )
                ProFaderBar(
                    label = "Instrument Layer Separation & Focus",
                    valueText = "${vs.instrumentFocusPercent.toInt()}%",
                    value = vs.instrumentFocusPercent,
                    valueRange = 0f..100f,
                    onValueChange = { v -> viewModel.updateVocalStudio { it.copy(instrumentFocusPercent = v) } },
                    accentColor = NeonCyan
                )
                ProFaderBar(
                    label = "Sub-Beat Kick Definition",
                    valueText = "${vs.subBeatPunchPercent.toInt()}%",
                    value = vs.subBeatPunchPercent,
                    valueRange = 0f..100f,
                    onValueChange = { v -> viewModel.updateVocalStudio { it.copy(subBeatPunchPercent = v) } },
                    accentColor = NeonMagenta
                )
            }
        }

        // 3. Music, Voice & Chorus Spatial Setting (Dolby Digital, Auro-3D, DTS:X Pro)
        item {
            StudioCard(accentColor = NeonMagenta.copy(alpha = 0.5f)) {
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
                        Icon(Icons.Rounded.SurroundSound, contentDescription = null, tint = NeonMagenta)
                        Column {
                            Text("3D Spatial Audio Engine", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${vs.spatialMode.label} (${vs.spatialMode.badge}) · ${vs.spatialMode.subtitle}",
                                style = MaterialTheme.typography.bodySmall,
                                color = NeonMagenta
                            )
                        }
                    }
                }

                // Spatial Mode Selector Chips (Dolby Digital, Auro-3D, DTS:X Pro, Cabin 3D, Pure Stereo)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SpatialEngineMode.entries.forEach { mode ->
                        FilterChip(
                            selected = vs.spatialMode == mode,
                            onClick = { viewModel.selectSpatialMode(mode) },
                            label = {
                                Text(
                                    "${mode.label} · ${mode.badge}",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonMagenta.copy(alpha = 0.22f),
                                selectedLabelColor = NeonMagenta
                            ),
                            modifier = Modifier.testTag("spatial_mode_${mode.name}")
                        )
                    }
                }

                // Animated 3D Spatial Soundstage Radar (Music + Voice + Chorus)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF060B15))
                        .border(1.dp, NeonMagenta.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                ) {
                    SpatialSoundstageCanvas(
                        config = vs,
                        isPlaying = mediaState.isPlaying || workbench.dspMasterEnabled
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("MUSIC ${vs.musicSpatialWidthPercent.toInt()}%", style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                        Text("VOICE LOCK ${vs.voiceSpatialLockPercent.toInt()}%", style = MaterialTheme.typography.labelSmall, color = NeonLime)
                        Text("CHORUS 3D ${vs.chorusSpatialSpreadPercent.toInt()}%", style = MaterialTheme.typography.labelSmall, color = NeonMagenta)
                    }
                }

                Spacer(Modifier.height(2.dp))

                ProFaderBar(
                    label = "Music Spatial Width",
                    valueText = "${vs.musicSpatialWidthPercent.toInt()}%",
                    value = vs.musicSpatialWidthPercent,
                    valueRange = 50f..160f,
                    onValueChange = { v -> viewModel.updateVocalStudio { it.copy(musicSpatialWidthPercent = v) } },
                    accentColor = NeonCyan
                )
                ProFaderBar(
                    label = "Lead Voice Center Lock & Height",
                    valueText = "${vs.voiceSpatialLockPercent.toInt()}%",
                    value = vs.voiceSpatialLockPercent,
                    valueRange = 0f..100f,
                    onValueChange = { v -> viewModel.updateVocalStudio { it.copy(voiceSpatialLockPercent = v) } },
                    accentColor = NeonLime
                )
                ProFaderBar(
                    label = "Chorus 3D Surround Halo",
                    valueText = "${vs.chorusSpatialSpreadPercent.toInt()}%",
                    value = vs.chorusSpatialSpreadPercent,
                    valueRange = 0f..100f,
                    onValueChange = { v -> viewModel.updateVocalStudio { it.copy(chorusSpatialSpreadPercent = v) } },
                    accentColor = NeonMagenta
                )
                ProFaderBar(
                    label = "Cabin 3D Immersion Depth",
                    valueText = "${vs.cabinImmersionDepthPercent.toInt()}%",
                    value = vs.cabinImmersionDepthPercent,
                    valueRange = 0f..100f,
                    onValueChange = { v -> viewModel.updateVocalStudio { it.copy(cabinImmersionDepthPercent = v) } },
                    accentColor = NeonViolet
                )
            }
        }

        // 4. Vocal Autotune Pro Tools Workstation
        item {
            VocalAutotuneStudioCard(
                config = workbench.vocalAutotune,
                livePitchHz = liveVocalPitchHz,
                onUpdateConfig = { viewModel.updateVocalAutotune(it) },
                onApplyPreset = { viewModel.applyVocalAutotunePreset(it) }
            )
        }
    }
}

@Composable
private fun SpatialSoundstageCanvas(
    config: VocalStudioConfig,
    isPlaying: Boolean
) {
    val infinite = rememberInfiniteTransition(label = "spatial_3d_radar")
    val orbitPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isPlaying) 5200 else 11000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spatial_orbit"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.7f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "spatial_pulse"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height * 0.46f
        val maxR = minOf(size.width, size.height) * 0.39f

        // 3D Immersion Depth Rings
        val depthScale = 0.65f + (config.cabinImmersionDepthPercent / 100f) * 0.35f
        listOf(1.0f, 0.72f, 0.44f).forEachIndexed { idx, factor ->
            drawCircle(
                color = NeonViolet.copy(alpha = 0.16f + idx * 0.06f),
                radius = maxR * factor * depthScale,
                center = Offset(cx, cy),
                style = Stroke(
                    width = 1.5f,
                    pathEffect = if (idx == 0) PathEffect.dashPathEffect(floatArrayOf(8f, 8f), orbitPhase * 20f) else null
                )
            )
        }

        // Music Spatial Field Ellipse
        val musicFactor = (config.musicSpatialWidthPercent / 160f).coerceIn(0.35f, 1.0f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    NeonCyan.copy(alpha = 0.22f * pulse),
                    NeonCyan.copy(alpha = 0.03f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = maxR * musicFactor * 1.1f
            ),
            radius = maxR * musicFactor * 1.1f,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = NeonCyan.copy(alpha = 0.65f),
            radius = maxR * musicFactor,
            center = Offset(cx, cy),
            style = Stroke(width = 2.5f)
        )

        // Orbiting 3D Chorus Surround Nodes (4 surround harmony voices)
        val chorusRadius = maxR * (0.45f + (config.chorusSpatialSpreadPercent / 100f) * 0.55f)
        val nodeCount = when (config.spatialMode) {
            SpatialEngineMode.STEREO_PURE -> 2
            SpatialEngineMode.AURO_3D, SpatialEngineMode.CONCERT_3D -> 6
            else -> 4
        }
        for (i in 0 until nodeCount) {
            val angle = orbitPhase + (i * (2f * PI / nodeCount)).toFloat()
            val nx = cx + cos(angle) * chorusRadius * 1.18f
            val ny = cy + sin(angle) * chorusRadius * 0.78f
            drawCircle(
                color = NeonMagenta.copy(alpha = 0.25f * pulse),
                radius = 15f,
                center = Offset(nx, ny)
            )
            drawCircle(
                color = NeonMagenta,
                radius = 6f,
                center = Offset(nx, ny)
            )
        }

        // Lead Singer Voice Anchor (Front/Center Lock & Height)
        val voiceY = cy - (config.voiceSpatialLockPercent / 100f) * (maxR * 0.28f)
        drawCircle(
            color = NeonLime.copy(alpha = 0.28f * pulse),
            radius = 22f * pulse,
            center = Offset(cx, voiceY)
        )
        drawCircle(
            color = NeonLime,
            radius = 9f,
            center = Offset(cx, voiceY)
        )
    }
}
