package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.DspMathEngine
import com.example.audio.LiveMicTelemetry
import com.example.model.RewPlotMode
import com.example.model.StoredMeasurement
import com.example.model.TargetCurveType
import com.example.ui.components.RewSpectrumCanvas
import com.example.ui.components.StudioCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.viewmodel.AiAnalysisState
import com.example.viewmodel.ApexTuneViewModel
import com.example.viewmodel.CloudUiState
import com.example.viewmodel.DspWorkbenchState

@Composable
fun RewAnalyzerScreen(
    workbench: DspWorkbenchState,
    micTelemetry: LiveMicTelemetry,
    aiState: AiAnalysisState,
    measurementsState: CloudUiState<List<StoredMeasurement>>,
    viewModel: ApexTuneViewModel,
    onRequestMicAndStart: () -> Unit
) {
    val activeChannel = workbench.channels.first { it.channel == workbench.selectedChannel }
    val eqTransferDb = remember(activeChannel) {
        DspMathEngine.computeChannelTransferDb(activeChannel, workbench.measurement.freqsHz)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live Phone Mic RTA & Cabin Noise Detection
        item {
            StudioCard(accentColor = if (micTelemetry.isListening) NeonLime.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Live Mic RTA & Cabin Noise Detector", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = micTelemetry.noiseAlert,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (micTelemetry.isListening) NeonLime else NeonAmber
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            if (micTelemetry.isListening) viewModel.audioEngine.stopMicRta()
                            else onRequestMicAndStart()
                        },
                        modifier = Modifier.testTag("toggle_mic_rta_button")
                    ) {
                        Icon(
                            imageVector = if (micTelemetry.isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = "Toggle Microphone RTA",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (micTelemetry.isListening) "Stop Mic" else "Start Mic")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryPill("SPL", "${micTelemetry.liveSplDb} dB", NeonCyan)
                    TelemetryPill("NOISE FLOOR", "${micTelemetry.noiseFloorDb} dBFS", NeonAmber)
                    TelemetryPill("PEAK", "${micTelemetry.peakFreqHz.toInt()} Hz", NeonMagenta)
                }
            }
        }

        // 2. REW Room Acoustics Measurement & Plot Canvas
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("REW Cabin Acoustic Analyzer", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "THD: ${workbench.measurement.thdPercent}% · Resonance: ${workbench.measurement.peakResonanceHz.toInt()} Hz",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonCyan
                        )
                    }
                    TelemetryPill(
                        label = "SOURCE",
                        value = if (workbench.measurement.fromLiveMic) "MIC RTA" else "SWEEP",
                        accent = NeonViolet
                    )
                }

                // Plot Mode Switcher
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RewPlotMode.entries.forEach { mode ->
                        FilterChip(
                            selected = workbench.plotMode == mode,
                            onClick = { viewModel.selectPlotMode(mode) },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonCyan.copy(alpha = 0.2f),
                                selectedLabelColor = NeonCyan
                            )
                        )
                    }
                }

                // Multi-Trace REW Canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(235.dp)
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
                        plotMode = workbench.plotMode,
                        peakHoldDb = micTelemetry.peakHoldDb,
                        showRtaBars = micTelemetry.isListening,
                        sweepProgress = workbench.sweepProgress,
                        isSweeping = workbench.isSweepingRew
                    )
                }

                // Legend Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    LegendDot("Measured", NeonCyan)
                    LegendDot("Target Curve", NeonMagenta)
                    LegendDot("Active EQ", NeonLime)
                }

                AnimatedVisibility(visible = workbench.isSweepingRew) {
                    LinearProgressIndicator(
                        progress = { workbench.sweepProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = NeonMagenta
                    )
                }

                // Target House Curve Chips
                Text("TARGET HOUSE CURVE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TargetCurveType.entries.forEach { tc ->
                        FilterChip(
                            selected = workbench.targetCurve == tc,
                            onClick = { viewModel.selectTargetCurve(tc) },
                            label = { Text(tc.title, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonMagenta.copy(alpha = 0.2f),
                                selectedLabelColor = NeonMagenta
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.runRewAcousticSweep() },
                        enabled = !workbench.isSweepingRew,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color(0xFF001C20)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("run_rew_sweep_button")
                    ) {
                        Icon(Icons.Rounded.Waves, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Run REW Sweep", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { viewModel.generateAutoEqCurve() },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonLime, contentColor = Color(0xFF062100)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("rew_auto_eq_button")
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Auto-EQ", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 3. Full Car System Analysis & AI Calibration Recommendations
        item {
            StudioCard(accentColor = NeonMagenta.copy(alpha = 0.5f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = "AI Engineer", tint = NeonMagenta)
                        Column {
                            Text("Car System Full Acoustic Analysis", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Analyzes head unit, speakers, cabin noise & spectrum",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Button(
                    onClick = { viewModel.analyzeCarSystemWithAi() },
                    enabled = aiState !is AiAnalysisState.Analyzing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonMagenta,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("ai_analyze_car_system_button")
                ) {
                    if (aiState is AiAnalysisState.Analyzing) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Analyzing Car Acoustic Signature...")
                    } else {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Analyze Connected System & Recommend Calibration", fontWeight = FontWeight.Bold)
                    }
                }

                when (aiState) {
                    is AiAnalysisState.Ready -> {
                        val rec = aiState.recommendation
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.background)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Acoustic Health Score", style = MaterialTheme.typography.titleSmall, color = NeonCyan)
                                TelemetryPill("SCORE", "${rec.healthScore}/100", if (rec.healthScore >= 75) NeonLime else NeonAmber)
                            }
                            Text(rec.diagnosisSummary, style = MaterialTheme.typography.bodyMedium)
                            AdviceRow("Speakers", rec.speakerStrategy)
                            AdviceRow("Crossover", rec.crossoverAdvice)
                            AdviceRow("Time Align", rec.timeAlignmentNotes)
                            AdviceRow("Dynamics", rec.compressorAdvice)
                            AdviceRow("Saturation", rec.saturationAdvice)

                            Button(
                                onClick = { viewModel.applyAiRecommendation(rec) },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonLime, contentColor = Color(0xFF062100)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apply_ai_calibration_button")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Apply Recommended Calibration", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    is AiAnalysisState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = aiState.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    else -> Unit
                }
            }
        }

        // 4. Stored Acoustic Measurement History
        if (measurementsState is CloudUiState.Success && measurementsState.data.isNotEmpty()) {
            item {
                Text(
                    "CLOUD REW SWEEP LOGS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(measurementsState.data.take(5), key = { it.id }) { m ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                        .padding(vertical = 2.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${m.deviceName} · ${m.detectedSpeakers}ch · Peak ${m.peakResonanceHz.toInt()}Hz · Floor ${m.noiseFloorDb.toInt()}dBFS",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AdviceRow(title: String, detail: String) {
    if (detail.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = NeonAmber)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
