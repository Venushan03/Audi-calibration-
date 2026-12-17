package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.StudioMasterTelemetry
import com.example.model.LoudnessTarget
import com.example.model.StudioPluginRackConfig
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

@Composable
fun StudioPluginRackSection(
    pluginRack: StudioPluginRackConfig,
    telemetry: StudioMasterTelemetry,
    isPlaying: Boolean,
    onToggleRack: (Boolean) -> Unit,
    onUpdateRack: ((StudioPluginRackConfig) -> StudioPluginRackConfig) -> Unit
) {
    val activeStates = listOf(
        pluginRack.pultecEnabled,
        pluginRack.exciterEnabled,
        pluginRack.imagerEnabled,
        pluginRack.transientEnabled,
        pluginRack.clarityMaximizerEnabled
    )
    val activeCount = if (pluginRack.rackEnabled) activeStates.count { it } else 0

    val infiniteTransition = rememberInfiniteTransition(label = "studio_plugin_rack_anim")
    val animPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isPlaying) 2400 else 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rack_flow_phase"
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Master Studio Rack Hub + Animated Signal Flow + True-Peak LUFS Meter
        StudioCard(accentColor = if (pluginRack.rackEnabled) NeonCyan.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline) {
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
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Pro Studio Rack",
                        tint = if (pluginRack.rackEnabled) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column {
                        Text("Pro Studio Mastering Rack", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "5 chained studio improvement plugins · $activeCount/5 active",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = pluginRack.rackEnabled,
                    onCheckedChange = onToggleRack,
                    modifier = Modifier.testTag("plugin_rack_master_switch")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryPill("LUFS", "${"%.1f".format(telemetry.integratedLufs)}", NeonCyan)
                TelemetryPill(
                    "PHASE",
                    "+${"%.2f".format(telemetry.phaseCorrelation.coerceAtLeast(0f))}",
                    if (telemetry.phaseCorrelation >= 0.45f) NeonLime else NeonAmber
                )
                TelemetryPill("PUNCH", "${(telemetry.transientEnergy * 100f).toInt()}%", NeonMagenta)
                TelemetryPill("CHAIN", if (pluginRack.rackEnabled) "$activeCount ACTIVE" else "BYPASS", NeonAmber)
            }

            StudioPluginSignalFlowCanvas(
                rackEnabled = pluginRack.rackEnabled,
                activeStates = activeStates,
                phase = animPhase,
                energy = if (isPlaying) (telemetry.leftLevel + telemetry.rightLevel) * 0.5f else 0.25f
            )

            LufsLoudnessMeterBar(
                telemetry = telemetry,
                targetLufs = pluginRack.loudnessTarget.targetLufs,
                rackEnabled = pluginRack.rackEnabled
            )
        }

        // Plugin 1: Pultec EQP-1A Tube Bass & Silk Sheen
        StudioPluginCardShell(
            title = "1. Pultec EQP-1A Tube & Silk",
            subtitle = "Simultaneous sub boost + low-mud tighten + 14kHz passive air shelf",
            icon = Icons.Rounded.GraphicEq,
            accentColor = NeonAmber,
            rackEnabled = pluginRack.rackEnabled,
            pluginEnabled = pluginRack.pultecEnabled,
            switchTestTag = "plugin_pultec_switch",
            onTogglePlugin = { enabled -> onUpdateRack { it.copy(pultecEnabled = enabled) } }
        ) {
            PultecCurveCanvas(
                subBoostDb = pluginRack.pultecSubBoostDb,
                tightenDb = pluginRack.pultecTightenDb,
                silkAirDb = pluginRack.pultecSilkAirDb,
                phase = animPhase
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ProRotaryKnob(
                    label = "Sub Boost",
                    value = pluginRack.pultecSubBoostDb,
                    valueRange = 0f..6f,
                    formattedValue = "+${"%.1f".format(pluginRack.pultecSubBoostDb)}dB",
                    onValueChange = { v -> onUpdateRack { it.copy(pultecSubBoostDb = v) } },
                    accentColor = NeonAmber,
                    defaultValue = 2.4f
                )
                ProRotaryKnob(
                    label = "Tighten",
                    value = pluginRack.pultecTightenDb,
                    valueRange = 0f..5f,
                    formattedValue = "-${"%.1f".format(pluginRack.pultecTightenDb)}dB",
                    onValueChange = { v -> onUpdateRack { it.copy(pultecTightenDb = v) } },
                    accentColor = NeonCyan,
                    defaultValue = 1.6f
                )
                ProRotaryKnob(
                    label = "Silk 14k",
                    value = pluginRack.pultecSilkAirDb,
                    valueRange = 0f..6f,
                    formattedValue = "+${"%.1f".format(pluginRack.pultecSilkAirDb)}dB",
                    onValueChange = { v -> onUpdateRack { it.copy(pultecSilkAirDb = v) } },
                    accentColor = NeonLime,
                    defaultValue = 2.2f
                )
            }
        }

        // Plugin 2: Aural Harmonic Exciter & Analog Bus
        StudioPluginCardShell(
            title = "2. Aural Exciter & Analog Bus",
            subtitle = "Synthesizes upper sheen harmonics & rich sub-octave chest weight",
            icon = Icons.Rounded.AutoFixHigh,
            accentColor = NeonMagenta,
            rackEnabled = pluginRack.rackEnabled,
            pluginEnabled = pluginRack.exciterEnabled,
            switchTestTag = "plugin_exciter_switch",
            onTogglePlugin = { enabled -> onUpdateRack { it.copy(exciterEnabled = enabled) } }
        ) {
            ProFaderBar(
                label = "High Air Harmonics (8-16kHz)",
                valueText = "${pluginRack.exciterAirPercent.toInt()}%",
                value = pluginRack.exciterAirPercent,
                valueRange = 0f..100f,
                onValueChange = { v -> onUpdateRack { it.copy(exciterAirPercent = v) } },
                accentColor = NeonMagenta
            )
            ProFaderBar(
                label = "Sub Body Warmth (45-85Hz)",
                valueText = "${pluginRack.exciterSubBodyPercent.toInt()}%",
                value = pluginRack.exciterSubBodyPercent,
                valueRange = 0f..100f,
                onValueChange = { v -> onUpdateRack { it.copy(exciterSubBodyPercent = v) } },
                accentColor = NeonAmber
            )
        }

        // Plugin 3: M/S Stereo Imager & Mono-Bass Matrix
        StudioPluginCardShell(
            title = "3. M/S Stereo Imager & Mono-Bass",
            subtitle = "Locks deep bass mono below cutoff while widening stereo stage",
            icon = Icons.Rounded.SurroundSound,
            accentColor = NeonCyan,
            rackEnabled = pluginRack.rackEnabled,
            pluginEnabled = pluginRack.imagerEnabled,
            switchTestTag = "plugin_imager_switch",
            onTogglePlugin = { enabled -> onUpdateRack { it.copy(imagerEnabled = enabled) } }
        ) {
            StereoLissajousScopeCanvas(
                sideWidthPercent = pluginRack.imagerSideWidthPercent,
                monoBassHz = pluginRack.imagerMonoBassHz,
                phaseCorrelation = telemetry.phaseCorrelation,
                phase = animPhase,
                energy = if (isPlaying) (telemetry.leftLevel + telemetry.rightLevel) * 0.5f else 0.35f
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ProRotaryKnob(
                    label = "Side Width",
                    value = pluginRack.imagerSideWidthPercent,
                    valueRange = 70f..150f,
                    formattedValue = "${pluginRack.imagerSideWidthPercent.toInt()}%",
                    onValueChange = { v -> onUpdateRack { it.copy(imagerSideWidthPercent = v) } },
                    accentColor = NeonCyan,
                    defaultValue = 116f
                )
                ProRotaryKnob(
                    label = "Mono Bass",
                    value = pluginRack.imagerMonoBassHz,
                    valueRange = 40f..180f,
                    formattedValue = "${pluginRack.imagerMonoBassHz.toInt()}Hz",
                    onValueChange = { v -> onUpdateRack { it.copy(imagerMonoBassHz = v) } },
                    accentColor = NeonLime,
                    defaultValue = 95f
                )
                ProRotaryKnob(
                    label = "Mid Focus",
                    value = pluginRack.imagerMidFocusDb,
                    valueRange = -3f..5f,
                    formattedValue = "${if (pluginRack.imagerMidFocusDb >= 0f) "+" else ""}${"%.1f".format(pluginRack.imagerMidFocusDb)}dB",
                    onValueChange = { v -> onUpdateRack { it.copy(imagerMidFocusDb = v) } },
                    accentColor = NeonViolet,
                    defaultValue = 1.0f
                )
            }
        }

        // Plugin 4: Transient Punch Shaper
        StudioPluginCardShell(
            title = "4. Transient Punch Shaper",
            subtitle = "Shapes drum attack snap and acoustic sustain tail in real time",
            icon = Icons.Rounded.Bolt,
            accentColor = NeonLime,
            rackEnabled = pluginRack.rackEnabled,
            pluginEnabled = pluginRack.transientEnabled,
            switchTestTag = "plugin_transient_switch",
            onTogglePlugin = { enabled -> onUpdateRack { it.copy(transientEnabled = enabled) } }
        ) {
            TransientPunchWaveformCanvas(
                attackPercent = pluginRack.transientAttackPercent,
                sustainPercent = pluginRack.transientSustainPercent,
                transientEnergy = telemetry.transientEnergy,
                phase = animPhase
            )
            ProFaderBar(
                label = "Attack Snap",
                valueText = "${if (pluginRack.transientAttackPercent >= 0f) "+" else ""}${pluginRack.transientAttackPercent.toInt()}%",
                value = pluginRack.transientAttackPercent,
                valueRange = -30f..80f,
                onValueChange = { v -> onUpdateRack { it.copy(transientAttackPercent = v) } },
                centerDetentValue = 0f,
                accentColor = NeonLime
            )
            ProFaderBar(
                label = "Sustain Bloom",
                valueText = "${if (pluginRack.transientSustainPercent >= 0f) "+" else ""}${pluginRack.transientSustainPercent.toInt()}%",
                value = pluginRack.transientSustainPercent,
                valueRange = -30f..60f,
                onValueChange = { v -> onUpdateRack { it.copy(transientSustainPercent = v) } },
                centerDetentValue = 0f,
                accentColor = NeonCyan
            )
        }

        // Plugin 5: Studio De-Mud & LUFS Loudness Maximizer
        StudioPluginCardShell(
            title = "5. Studio De-Mud & LUFS Maximizer",
            subtitle = "Dynamic boxy-mud dip, harshness polish & broadcast LUFS calibration",
            icon = Icons.Rounded.Speed,
            accentColor = NeonViolet,
            rackEnabled = pluginRack.rackEnabled,
            pluginEnabled = pluginRack.clarityMaximizerEnabled,
            switchTestTag = "plugin_maximizer_switch",
            onTogglePlugin = { enabled -> onUpdateRack { it.copy(clarityMaximizerEnabled = enabled) } }
        ) {
            Text(
                "TARGET LOUDNESS CEILING",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LoudnessTarget.entries.forEach { target ->
                    FilterChip(
                        selected = pluginRack.loudnessTarget == target,
                        onClick = { onUpdateRack { it.copy(loudnessTarget = target) } },
                        label = { Text(target.label, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("lufs_target_${target.name}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonViolet.copy(alpha = 0.24f),
                            selectedLabelColor = NeonCyan
                        )
                    )
                }
            }
            ProFaderBar(
                label = "De-Mud Boxiness Cut (280-360Hz)",
                valueText = "-${"%.1f".format(pluginRack.deMudCutDb)} dB",
                value = pluginRack.deMudCutDb,
                valueRange = 0f..6f,
                onValueChange = { v -> onUpdateRack { it.copy(deMudCutDb = v) } },
                accentColor = NeonViolet
            )
            ProFaderBar(
                label = "De-Harsh Glare Trim (3.2-4.2kHz)",
                valueText = "-${"%.1f".format(pluginRack.deHarshCutDb)} dB",
                value = pluginRack.deHarshCutDb,
                valueRange = 0f..6f,
                onValueChange = { v -> onUpdateRack { it.copy(deHarshCutDb = v) } },
                accentColor = NeonMagenta
            )
        }
    }
}

@Composable
private fun StudioPluginCardShell(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    rackEnabled: Boolean,
    pluginEnabled: Boolean,
    switchTestTag: String,
    onTogglePlugin: (Boolean) -> Unit,
    content: @Composable () -> Unit
) {
    val active = rackEnabled && pluginEnabled
    StudioCard(
        accentColor = if (active) accentColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline,
        modifier = Modifier.alpha(if (rackEnabled) 1f else 0.62f)
    ) {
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
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = pluginEnabled,
                onCheckedChange = onTogglePlugin,
                modifier = Modifier.testTag(switchTestTag)
            )
        }

        AnimatedVisibility(
            visible = pluginEnabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun StudioPluginSignalFlowCanvas(
    rackEnabled: Boolean,
    activeStates: List<Boolean>,
    phase: Float,
    energy: Float
) {
    val labels = listOf("EQP-1A", "EXCITER", "M/S IMG", "PUNCH", "LUFS")
    val colors = listOf(NeonAmber, NeonMagenta, NeonCyan, NeonLime, NeonViolet)
    val measurer = rememberTextMeasurer()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp)) {
            val w = size.width
            val h = size.height
            val cy = h * 0.42f
            val count = labels.size
            val step = w / count

            // Connecting bus line
            drawLine(
                color = if (rackEnabled) NeonCyan.copy(alpha = 0.25f) else Color(0xFF223049),
                start = Offset(step * 0.5f, cy),
                end = Offset(w - step * 0.5f, cy),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )

            // Traveling animated signal packets
            if (rackEnabled) {
                for (p in 0..2) {
                    val pFrac = (phase + p * 0.33f) % 1f
                    val px = step * 0.5f + pFrac * (w - step)
                    drawCircle(
                        color = NeonCyan.copy(alpha = (0.55f + energy * 0.45f).coerceIn(0.3f, 1f)),
                        radius = 4.2f,
                        center = Offset(px, cy)
                    )
                }
            }

            labels.forEachIndexed { idx, label ->
                val cx = step * (idx + 0.5f)
                val nodeActive = rackEnabled && activeStates.getOrElse(idx) { false }
                val nodeColor = if (nodeActive) colors[idx] else Color(0xFF3E4D6B)

                val boxW = (step * 0.80f).coerceAtMost(96f)
                val boxH = h * 0.62f
                drawRoundRect(
                    color = if (nodeActive) nodeColor.copy(alpha = 0.16f) else Color(0xFF101829),
                    topLeft = Offset(cx - boxW / 2f, cy - boxH / 2f),
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(10f, 10f)
                )
                drawRoundRect(
                    color = nodeColor,
                    topLeft = Offset(cx - boxW / 2f, cy - boxH / 2f),
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(10f, 10f),
                    style = Stroke(width = if (nodeActive) 2f else 1f)
                )
                val measured = measurer.measure(
                    text = label,
                    style = TextStyle(
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (nodeActive) nodeColor else Color(0xFF6B7C9C)
                    )
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(cx - measured.size.width / 2f, cy - measured.size.height / 2f)
                )
            }
        }
    }
}

@Composable
private fun LufsLoudnessMeterBar(
    telemetry: StudioMasterTelemetry,
    targetLufs: Float,
    rackEnabled: Boolean
) {
    val animL by animateFloatAsState(
        targetValue = telemetry.leftLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "vu_left"
    )
    val animR by animateFloatAsState(
        targetValue = telemetry.rightLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "vu_right"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("STEREO VU & LUFS TARGET", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = if (rackEnabled) "Target ${targetLufs.toInt()} LUFS" else "Bypassed",
                style = MaterialTheme.typography.labelSmall,
                color = if (rackEnabled) NeonLime else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
            val w = size.width
            val h = size.height
            val barH = (h - 6f) / 2f
            val targetNorm = ((targetLufs + 24f) / 20f).coerceIn(0.15f, 0.95f)

            listOf(animL to 0f, animR to barH + 6f).forEach { (level, top) ->
                drawRoundRect(
                    color = Color(0xFF151E32),
                    topLeft = Offset(0f, top),
                    size = Size(w, barH),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(NeonLime, NeonCyan, NeonAmber, NeonMagenta)
                    ),
                    topLeft = Offset(0f, top),
                    size = Size((w * level).coerceAtLeast(3f), barH),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }

            // Target LUFS marker
            val tx = w * targetNorm
            drawLine(
                color = Color.White.copy(alpha = 0.8f),
                start = Offset(tx, 0f),
                end = Offset(tx, h),
                strokeWidth = 2f
            )
        }
    }
}

@Composable
private fun PultecCurveCanvas(
    subBoostDb: Float,
    tightenDb: Float,
    silkAirDb: Float,
    phase: Float
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val w = size.width
            val h = size.height
            val zeroY = h * 0.58f
            drawLine(Color(0xFF24324E), Offset(0f, zeroY), Offset(w, zeroY), strokeWidth = 1f)

            val path = Path()
            val steps = 48
            for (i in 0..steps) {
                val t = i / steps.toFloat()
                val subLift = subBoostDb * exp(-((t - 0.14f) / 0.11f).let { it * it })
                val dip = -tightenDb * exp(-((t - 0.30f) / 0.09f).let { it * it })
                val air = silkAirDb * exp(-((t - 0.88f) / 0.14f).let { it * it })
                val ripple = 0.18f * sin(phase * 2f * PI.toFloat() + t * 6f)
                val db = subLift + dip + air + ripple
                val y = (zeroY - db * (h / 13f)).coerceIn(4f, h - 4f)
                val x = t * w
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(listOf(NeonAmber, NeonCyan, NeonLime)),
                style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
private fun StereoLissajousScopeCanvas(
    sideWidthPercent: Float,
    monoBassHz: Float,
    phaseCorrelation: Float,
    phase: Float,
    energy: Float
) {
    val widthFactor = ((sideWidthPercent - 60f) / 90f).coerceIn(0.15f, 1.0f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(104.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = minOf(cx, cy) * 0.9f

            // Phase rings and M/S axes
            drawCircle(Color(0xFF1E2B45), radius = maxR, center = Offset(cx, cy), style = Stroke(1f))
            drawCircle(Color(0xFF182237), radius = maxR * 0.55f, center = Offset(cx, cy), style = Stroke(1f))
            drawLine(Color(0xFF23324D), Offset(cx, cy - maxR), Offset(cx, cy + maxR), strokeWidth = 1f)
            drawLine(Color(0xFF23324D), Offset(cx - maxR, cy), Offset(cx + maxR, cy), strokeWidth = 1f)

            // Mono-bass core indicator
            val monoCore = ((monoBassHz - 40f) / 140f).coerceIn(0.2f, 0.9f)
            drawLine(
                color = NeonLime.copy(alpha = 0.7f),
                start = Offset(cx, cy - maxR * 0.35f * monoCore),
                end = Offset(cx, cy + maxR * 0.35f * monoCore),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )

            // Animated Lissajous stereo vector loop
            val path = Path()
            val pts = 72
            val amp = (0.52f + energy * 0.45f).coerceIn(0.4f, 1f)
            val rot = phase * 2f * PI.toFloat()
            for (i in 0..pts) {
                val a = (i / pts.toFloat()) * 2f * PI.toFloat()
                val mid = sin(a * 2f + rot) * maxR * 0.85f * amp
                val side = cos(a * 3f - rot * 1.4f) * maxR * widthFactor * 0.85f * amp
                val x = cx + side
                val y = cy - mid * phaseCorrelation.coerceIn(0.35f, 1f)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                brush = Brush.sweepGradient(listOf(NeonCyan, NeonMagenta, NeonLime, NeonCyan), center = Offset(cx, cy)),
                style = Stroke(width = 2.6f, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
private fun TransientPunchWaveformCanvas(
    attackPercent: Float,
    sustainPercent: Float,
    transientEnergy: Float,
    phase: Float
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val w = size.width
            val h = size.height
            val cy = h / 2f
            drawLine(Color(0xFF21304A), Offset(0f, cy), Offset(w, cy), strokeWidth = 1f)

            val rawPath = Path()
            val shapedPath = Path()
            val steps = 64
            val atkScale = 1f + (attackPercent / 100f) * 0.9f
            val susScale = 1f + (sustainPercent / 100f) * 0.7f
            val triggerPos = (phase * 1.3f) % 1f

            for (i in 0..steps) {
                val t = i / steps.toFloat()
                val dist = ((t - triggerPos + 1f) % 1f)
                val attackEnv = exp(-((dist - 0.04f) / 0.035f).let { it * it })
                val sustainEnv = exp(-dist * 4.5f) * 0.55f
                val carrier = sin(t * 28f * PI.toFloat() + phase * 8f)
                val rawAmp = (attackEnv * 0.65f + sustainEnv * 0.55f) * (0.65f + transientEnergy * 0.35f)
                val shapedAmp = (attackEnv * 0.65f * atkScale + sustainEnv * 0.55f * susScale) * (0.65f + transientEnergy * 0.35f)

                val x = t * w
                val rawY = (cy - rawAmp * carrier * h * 0.42f).coerceIn(4f, h - 4f)
                val shapedY = (cy - shapedAmp * carrier * h * 0.44f).coerceIn(4f, h - 4f)
                if (i == 0) {
                    rawPath.moveTo(x, rawY)
                    shapedPath.moveTo(x, shapedY)
                } else {
                    rawPath.lineTo(x, rawY)
                    shapedPath.lineTo(x, shapedY)
                }
            }

            drawPath(
                path = rawPath,
                color = Color(0xFF516386),
                style = Stroke(width = 1.6f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            )
            drawPath(
                path = shapedPath,
                brush = Brush.horizontalGradient(listOf(NeonLime, NeonCyan, NeonLime)),
                style = Stroke(width = 2.6f, cap = StrokeCap.Round)
            )
        }
    }
}
