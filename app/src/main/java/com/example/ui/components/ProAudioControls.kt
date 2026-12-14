package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.DspMathEngine
import com.example.model.MusicalNote
import com.example.model.VisualizerBarStyle
import com.example.model.VocalScale
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive hardware-inspired rotary potentiometer knob with smooth spring rotation & turning glow animations.
 */
@Composable
fun ProRotaryKnob(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    formattedValue: String,
    onValueChange: (Float) -> Unit,
    accentColor: Color = NeonCyan,
    knobSize: Dp = 74.dp,
    defaultValue: Float? = null,
    modifier: Modifier = Modifier
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val targetFraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    var isDragging by remember { mutableStateOf(false) }
    var dragAccum by remember { mutableFloatStateOf(targetFraction) }

    if (!isDragging) {
        dragAccum = targetFraction
    }

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(
            dampingRatio = 0.68f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "knob_rot_$label"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (isDragging) 0.48f else 0.14f,
        animationSpec = tween(220),
        label = "knob_glow_$label"
    )
    val scalePulse by animateFloatAsState(
        targetValue = if (isDragging) 1.07f else 1.0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "knob_scale_$label"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Canvas(
            modifier = Modifier
                .size(knobSize)
                .pointerInput(valueRange, defaultValue) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (defaultValue != null) {
                                onValueChange(defaultValue.coerceIn(valueRange.start, valueRange.endInclusive))
                            }
                        }
                    )
                }
                .pointerInput(valueRange) {
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            dragAccum = ((value - valueRange.start) / span).coerceIn(0f, 1f)
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val delta = (-dragAmount.y + dragAmount.x * 0.55f) / 220f
                            dragAccum = (dragAccum + delta).coerceIn(0f, 1f)
                            onValueChange(valueRange.start + dragAccum * span)
                        }
                    )
                }
        ) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f
            val baseR = minOf(w, h) * 0.36f * scalePulse

            // Outer active turning aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = glowAlpha), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = baseR * 1.48f
                ),
                radius = baseR * 1.45f,
                center = Offset(cx, cy)
            )

            // 11 perimeter calibration tick marks (-225 deg to +45 deg, 270 deg sweep)
            val startDeg = 135f
            val sweepTotal = 270f
            for (t in 0..10) {
                val deg = startDeg + (t / 10f) * sweepTotal
                val rad = Math.toRadians(deg.toDouble())
                val inner = baseR * 1.08f
                val outer = baseR * 1.24f
                val activeTick = (t / 10f) <= animatedFraction + 0.02f
                drawLine(
                    color = if (activeTick) accentColor.copy(alpha = 0.9f) else Color(0xFF2D3C58),
                    start = Offset(cx + (cos(rad) * inner).toFloat(), cy + (sin(rad) * inner).toFloat()),
                    end = Offset(cx + (cos(rad) * outer).toFloat(), cy + (sin(rad) * outer).toFloat()),
                    strokeWidth = if (activeTick) 2.5f else 1.5f,
                    cap = StrokeCap.Round
                )
            }

            // Track arc background
            val arcDiameter = baseR * 2.02f
            val arcTopLeft = Offset(cx - arcDiameter / 2f, cy - arcDiameter / 2f)
            drawArc(
                color = Color(0xFF1A253B),
                startAngle = startDeg,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = arcTopLeft,
                size = Size(arcDiameter, arcDiameter),
                style = Stroke(width = 5.5f, cap = StrokeCap.Round)
            )

            // Active neon progress arc
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(accentColor.copy(alpha = 0.7f), accentColor, NeonLime.copy(alpha = 0.85f)),
                    center = Offset(cx, cy)
                ),
                startAngle = startDeg,
                sweepAngle = sweepTotal * animatedFraction,
                useCenter = false,
                topLeft = arcTopLeft,
                size = Size(arcDiameter, arcDiameter),
                style = Stroke(width = 6.2f, cap = StrokeCap.Round)
            )

            // Sculpted aluminum/obsidian rotary cap
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF23304A), Color(0xFF0D1422)),
                    center = Offset(cx - baseR * 0.2f, cy - baseR * 0.2f),
                    radius = baseR * 1.15f
                ),
                radius = baseR * 0.82f,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = if (isDragging) accentColor else Color(0xFF33476A),
                radius = baseR * 0.82f,
                center = Offset(cx, cy),
                style = Stroke(width = if (isDragging) 2.6f else 1.6f)
            )

            // Rotating pointer needle + glowing tip dot
            val pointerDeg = startDeg + sweepTotal * animatedFraction
            val pointerRad = Math.toRadians(pointerDeg.toDouble())
            val pStart = baseR * 0.22f
            val pEnd = baseR * 0.68f
            val sx = cx + (cos(pointerRad) * pStart).toFloat()
            val sy = cy + (sin(pointerRad) * pStart).toFloat()
            val ex = cx + (cos(pointerRad) * pEnd).toFloat()
            val ey = cy + (sin(pointerRad) * pEnd).toFloat()
            drawLine(
                color = accentColor,
                start = Offset(sx, sy),
                end = Offset(ex, ey),
                strokeWidth = 3.5f,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = Color.White,
                radius = 3.2f,
                center = Offset(ex, ey)
            )
        }

        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = formattedValue,
            style = MaterialTheme.typography.labelMedium,
            color = accentColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * Animated neon channel-strip fader bar replacing generic sliders.
 */
@Composable
fun ProFaderBar(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    accentColor: Color = NeonCyan,
    centerDetentValue: Float? = null,
    modifier: Modifier = Modifier
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val norm = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    var isDragging by remember { mutableStateOf(false) }

    val animNorm by animateFloatAsState(
        targetValue = norm,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "fader_norm_$label"
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging) 1.22f else 1.0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "fader_thumb_$label"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (label.isNotEmpty() || valueText.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(valueText, style = MaterialTheme.typography.labelMedium, color = accentColor, fontWeight = FontWeight.Bold)
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(valueRange) {
                    detectTapGestures { offset ->
                        val pad = 14f
                        val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                        val frac = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + frac * span)
                    }
                }
                .pointerInput(valueRange) {
                    detectDragGestures(
                        onDragStart = { isDragging = true },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onDrag = { change, _ ->
                            change.consume()
                            val pad = 14f
                            val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                            val frac = ((change.position.x - pad) / usable).coerceIn(0f, 1f)
                            onValueChange(valueRange.start + frac * span)
                        }
                    )
                }
        ) {
            val w = size.width
            val h = size.height
            val pad = 14f
            val trackW = (w - pad * 2f).coerceAtLeast(1f)
            val cy = h / 2f
            val trackH = 10f

            // Background rail
            drawRoundRect(
                color = Color(0xFF10192B),
                topLeft = Offset(pad, cy - trackH / 2f),
                size = Size(trackW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )
            drawRoundRect(
                color = Color(0xFF253552),
                topLeft = Offset(pad, cy - trackH / 2f),
                size = Size(trackW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                style = Stroke(width = 1.2f)
            )

            // Micro scale tick dots
            for (i in 0..8) {
                val tx = pad + (i / 8f) * trackW
                drawLine(
                    color = Color(0xFF2B3A56),
                    start = Offset(tx, cy - trackH / 2f - 4f),
                    end = Offset(tx, cy - trackH / 2f - 1.5f),
                    strokeWidth = 1.4f
                )
            }

            // Fill bar (either from left or from center detent)
            val fillLeft: Float
            val fillWidth: Float
            if (centerDetentValue != null) {
                val centerFrac = ((centerDetentValue - valueRange.start) / span).coerceIn(0f, 1f)
                val cx = pad + centerFrac * trackW
                val vx = pad + animNorm * trackW
                fillLeft = minOf(cx, vx)
                fillWidth = kotlin.math.abs(vx - cx).coerceAtLeast(2f)
                drawLine(
                    color = Color(0xFF56688A),
                    start = Offset(cx, cy - 8f),
                    end = Offset(cx, cy + 8f),
                    strokeWidth = 2f
                )
            } else {
                fillLeft = pad
                fillWidth = (animNorm * trackW).coerceAtLeast(2f)
            }

            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(accentColor.copy(alpha = 0.55f), accentColor)
                ),
                topLeft = Offset(fillLeft, cy - trackH / 2f),
                size = Size(fillWidth, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )

            // Glowing Fader Cap
            val thumbX = pad + animNorm * trackW
            if (isDragging) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.30f),
                    radius = 16f * thumbScale,
                    center = Offset(thumbX, cy)
                )
            }
            val capW = 18f * thumbScale
            val capH = 22f * thumbScale
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFF263654), Color(0xFF111929))),
                topLeft = Offset(thumbX - capW / 2f, cy - capH / 2f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(thumbX - capW / 2f, cy - capH / 2f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(6f, 6f),
                style = Stroke(width = 2f)
            )
            drawLine(
                color = Color.White,
                start = Offset(thumbX, cy - capH * 0.28f),
                end = Offset(thumbX, cy + capH * 0.28f),
                strokeWidth = 2f,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Live 24-band Dashboard Song Playback Visualizer with 4 user-selectable bar styles.
 */
@Composable
fun SongVisualizerCanvas(
    bars: List<Float>,
    style: VisualizerBarStyle,
    isPlaying: Boolean,
    dspMasterEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w < 48f || h < 32f || bars.isEmpty()) return@Canvas

        val padX = 10f
        val padY = 8f
        val plotW = (w - padX * 2f).coerceAtLeast(10f)
        val plotH = (h - padY * 2f).coerceAtLeast(10f)

        // Subtle studio grid backdrop
        drawLine(
            color = Color(0xFF1A253A),
            start = Offset(padX, padY + plotH / 2f),
            end = Offset(padX + plotW, padY + plotH / 2f),
            strokeWidth = 1f
        )

        val alphaScale = if (!dspMasterEnabled) 0.45f else if (isPlaying) 1.0f else 0.42f

        when (style) {
            VisualizerBarStyle.LED_BARS -> {
                val slotW = plotW / bars.size
                val barW = (slotW * 0.66f).coerceAtLeast(3f)
                bars.forEachIndexed { idx, level ->
                    val x = padX + idx * slotW + (slotW - barW) / 2f
                    val bh = (level.coerceIn(0.05f, 1f) * plotH)
                    val topY = padY + plotH - bh
                    val barColor = when {
                        !dspMasterEnabled -> Color(0xFF7B8CA8)
                        idx < 6 -> NeonCyan
                        idx < 15 -> NeonLime
                        else -> NeonMagenta
                    }
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            listOf(barColor.copy(alpha = 0.92f * alphaScale), barColor.copy(alpha = 0.16f * alphaScale))
                        ),
                        topLeft = Offset(x, topY),
                        size = Size(barW, bh),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    // Bright peak cap
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.8f * alphaScale),
                        topLeft = Offset(x, (topY - 3f).coerceAtLeast(padY)),
                        size = Size(barW, 2.5f),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                }
            }

            VisualizerBarStyle.MIRROR_WAVE -> {
                val slotW = plotW / bars.size
                val barW = (slotW * 0.62f).coerceAtLeast(3f)
                val midY = padY + plotH / 2f
                bars.forEachIndexed { idx, level ->
                    val x = padX + idx * slotW + (slotW - barW) / 2f
                    val halfH = (level.coerceIn(0.06f, 1f) * (plotH * 0.46f))
                    val color = if (!dspMasterEnabled) Color(0xFF7B8CA8) else if (idx % 2 == 0) NeonCyan else NeonViolet
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            listOf(color.copy(alpha = alphaScale), NeonMagenta.copy(alpha = 0.45f * alphaScale), color.copy(alpha = alphaScale))
                        ),
                        topLeft = Offset(x, midY - halfH),
                        size = Size(barW, halfH * 2f),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
            }

            VisualizerBarStyle.RACK_VU -> {
                val slotW = plotW / bars.size
                val barW = (slotW * 0.72f).coerceAtLeast(3f)
                val totalLeds = 10
                val ledGap = 2.5f
                val ledH = ((plotH - (totalLeds - 1) * ledGap) / totalLeds).coerceAtLeast(2f)
                bars.forEachIndexed { idx, level ->
                    val x = padX + idx * slotW + (slotW - barW) / 2f
                    val litCount = (level.coerceIn(0.05f, 1f) * totalLeds).toInt().coerceIn(1, totalLeds)
                    for (seg in 0 until totalLeds) {
                        val segY = padY + plotH - (seg + 1) * (ledH + ledGap) + ledGap
                        val isLit = seg < litCount
                        val ledColor = when {
                            !isLit -> Color(0xFF192438)
                            !dspMasterEnabled -> Color(0xFF6B7B96)
                            seg >= 8 -> NeonMagenta
                            seg >= 5 -> NeonAmber
                            else -> NeonLime
                        }
                        drawRoundRect(
                            color = ledColor.copy(alpha = if (isLit) alphaScale else 0.55f),
                            topLeft = Offset(x, segY),
                            size = Size(barW, ledH),
                            cornerRadius = CornerRadius(2f, 2f)
                        )
                    }
                }
            }

            VisualizerBarStyle.WAVE_RIBBON -> {
                val wavePath = Path()
                val fillPath = Path()
                bars.forEachIndexed { idx, level ->
                    val x = padX + (idx.toFloat() / (bars.size - 1).coerceAtLeast(1)) * plotW
                    val y = padY + plotH - level.coerceIn(0.05f, 1f) * plotH
                    if (idx == 0) {
                        wavePath.moveTo(x, y)
                        fillPath.moveTo(x, padY + plotH)
                        fillPath.lineTo(x, y)
                    } else {
                        wavePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(padX + plotW, padY + plotH)
                fillPath.close()
                val primary = if (dspMasterEnabled) NeonCyan else Color(0xFF7B8CA8)
                val secondary = if (dspMasterEnabled) NeonMagenta else Color(0xFF56637A)
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(primary.copy(alpha = 0.35f * alphaScale), Color.Transparent))
                )
                drawPath(
                    path = wavePath,
                    brush = Brush.horizontalGradient(listOf(primary, secondary)),
                    style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }

        if (!dspMasterEnabled) {
            val badge = textMeasurer.measure(
                text = "DSP BYPASSED (RAW)",
                style = TextStyle(color = NeonAmber, fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFamily)
            )
            drawText(
                textLayoutResult = badge,
                topLeft = Offset(
                    (w - badge.size.width - 8f).coerceAtLeast(4f),
                    6f
                )
            )
        }
    }
}

/**
 * Animated Vocal Autotune Pitch Quantizer Scope showing raw vocal vs quantized scale lock.
 */
@Composable
fun VocalPitchTrackerCanvas(
    incomingHz: Float,
    keyNote: MusicalNote,
    scale: VocalScale,
    retuneSpeedMs: Float,
    flexTunePercent: Float,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val effectiveHz = if (incomingHz > 40f) incomingHz else 261.63f
    val (targetHz, lockLabel) = DspMathEngine.quantizePitchToScale(effectiveHz, keyNote, scale, flexTunePercent)
    val smoothTargetHz by animateFloatAsState(
        targetValue = if (enabled) targetHz else effectiveHz,
        animationSpec = tween(durationMillis = retuneSpeedMs.toInt().coerceIn(25, 220)),
        label = "pitch_snap"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w < 64f || h < 48f) return@Canvas

        val padL = 34f
        val padR = 12f
        val padT = 18f
        val padB = 18f
        val plotW = (w - padL - padR).coerceAtLeast(10f)
        val plotH = (h - padT - padB).coerceAtLeast(10f)

        fun hzToY(freq: Float): Float {
            val minMidi = 48.0 // C3
            val maxMidi = 72.0 // C5
            val midi = 69.0 + 12.0 * (kotlin.math.ln(freq.coerceIn(110f, 600f) / 440.0) / kotlin.math.ln(2.0))
            val norm = ((midi - minMidi) / (maxMidi - minMidi)).toFloat().coerceIn(0f, 1f)
            return padT + plotH - norm * plotH
        }

        // Draw active scale note lanes
        val noteNames = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        for (midi in 48..72 step 2) {
            val rel = ((midi % 12) + 12 - keyNote.semitone) % 12
            val inScale = rel in scale.intervals
            val freq = (440.0 * Math.pow(2.0, (midi - 69.0) / 12.0)).toFloat()
            val y = hzToY(freq)
            drawLine(
                color = if (inScale) Color(0xFF263B5E) else Color(0xFF141D2E),
                start = Offset(padL, y),
                end = Offset(padL + plotW, y),
                strokeWidth = if (inScale) 1.5f else 0.8f
            )
            if (midi % 4 == 0) {
                val lbl = noteNames[midi % 12]
                val lay = textMeasurer.measure(
                    text = lbl,
                    style = TextStyle(color = if (inScale) NeonCyan else Color(0xFF56647D), fontSize = 8.sp, fontFamily = JetBrainsMonoFamily)
                )
                drawText(
                    textLayoutResult = lay,
                    topLeft = Offset(4f, (y - lay.size.height / 2f).coerceIn(0f, (h - lay.size.height).coerceAtLeast(0f)))
                )
            }
        }

        // Simulated pitch correction history ribbon
        val rawPath = Path()
        val tunedPath = Path()
        val pts = 28
        for (i in 0..pts) {
            val frac = i / pts.toFloat()
            val x = padL + frac * plotW
            val vibrato = sin(frac * PI * 3.0 + effectiveHz * 0.05).toFloat() * 14f
            val rawHz = (effectiveHz + vibrato).coerceIn(110f, 560f)
            val snapAmount = if (enabled) (1f - (retuneSpeedMs / 130f)).coerceIn(0.2f, 1f) else 0f
            val corrHz = rawHz + (smoothTargetHz - rawHz) * snapAmount
            val ry = hzToY(rawHz)
            val ty = hzToY(corrHz)
            if (i == 0) {
                rawPath.moveTo(x, ry)
                tunedPath.moveTo(x, ty)
            } else {
                rawPath.lineTo(x, ry)
                tunedPath.lineTo(x, ty)
            }
        }

        drawPath(
            path = rawPath,
            color = NeonAmber.copy(alpha = 0.55f),
            style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f))
        )
        drawPath(
            path = tunedPath,
            color = if (enabled) NeonLime else Color(0xFF6B7B96),
            style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val status = textMeasurer.measure(
            text = if (enabled) "LOCK: $lockLabel" else "AUTOTUNE BYPASSED",
            style = TextStyle(
                color = if (enabled) NeonLime else NeonAmber,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFamily
            )
        )
        drawText(
            textLayoutResult = status,
            topLeft = Offset((w - status.size.width - 8f).coerceAtLeast(padL), 4f)
        )
    }
}
