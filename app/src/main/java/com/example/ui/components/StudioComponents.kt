package com.example.ui.components

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.OrbitronFamily
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.outline,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, accentColor, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
fun TelemetryPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.12f),
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = "$label: $value",
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
        }
    }
}

@Composable
fun VenushanAnimatedHeader(
    modifier: Modifier = Modifier
) {
    val letters = remember { listOf("V", "E", "N", "U", "S", "H", "A", "N") }
    val neonPalette = remember {
        listOf(
            NeonCyan,
            Color(0xFF3BF5C0),
            NeonLime,
            NeonAmber,
            Color(0xFFFF7A45),
            NeonMagenta,
            NeonViolet,
            NeonCyan
        )
    }

    val infiniteTransition = rememberInfiniteTransition(label = "venushan_header_transition")
    val runCycle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "venushan_run_cycle"
    )
    val colorWave by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "venushan_color_wave"
    )

    val density = LocalDensity.current
    val enterOffsetPx = with(density) { 128.dp.toPx() }
    val exitOffsetPx = with(density) { (-26).dp.toPx() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "VENUSHAN" }
            .testTag("header_brand_venushan"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds(),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                letters.forEachIndexed { index, letter ->
                    val enterStart = index * 0.055f
                    val enterSpan = 0.19f
                    val rawEnter = ((runCycle - enterStart) / enterSpan).coerceIn(0f, 1f)
                    val easedEnter = FastOutSlowInEasing.transform(rawEnter)

                    val rawExit = ((runCycle - 0.88f) / 0.12f).coerceIn(0f, 1f)
                    val easedExit = FastOutLinearInEasing.transform(rawExit)

                    val enterAlpha = (rawEnter * 1.45f).coerceIn(0f, 1f)
                    val combinedAlpha = enterAlpha * (1f - easedExit)

                    val palettePos = (index.toFloat() + colorWave * neonPalette.size) % neonPalette.size
                    val firstIdx = palettePos.toInt() % neonPalette.size
                    val nextIdx = (firstIdx + 1) % neonPalette.size
                    val letterColor = lerp(
                        neonPalette[firstIdx],
                        neonPalette[nextIdx],
                        palettePos - palettePos.toInt()
                    )

                    val wavePulse = 1f + 0.06f * sin(
                        (colorWave * 2f * PI - index * 0.55).toFloat()
                    ).coerceAtLeast(0f)

                    Text(
                        text = letter,
                        maxLines = 1,
                        style = TextStyle(
                            fontFamily = OrbitronFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            color = letterColor,
                            shadow = Shadow(
                                color = letterColor.copy(alpha = 0.62f * combinedAlpha),
                                offset = Offset(0f, 0f),
                                blurRadius = 14f
                            )
                        ),
                        modifier = Modifier
                            .clearAndSetSemantics {}
                            .graphicsLayer {
                                translationX = enterOffsetPx * (1f - easedEnter) + exitOffsetPx * easedExit
                                alpha = combinedAlpha
                                val baseScale = 0.85f + 0.15f * easedEnter
                                scaleX = baseScale * wavePulse
                                scaleY = baseScale * wavePulse
                            }
                    )
                }
            }
        }

        // Subtle animated neon underline accent beneath V E N U S H A N
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            NeonCyan.copy(alpha = 0.7f),
                            NeonLime.copy(alpha = 0.55f),
                            NeonMagenta.copy(alpha = 0.55f),
                            Color.Transparent
                        )
                    )
                )
        )
    }
}
