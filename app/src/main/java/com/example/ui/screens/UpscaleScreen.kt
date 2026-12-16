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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.MediaPlayerState
import com.example.model.AudioUpscaleConfig
import com.example.model.OversamplingFilterMode
import com.example.model.UpscaleFormat
import com.example.ui.components.ProFaderBar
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun UpscaleScreen(
    workbench: DspWorkbenchState,
    mediaState: MediaPlayerState,
    activeSampleRateHz: Int,
    activeBitDepth: Int,
    viewModel: ApexTuneViewModel
) {
    val up = workbench.upscale
    val isActivelyUpscaling = up.enabled && workbench.dspMasterEnabled
    val isLiveSongMoving = isActivelyUpscaling && mediaState.isPlaying

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Master Hi-Res Upscale ON/OFF Switch + Active Stream Header
        item {
            val accent = if (isActivelyUpscaling) NeonCyan else NeonAmber
            StudioCard(accentColor = accent.copy(alpha = 0.55f)) {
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
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.16f))
                                .border(1.5.dp, accent, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HighQuality,
                                contentDescription = "Hi-Res Upscaler",
                                tint = accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (up.enabled) "Hi-Res Song Upscale: ON" else "Hi-Res Song Upscale: OFF",
                                style = MaterialTheme.typography.titleMedium,
                                color = accent,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isActivelyUpscaling)
                                    "Live output -> ${up.targetFormat.label} (${up.targetFormat.bitrateLabel})"
                                else
                                    "Turn ON to upscale live playing song to FLAC / WAV studio master",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = up.enabled,
                        onCheckedChange = { viewModel.setUpscaleEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF002228),
                            checkedTrackColor = NeonCyan,
                            uncheckedThumbColor = NeonAmber,
                            uncheckedTrackColor = MaterialTheme.colorScheme.background
                        ),
                        modifier = Modifier.testTag("upscale_master_switch")
                    )
                }

                // Live Track Status + Quick Play/Pause Button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mediaState.trackTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (mediaState.isPlaying) NeonLime else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isLiveSongMoving)
                                "Upscaling live @ ${activeSampleRateHz / 1000}kHz ${activeBitDepth}-bit Float PCM"
                            else if (mediaState.isPlaying)
                                "Playing native ${activeSampleRateHz / 1000}kHz stream"
                            else
                                "Tap Play to audition live Hi-Res upscale",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = { viewModel.toggleMediaPlayPause() },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("upscale_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (mediaState.isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (mediaState.isPlaying) "Pause" else "Play", maxLines = 1, softWrap = false)
                    }
                }

                // Telemetry Pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryPill("TARGET", up.targetFormat.shortBadge, if (isActivelyUpscaling) NeonCyan else NeonAmber)
                    TelemetryPill("OUT PCM", "${activeSampleRateHz / 1000}kHz/${activeBitDepth}b", NeonLime)
                    TelemetryPill("SNR", if (isActivelyUpscaling) "144 dB" else "96 dB", NeonMagenta)
                }
            }
        }

        // 2. Live Moving Hi-Res Upscaling Pipeline Animation
        item {
            StudioCard(accentColor = NeonViolet.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Real-Time Upsampling & Harmonic Engine", style = MaterialTheme.typography.titleMedium)
                    TelemetryPill(
                        label = "STATE",
                        value = when {
                            isLiveSongMoving -> "UPSCALING"
                            isActivelyUpscaling -> "READY"
                            else -> "OFF"
                        },
                        accent = if (isLiveSongMoving) NeonLime else if (isActivelyUpscaling) NeonCyan else NeonAmber
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(215.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF050A14))
                        .border(1.dp, if (isActivelyUpscaling) NeonCyan.copy(alpha = 0.45f) else Color(0xFF1E2B44), RoundedCornerShape(14.dp))
                ) {
                    UpscalePipelineCanvas(
                        config = up,
                        bars = mediaState.visualizerBars,
                        isPlaying = mediaState.isPlaying,
                        isActiveUpscale = isActivelyUpscaling
                    )
                }
            }
        }

        // 3. FLAC / WAV Output Quality Target Cards & Oversampling Filter
        item {
            StudioCard {
                Text("Hi-Res Output Quality (FLAC / WAV)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Select uncompressed WAV or lossless FLAC master oversampling target",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    UpscaleFormat.entries.chunked(2).forEach { rowFormats ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowFormats.forEach { format ->
                                val selected = up.targetFormat == format
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) NeonCyan.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) NeonCyan else MaterialTheme.colorScheme.outline
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { viewModel.selectUpscaleFormat(format) }
                                        .testTag("upscale_format_${format.name}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = format.shortBadge,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) NeonCyan else NeonLime,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = format.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = format.bitrateLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text("OVERSAMPLING DIGITAL FILTER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OversamplingFilterMode.entries.forEach { filter ->
                        FilterChip(
                            selected = up.filterMode == filter,
                            onClick = { viewModel.updateUpscaleConfig { it.copy(filterMode = filter) } },
                            label = { Text(filter.label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonViolet.copy(alpha = 0.22f),
                                selectedLabelColor = NeonViolet
                            ),
                            modifier = Modifier.testTag("upscale_filter_${filter.name}")
                        )
                    }
                }
                Text(
                    text = up.filterMode.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = NeonViolet
                )
            }
        }

        // 4. Harmonic Reconstruction & Bit-Depth Expansion Knobs + Sliders
        item {
            StudioCard(accentColor = NeonCyan.copy(alpha = 0.4f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = NeonCyan)
                    Text("Studio Master Precision Controls", style = MaterialTheme.typography.titleMedium)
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
                        label = "HF Air Restore",
                        value = up.hfRestorePercent,
                        valueRange = 0f..100f,
                        formattedValue = "${up.hfRestorePercent.toInt()}%",
                        onValueChange = { v -> viewModel.updateUpscaleConfig { it.copy(hfRestorePercent = v) } },
                        accentColor = NeonCyan,
                        defaultValue = 78f
                    )
                    ProRotaryKnob(
                        label = "Bit Expand",
                        value = up.bitDepthExpandPercent,
                        valueRange = 0f..100f,
                        formattedValue = "${up.bitDepthExpandPercent.toInt()}%",
                        onValueChange = { v -> viewModel.updateUpscaleConfig { it.copy(bitDepthExpandPercent = v) } },
                        accentColor = NeonLime,
                        defaultValue = 84f
                    )
                    ProRotaryKnob(
                        label = "Micro Detail",
                        value = up.microDetailPercent,
                        valueRange = 0f..100f,
                        formattedValue = "${up.microDetailPercent.toInt()}%",
                        onValueChange = { v -> viewModel.updateUpscaleConfig { it.copy(microDetailPercent = v) } },
                        accentColor = NeonMagenta,
                        defaultValue = 74f
                    )
                }

                ProFaderBar(
                    label = "Linear Phase Coherence",
                    valueText = "${up.phaseCoherencePercent.toInt()}%",
                    value = up.phaseCoherencePercent,
                    valueRange = 0f..100f,
                    onValueChange = { v -> viewModel.updateUpscaleConfig { it.copy(phaseCoherencePercent = v) } },
                    accentColor = NeonViolet
                )
                ProFaderBar(
                    label = "Hi-Res Output Headroom Trim",
                    valueText = "${if (up.outputGainHeadroomDb >= 0) "+" else ""}${"%.1f".format(up.outputGainHeadroomDb)} dB",
                    value = up.outputGainHeadroomDb,
                    valueRange = -3.0f..3.0f,
                    onValueChange = { v -> viewModel.updateUpscaleConfig { it.copy(outputGainHeadroomDb = ((v * 10f).toInt()) / 10f) } },
                    accentColor = NeonAmber
                )
            }
        }
    }
}

@Composable
private fun UpscalePipelineCanvas(
    config: AudioUpscaleConfig,
    bars: List<Float>,
    isPlaying: Boolean,
    isActiveUpscale: Boolean
) {
    val infinite = rememberInfiniteTransition(label = "upscale_pipeline")
    val waveShift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isActiveUpscale && isPlaying) 1900 else if (isActiveUpscale) 3400 else 6500,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "upscale_wave_shift"
    )
    val rotorAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isActiveUpscale && isPlaying) 2800 else 7200,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "upscale_rotor"
    )
    val particleProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActiveUpscale) 2200 else 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "upscale_particles"
    )
    val energyScale by animateFloatAsState(
        targetValue = when {
            isActiveUpscale && isPlaying -> 1.0f
            isActiveUpscale -> 0.68f
            else -> 0.25f
        },
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "upscale_energy"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.44f

        // Background telemetry grid
        for (i in 1..4) {
            val y = (h / 5f) * i
            drawLine(Color(0xFF152238), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }

        // Bottom Extended Spectrum Air Bars (showing 20Hz - 48kHz+ reconstruction)
        val count = bars.size.coerceAtLeast(1)
        val barWidth = w / (count * 1.35f)
        val gap = (w - barWidth * count) / (count + 1)
        bars.forEachIndexed { idx, level ->
            val boost = if (isActiveUpscale && idx >= 15) 1.35f else 1.0f
            val animHeight = (level * boost * energyScale * h * 0.26f).coerceIn(4f, h * 0.30f)
            val x = gap + idx * (barWidth + gap)
            val color = when {
                !isActiveUpscale -> NeonAmber.copy(alpha = 0.35f)
                idx >= 17 -> NeonMagenta
                idx >= 9 -> NeonCyan
                else -> NeonLime
            }
            drawRoundRect(
                color = color.copy(alpha = 0.65f),
                topLeft = Offset(x, h - animHeight - 6f),
                size = Size(barWidth, animHeight),
                cornerRadius = CornerRadius(3f, 3f)
            )
        }

        // Left Input Waveform (Stepped 16-bit Source)
        val srcPath = Path()
        val steps = 28
        val srcYCenter = cy + h * 0.14f
        for (i in 0..steps) {
            val x = (i.toFloat() / steps) * (w * 0.40f)
            val quantized = ((sin(waveShift + i * 0.55) * 4.0).toInt() / 4.0).toFloat()
            val y = srcYCenter + quantized * h * 0.11f * energyScale
            if (i == 0) srcPath.moveTo(x, y) else srcPath.lineTo(x, y)
        }
        drawPath(
            path = srcPath,
            color = NeonAmber.copy(alpha = if (isActiveUpscale) 0.72f else 0.45f),
            style = Stroke(width = 2.4f)
        )

        // Central Sinc-128 / 32-Bit Floating Point Upscale Rotor Core
        val coreRadius = minOf(w, h) * 0.17f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    (if (isActiveUpscale) NeonCyan else NeonAmber).copy(alpha = 0.28f * energyScale),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = coreRadius * 1.9f
            ),
            radius = coreRadius * 1.9f,
            center = Offset(cx, cy)
        )
        rotate(degrees = rotorAngle, pivot = Offset(cx, cy)) {
            drawArc(
                color = if (isActiveUpscale) NeonCyan else NeonAmber.copy(alpha = 0.5f),
                startAngle = 0f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(cx - coreRadius, cy - coreRadius),
                size = Size(coreRadius * 2f, coreRadius * 2f),
                style = Stroke(width = 4f, cap = StrokeCap.Round)
            )
            drawArc(
                color = if (isActiveUpscale) NeonLime else NeonAmber.copy(alpha = 0.4f),
                startAngle = 180f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(cx - coreRadius, cy - coreRadius),
                size = Size(coreRadius * 2f, coreRadius * 2f),
                style = Stroke(width = 4f, cap = StrokeCap.Round)
            )
        }
        rotate(degrees = -rotorAngle * 1.4f, pivot = Offset(cx, cy)) {
            val innerR = coreRadius * 0.66f
            drawArc(
                color = if (isActiveUpscale) NeonMagenta else NeonViolet.copy(alpha = 0.45f),
                startAngle = 45f,
                sweepAngle = 135f,
                useCenter = false,
                topLeft = Offset(cx - innerR, cy - innerR),
                size = Size(innerR * 2f, innerR * 2f),
                style = Stroke(width = 3f, cap = StrokeCap.Round)
            )
            drawArc(
                color = if (isActiveUpscale) NeonViolet else NeonAmber.copy(alpha = 0.3f),
                startAngle = 225f,
                sweepAngle = 120f,
                useCenter = false,
                topLeft = Offset(cx - innerR, cy - innerR),
                size = Size(innerR * 2f, innerR * 2f),
                style = Stroke(width = 3f, cap = StrokeCap.Round)
            )
        }

        // Right Output Waveform (Silky Oversampled FLAC / WAV High-Res Curve)
        val hiResPath = Path()
        val hiSteps = 64
        val outYCenter = cy - h * 0.12f
        for (i in 0..hiSteps) {
            val frac = i.toFloat() / hiSteps
            val x = (w * 0.56f) + frac * (w * 0.44f)
            val env = (0.65f + 0.35f * abs(sin(waveShift * 0.5f + frac * 3f)))
            val wave = sin(waveShift * 1.4f + frac * 10f) * 0.65f +
                sin(waveShift * 2.6f + frac * 22f) * 0.35f * (config.hfRestorePercent / 100f)
            val y = outYCenter + wave.toFloat() * h * 0.13f * env * energyScale
            if (i == 0) hiResPath.moveTo(x, y) else hiResPath.lineTo(x, y)
        }
        drawPath(
            path = hiResPath,
            brush = Brush.horizontalGradient(
                listOf(NeonCyan, NeonLime, NeonMagenta)
            ),
            alpha = if (isActiveUpscale) 0.95f else 0.32f,
            style = Stroke(width = 3.2f, cap = StrokeCap.Round)
        )

        // Flowing Harmonic Data Particles from Source -> Rotor -> Hi-Res Out
        if (isActiveUpscale) {
            for (p in 0 until 7) {
                val t = (particleProgress + p / 7f) % 1f
                val px = w * (0.06f + t * 0.88f)
                val py = cy + sin((t * 3.2 * PI + p).toDouble()).toFloat() * h * 0.14f * (1f - abs(t - 0.5f) * 1.4f)
                val pColor = when {
                    t < 0.45f -> NeonAmber
                    t < 0.65f -> NeonCyan
                    else -> NeonLime
                }
                drawCircle(color = pColor.copy(alpha = 0.28f), radius = 10f, center = Offset(px, py))
                drawCircle(color = pColor, radius = 4.2f, center = Offset(px, py))
            }
        }
    }
}
