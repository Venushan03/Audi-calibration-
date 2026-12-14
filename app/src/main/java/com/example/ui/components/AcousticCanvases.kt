package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.sp
import com.example.model.ChannelCalibration
import com.example.model.RewPlotMode
import com.example.model.SpeakerChannel
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.viewmodel.SweetSpotMode
import kotlin.math.ln
import kotlin.math.pow

@Composable
fun RewSpectrumCanvas(
    freqsHz: List<Float>,
    measuredDb: List<Float>,
    targetDb: List<Float>,
    eqTransferDb: List<Float>,
    phaseDeg: List<Float>,
    rt60Ms: List<Float>,
    impulseSamples: List<Float>,
    plotMode: RewPlotMode,
    peakHoldDb: List<Float> = emptyList(),
    showRtaBars: Boolean = false,
    sweepProgress: Float = 0f,
    isSweeping: Boolean = false,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val gridColor = Color(0xFF1F2C44)
    val labelColor = Color(0xFF7B8CA8)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w < 64f || h < 64f) return@Canvas
        val leftPad = 36f
        val rightPad = 14f
        val topPad = 16f
        val bottomPad = 26f
        val plotW = (w - leftPad - rightPad).coerceAtLeast(10f)
        val plotH = (h - topPad - bottomPad).coerceAtLeast(10f)

        fun freqToX(f: Float): Float {
            val minLog = ln(20.0)
            val maxLog = ln(20000.0)
            val norm = ((ln(f.coerceIn(20f, 20000f).toDouble()) - minLog) / (maxLog - minLog)).toFloat()
            return leftPad + norm * plotW
        }

        // Log frequency grid lines
        val gridFreqs = listOf(30f, 60f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
        gridFreqs.forEach { f ->
            val x = freqToX(f)
            drawLine(gridColor, Offset(x, topPad), Offset(x, topPad + plotH), strokeWidth = 1f)
            val lbl = if (f >= 1000f) "${(f / 1000f).toInt()}k" else "${f.toInt()}"
            val layout = textMeasurer.measure(
                text = lbl,
                style = TextStyle(
                    color = labelColor,
                    fontSize = 9.sp,
                    fontFamily = JetBrainsMonoFamily
                )
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    (x - layout.size.width / 2f).coerceIn(0f, (w - layout.size.width).coerceAtLeast(0f)),
                    (topPad + plotH + 4f).coerceIn(0f, (h - layout.size.height).coerceAtLeast(0f))
                )
            )
        }

        // Horizontal dB grid lines (5 rows)
        for (i in 0..4) {
            val y = topPad + (i / 4f) * plotH
            drawLine(gridColor, Offset(leftPad, y), Offset(leftPad + plotW, y), strokeWidth = if (i == 2) 1.5f else 1f)
            val dbLabel = when (plotMode) {
                RewPlotMode.FREQ_RESPONSE -> "${90 - i * 10}"
                RewPlotMode.WATERFALL -> "${450 - i * 90}ms"
                RewPlotMode.PHASE_DELAY -> "${180 - i * 90}°"
                RewPlotMode.IMPULSE -> "${"%.1f".format(1.0f - i * 0.5f)}"
            }
            val layout = textMeasurer.measure(
                text = dbLabel,
                style = TextStyle(color = labelColor, fontSize = 8.sp, fontFamily = JetBrainsMonoFamily)
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    2f,
                    (y - layout.size.height / 2f).coerceIn(0f, (h - layout.size.height).coerceAtLeast(0f))
                )
            )
        }

        when (plotMode) {
            RewPlotMode.FREQ_RESPONSE -> {
                fun splToY(db: Float): Float {
                    val norm = ((db - 45f) / 50f).coerceIn(0f, 1f)
                    return topPad + plotH - norm * plotH
                }

                // Live RTA spectrum bars
                if (showRtaBars && measuredDb.size == freqsHz.size) {
                    val barW = (plotW / freqsHz.size) * 0.62f
                    freqsHz.forEachIndexed { idx, f ->
                        val x = freqToX(f) - barW / 2f
                        val y = splToY(measuredDb[idx])
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(NeonCyan.copy(alpha = 0.72f), NeonViolet.copy(alpha = 0.18f))
                            ),
                            topLeft = Offset(x, y),
                            size = Size(barW, (topPad + plotH - y).coerceAtLeast(2f)),
                            cornerRadius = CornerRadius(3f, 3f)
                        )
                        val peakY = splToY(peakHoldDb.getOrElse(idx) { measuredDb[idx] })
                        drawLine(
                            color = NeonAmber,
                            start = Offset(x, peakY),
                            end = Offset(x + barW, peakY),
                            strokeWidth = 2f
                        )
                    }
                }

                // EQ Transfer Curve overlay centered around 72 dB baseline
                if (eqTransferDb.size == freqsHz.size) {
                    val eqPath = Path()
                    val fillPath = Path()
                    freqsHz.forEachIndexed { idx, f ->
                        val x = freqToX(f)
                        val y = splToY(72f + eqTransferDb[idx])
                        if (idx == 0) {
                            eqPath.moveTo(x, y)
                            fillPath.moveTo(x, topPad + plotH)
                            fillPath.lineTo(x, y)
                        } else {
                            eqPath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(freqToX(freqsHz.last()), topPad + plotH)
                    fillPath.close()
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            listOf(NeonLime.copy(alpha = 0.22f), Color.Transparent)
                        )
                    )
                    drawPath(
                        path = eqPath,
                        color = NeonLime,
                        style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                // Target House Curve (dashed magenta)
                if (targetDb.size == freqsHz.size) {
                    val targetPath = Path()
                    freqsHz.forEachIndexed { idx, f ->
                        val x = freqToX(f)
                        val y = splToY(targetDb[idx])
                        if (idx == 0) targetPath.moveTo(x, y) else targetPath.lineTo(x, y)
                    }
                    drawPath(
                        path = targetPath,
                        color = NeonMagenta,
                        style = Stroke(
                            width = 2.6f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                        )
                    )
                }

                // Measured cabin curve (glowing cyan)
                if (!showRtaBars && measuredDb.size == freqsHz.size) {
                    val measPath = Path()
                    freqsHz.forEachIndexed { idx, f ->
                        val x = freqToX(f)
                        val y = splToY(measuredDb[idx])
                        if (idx == 0) measPath.moveTo(x, y) else measPath.lineTo(x, y)
                    }
                    drawPath(
                        path = measPath,
                        color = NeonCyan.copy(alpha = 0.25f),
                        style = Stroke(width = 8f, cap = StrokeCap.Round)
                    )
                    drawPath(
                        path = measPath,
                        color = NeonCyan,
                        style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            RewPlotMode.WATERFALL -> {
                // Multi-slice 3D waterfall decay projection
                val slices = 7
                for (s in (slices - 1) downTo 0) {
                    val sliceFactor = 1f - s * 0.12f
                    val yOffset = -s * 12f
                    val xOffset = s * 5f
                    val path = Path()
                    freqsHz.forEachIndexed { idx, f ->
                        val x = (freqToX(f) + xOffset).coerceAtMost(leftPad + plotW)
                        val ms = rt60Ms.getOrElse(idx) { 240f } * sliceFactor
                        val norm = (ms / 480f).coerceIn(0f, 1f)
                        val y = (topPad + plotH - norm * (plotH * 0.72f) + yOffset).coerceAtLeast(topPad)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    val alpha = 0.22f + (slices - s) * 0.1f
                    val color = if (s % 2 == 0) NeonCyan.copy(alpha = alpha) else NeonMagenta.copy(alpha = alpha)
                    drawPath(path, color = color, style = Stroke(width = 2.2f))
                }
            }

            RewPlotMode.PHASE_DELAY -> {
                val path = Path()
                freqsHz.forEachIndexed { idx, f ->
                    val x = freqToX(f)
                    val deg = phaseDeg.getOrElse(idx) { 0f }
                    val norm = ((deg + 180f) / 360f).coerceIn(0f, 1f)
                    val y = topPad + plotH - norm * plotH
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = NeonAmber,
                    style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            RewPlotMode.IMPULSE -> {
                val midY = topPad + plotH / 2f
                val path = Path()
                impulseSamples.forEachIndexed { idx, amp ->
                    val x = leftPad + (idx.toFloat() / (impulseSamples.size - 1).coerceAtLeast(1)) * plotW
                    val y = midY - amp.coerceIn(-1f, 1f) * (plotH * 0.45f)
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = NeonLime, style = Stroke(width = 2.8f, cap = StrokeCap.Round))
            }
        }

        // Animated sweep cursor beam
        if (isSweeping && sweepProgress > 0f) {
            val sweepX = leftPad + sweepProgress.coerceIn(0f, 1f) * plotW
            drawLine(
                brush = Brush.verticalGradient(listOf(NeonMagenta, NeonCyan)),
                start = Offset(sweepX, topPad),
                end = Offset(sweepX, topPad + plotH),
                strokeWidth = 3.5f
            )
        }
    }
}

@Composable
fun CarCabinStageCanvas(
    channels: List<ChannelCalibration>,
    selectedChannel: SpeakerChannel,
    sweetSpot: SweetSpotMode,
    isScanning: Boolean,
    scanningChannelLabel: String,
    onSelectChannel: (SpeakerChannel) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val infinite = rememberInfiniteTransition(label = "stage_pulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "pulse"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(channels) {
                detectTapGestures { tapOffset ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val nearest = channels.minByOrNull { ch ->
                        val cx = ch.channel.cabinX * w
                        val cy = ch.channel.cabinY * h
                        (cx - tapOffset.x).pow(2) + (cy - tapOffset.y).pow(2)
                    }
                    if (nearest != null) {
                        onSelectChannel(nearest.channel)
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        if (w < 64f || h < 64f) return@Canvas

        // Top-down futuristic car chassis silhouette
        val chassisLeft = w * 0.12f
        val chassisTop = h * 0.06f
        val chassisW = w * 0.76f
        val chassisH = h * 0.88f

        drawRoundRect(
            color = Color(0xFF0E1626),
            topLeft = Offset(chassisLeft, chassisTop),
            size = Size(chassisW, chassisH),
            cornerRadius = CornerRadius(w * 0.16f, h * 0.14f)
        )
        drawRoundRect(
            color = Color(0xFF283A5A),
            topLeft = Offset(chassisLeft, chassisTop),
            size = Size(chassisW, chassisH),
            cornerRadius = CornerRadius(w * 0.16f, h * 0.14f),
            style = Stroke(width = 3f)
        )

        // Windshield & Cabin Glass Outline
        drawRoundRect(
            color = Color(0xFF17243D),
            topLeft = Offset(w * 0.21f, h * 0.18f),
            size = Size(w * 0.58f, h * 0.62f),
            cornerRadius = CornerRadius(w * 0.08f, h * 0.08f),
            style = Stroke(width = 2f)
        )

        // Sweet spot coordinates
        val spotX = when (sweetSpot) {
            SweetSpotMode.DRIVER -> w * 0.36f
            SweetSpotMode.FRONT_PAIR -> w * 0.50f
            SweetSpotMode.ALL_CABIN -> w * 0.50f
        }
        val spotY = when (sweetSpot) {
            SweetSpotMode.DRIVER -> h * 0.42f
            SweetSpotMode.FRONT_PAIR -> h * 0.42f
            SweetSpotMode.ALL_CABIN -> h * 0.50f
        }

        // Concentric alignment target rings at sweet spot
        drawCircle(
            color = NeonLime.copy(alpha = (1f - pulse) * 0.45f),
            radius = 16f + pulse * 54f,
            center = Offset(spotX, spotY),
            style = Stroke(width = 2f)
        )
        drawCircle(
            color = NeonLime.copy(alpha = 0.85f),
            radius = 9f,
            center = Offset(spotX, spotY)
        )

        // Draw acoustic alignment rays + speaker nodes
        channels.forEach { ch ->
            val cx = ch.channel.cabinX * w
            val cy = ch.channel.cabinY * h
            val isSelected = ch.channel == selectedChannel
            val nodeColor = when {
                !ch.detected -> Color(0xFF3E4B63)
                ch.channel == SpeakerChannel.SUBWOOFER -> NeonMagenta
                isSelected -> NeonCyan
                else -> Color(0xFF56CCF2)
            }

            if (ch.detected) {
                drawLine(
                    color = nodeColor.copy(alpha = if (isSelected) 0.55f else 0.18f),
                    start = Offset(cx, cy),
                    end = Offset(spotX, spotY),
                    strokeWidth = if (isSelected) 2.5f else 1.2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
            }

            if (isSelected || (isScanning && scanningChannelLabel == ch.channel.displayName)) {
                drawCircle(
                    color = nodeColor.copy(alpha = (1f - pulse) * 0.5f),
                    radius = 22f + pulse * 24f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.5f)
                )
            }

            drawCircle(
                color = Color(0xFF080D18),
                radius = 22f,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = nodeColor,
                radius = 22f,
                center = Offset(cx, cy),
                style = Stroke(width = if (isSelected) 3.5f else 2f)
            )
            val labelLayout = textMeasurer.measure(
                text = ch.channel.shortLabel,
                style = TextStyle(
                    color = if (ch.detected) Color.White else Color(0xFF6B778E),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFamily
                )
            )
            drawText(
                textLayoutResult = labelLayout,
                topLeft = Offset(
                    (cx - labelLayout.size.width / 2f).coerceIn(0f, (w - labelLayout.size.width).coerceAtLeast(0f)),
                    (cy - labelLayout.size.height / 2f).coerceIn(0f, (h - labelLayout.size.height).coerceAtLeast(0f))
                )
            )
            if (ch.detected) {
                val delayLayout = textMeasurer.measure(
                    text = "${"%.2f".format(ch.delayMs)}ms",
                    style = TextStyle(
                        color = nodeColor,
                        fontSize = 8.sp,
                        fontFamily = JetBrainsMonoFamily
                    )
                )
                drawText(
                    textLayoutResult = delayLayout,
                    topLeft = Offset(
                        (cx - delayLayout.size.width / 2f).coerceIn(0f, (w - delayLayout.size.width).coerceAtLeast(0f)),
                        (cy + 25f).coerceIn(0f, (h - delayLayout.size.height).coerceAtLeast(0f))
                    )
                )
            }
        }
    }
}

@Composable
fun HarmonicOvertoneCanvas(
    harmonics: List<Float>,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val labels = listOf("1st (F0)", "2nd Even", "3rd Odd", "4th Even", "5th Odd")
    val animLevels = harmonics.mapIndexed { idx, target ->
        animateFloatAsState(
            targetValue = target.coerceIn(0.02f, 1f),
            animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
            label = "harm_bar_$idx"
        ).value
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w < 64f || h < 64f) return@Canvas
        val slotW = w / animLevels.size.coerceAtLeast(1)
        val barW = slotW * 0.48f
        val topPad = 14f
        val botPad = 24f
        val plotH = (h - topPad - botPad).coerceAtLeast(10f)

        animLevels.forEachIndexed { idx, level ->
            val x = idx * slotW + (slotW - barW) / 2f
            val barH = level.coerceIn(0.02f, 1f) * plotH
            val y = topPad + plotH - barH
            val color = when (idx) {
                0 -> NeonCyan
                1, 3 -> NeonAmber
                else -> NeonMagenta
            }
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(color, color.copy(alpha = 0.25f))),
                topLeft = Offset(x, y),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(6f, 6f)
            )
            val layout = textMeasurer.measure(
                text = labels.getOrElse(idx) { "" },
                style = TextStyle(
                    color = Color(0xFF9FB0CC),
                    fontSize = 8.sp,
                    fontFamily = JetBrainsMonoFamily
                )
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    (x + barW / 2f - layout.size.width / 2f).coerceIn(0f, (w - layout.size.width).coerceAtLeast(0f)),
                    (topPad + plotH + 4f).coerceIn(0f, (h - layout.size.height).coerceAtLeast(0f))
                )
            )
        }
    }
}
