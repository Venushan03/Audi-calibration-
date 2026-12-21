package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MasterBassToneConfig
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

@Composable
fun MasterToneCurveCanvas(
    config: MasterBassToneConfig,
    phase: Float,
    liveEnergy: Float,
    modifier: Modifier = Modifier
) {
    val measurer = rememberTextMeasurer()
    val boostDb = if (config.masterEnabled && config.bassBoosterEnabled) {
        (config.bassBoosterGainPercent / 100f) * 6.5f
    } else 0f

    val deep = if (config.masterEnabled && config.deepBassEnabled) config.deepBassDb else 0f
    val sub = if (config.masterEnabled && config.subBassEnabled) config.subBassDb else 0f
    val bass = if (config.masterEnabled && config.bassEnabled) config.bassDb else 0f
    val punch = if (config.masterEnabled && config.punchBassEnabled) config.punchBassDb else 0f
    val mid = if (config.masterEnabled && config.midEnabled) config.midDb else 0f
    val vocal = if (config.masterEnabled && config.vocalEnabled) config.vocalDb else 0f
    val treble = if (config.masterEnabled && config.trebleEnabled) config.trebleDb else 0f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(142.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(
                1.dp,
                if (config.masterEnabled) NeonCyan.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline,
                RoundedCornerShape(14.dp)
            )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            val w = size.width
            val h = size.height
            val plotBottom = h - 18f
            val zeroY = plotBottom * 0.54f

            // Subtle reference grid
            listOf(0.15f, 0.54f, 0.90f).forEachIndexed { idx, frac ->
                val y = plotBottom * frac
                drawLine(
                    color = if (idx == 1) Color(0xFF33476A) else Color(0xFF19243A),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = if (idx == 1) 1.5f else 1f
                )
            }

            // Animated dancing FFT glow bars behind the curve
            val barCount = 32
            val barW = (w / barCount) * 0.55f
            for (i in 0 until barCount) {
                val t = i / (barCount - 1f)
                val env = computeMasterCurveDb(t, deep, sub, bass, punch, mid, vocal, treble, boostDb)
                val ripple = abs(sin(phase * 2f * PI.toFloat() * 1.5f + i * 0.45f))
                val normH = (((env + 10f) / 26f).coerceIn(0.06f, 1f) * (0.45f + liveEnergy * 0.4f + ripple * 0.25f))
                    .coerceIn(0.05f, 0.95f)
                val barTop = plotBottom * (1f - normH)
                val barColor = when {
                    t < 0.30f -> NeonMagenta
                    t < 0.52f -> NeonAmber
                    t < 0.78f -> NeonLime
                    else -> NeonCyan
                }
                drawRoundRect(
                    color = barColor.copy(alpha = if (config.masterEnabled) 0.16f else 0.05f),
                    topLeft = Offset(t * (w - barW), barTop),
                    size = Size(barW, (plotBottom - barTop).coerceAtLeast(2f)),
                    cornerRadius = CornerRadius(3f, 3f)
                )
            }

            // Build live smooth frequency response curve + glowing fill
            val curvePath = Path()
            val fillPath = Path()
            val steps = 72
            for (i in 0..steps) {
                val t = i / steps.toFloat()
                val db = computeMasterCurveDb(t, deep, sub, bass, punch, mid, vocal, treble, boostDb)
                val motion = if (config.masterEnabled) {
                    (0.35f + liveEnergy * 0.8f) * sin(phase * 2f * PI.toFloat() + t * 8f)
                } else 0f
                val y = (zeroY - (db + motion) * (plotBottom / 32f)).coerceIn(6f, plotBottom - 4f)
                val x = t * w
                if (i == 0) {
                    curvePath.moveTo(x, y)
                    fillPath.moveTo(x, plotBottom)
                    fillPath.lineTo(x, y)
                } else {
                    curvePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(w, plotBottom)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        if (config.masterEnabled) NeonCyan.copy(alpha = 0.24f) else Color.Gray.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = plotBottom
                )
            )
            drawPath(
                path = curvePath,
                brush = if (config.masterEnabled) {
                    Brush.horizontalGradient(listOf(NeonMagenta, NeonAmber, NeonLime, NeonCyan))
                } else {
                    Brush.horizontalGradient(listOf(Color(0xFF4A5975), Color(0xFF4A5975)))
                },
                style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Frequency axis labels
            val ticks = listOf(0.03f to "30Hz", 0.22f to "80Hz", 0.36f to "150Hz", 0.56f to "800Hz", 0.74f to "3kHz", 0.90f to "12kHz")
            ticks.forEach { (pos, lbl) ->
                val measured = measurer.measure(
                    text = lbl,
                    style = TextStyle(fontSize = 8.5.sp, color = Color(0xFF8395B8), fontWeight = FontWeight.Medium)
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset((w * pos - measured.size.width / 2f).coerceIn(0f, w - measured.size.width), plotBottom + 4f)
                )
            }
        }
    }
}

private fun computeMasterCurveDb(
    t: Float,
    deep: Float,
    sub: Float,
    bass: Float,
    punch: Float,
    mid: Float,
    vocal: Float,
    treble: Float,
    boosterDb: Float
): Float {
    val gDeep = (deep + boosterDb * 0.65f) * exp(-((t - 0.07f) / 0.07f).let { it * it })
    val gSub = (sub + boosterDb * 0.75f) * exp(-((t - 0.16f) / 0.08f).let { it * it })
    val gBass = (bass + boosterDb * 0.50f) * exp(-((t - 0.26f) / 0.09f).let { it * it })
    val gPunch = punch * exp(-((t - 0.37f) / 0.08f).let { it * it })
    val gMid = mid * exp(-((t - 0.56f) / 0.11f).let { it * it })
    val gVocal = vocal * exp(-((t - 0.73f) / 0.10f).let { it * it })
    val gTreble = treble * exp(-((t - 0.91f) / 0.11f).let { it * it })
    return (gDeep + gSub + gBass + gPunch + gMid + gVocal + gTreble).coerceIn(-12f, 16f)
}

@Composable
fun MasterToneBarRow(
    title: String,
    freqBadge: String,
    subtitle: String,
    valueDb: Float,
    enabled: Boolean,
    masterEnabled: Boolean,
    accentColor: Color,
    phase: Float,
    liveEnergy: Float,
    switchTestTag: String,
    onToggle: (Boolean) -> Unit,
    onValueChange: (Float) -> Unit
) {
    val active = masterEnabled && enabled
    val animStrength by animateFloatAsState(
        targetValue = if (active) ((valueDb + 12f) / 24f).coerceIn(0.05f, 1f) else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "bar_strength_$title"
    )
    val dbLabel = if (valueDb >= 0f) "+${"%.1f".format(valueDb)} dB" else "${"%.1f".format(valueDb)} dB"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (masterEnabled) 1f else 0.6f)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(
                1.dp,
                if (active) accentColor.copy(alpha = 0.42f) else MaterialTheme.colorScheme.outline,
                RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) accentColor.copy(alpha = 0.18f) else Color(0xFF1A2438)
                ) {
                    Text(
                        text = freqBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (active) accentColor else Color(0xFF42506A))
                        )
                    }
                    Text(
                        text = if (enabled) subtitle else "Bypassed (OFF)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag(switchTestTag)
            )
        }

        AnimatedVisibility(
            visible = enabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ProFaderBar(
                    label = "Level",
                    valueText = dbLabel,
                    value = valueDb,
                    valueRange = -12f..12f,
                    onValueChange = onValueChange,
                    centerDetentValue = 0f,
                    accentColor = accentColor
                )

                // Live animated pulse meter strip
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                ) {
                    val w = size.width
                    val h = size.height
                    drawRect(color = Color(0xFF141E32), size = Size(w, h))
                    val pulse = 0.72f + 0.28f * sin(phase * 2f * PI.toFloat() * 2f + title.length)
                    val meterW = (w * animStrength * (0.65f + liveEnergy * 0.35f) * pulse).coerceIn(4f, w)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(listOf(accentColor.copy(alpha = 0.45f), accentColor, Color.White.copy(alpha = 0.85f))),
                        size = Size(meterW, h),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                }
            }
        }
    }
}

@Composable
fun BassBoosterPulseBackdrop(
    enabled: Boolean,
    boostPercent: Float,
    phase: Float,
    liveEnergy: Float,
    content: @Composable () -> Unit
) {
    val intensity = if (enabled) (boostPercent / 100f).coerceIn(0f, 1f) else 0f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f - 10f
            val maxR = minOf(cx, cy) * 0.96f

            if (enabled) {
                // Expanding concentric neon bass shockwave rings
                for (rIdx in 0..2) {
                    val ringProg = (phase * (1f + intensity * 0.6f) + rIdx * 0.33f) % 1f
                    val radius = maxR * (0.42f + ringProg * 0.56f)
                    val ringAlpha = (1f - ringProg) * (0.18f + intensity * 0.30f) * (0.65f + liveEnergy * 0.35f)
                    drawCircle(
                        color = if (boostPercent > 75f) NeonMagenta.copy(alpha = ringAlpha) else NeonAmber.copy(alpha = ringAlpha),
                        radius = radius,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.5f + (1f - ringProg) * 2.5f)
                    )
                }
            }

            // Ambient radial bass glow core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (boostPercent > 75f) NeonMagenta else NeonAmber).copy(alpha = if (enabled) 0.22f * (0.5f + intensity * 0.5f) else 0.04f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = maxR * 0.9f
                ),
                radius = maxR * 0.9f,
                center = Offset(cx, cy)
            )
        }
        content()
    }
}
