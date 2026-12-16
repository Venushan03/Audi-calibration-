package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.MediaPlayerState
import com.example.data.EngineSettings
import com.example.model.AudioTransport
import com.example.model.ConnectedAudioDevice
import com.example.model.SignalGeneratorMode
import com.example.model.SpeakerChannel
import com.example.model.VisualizerBarStyle
import com.example.ui.components.CarCabinStageCanvas
import com.example.ui.components.ProFaderBar
import com.example.ui.components.ProRotaryKnob
import com.example.ui.components.SongVisualizerCanvas
import com.example.ui.components.StudioCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCoralRed
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.viewmodel.ApexTuneViewModel
import com.example.viewmodel.DspWorkbenchState
import com.example.viewmodel.SweetSpotMode

@Composable
fun StageConnectScreen(
    workbench: DspWorkbenchState,
    engineSettings: EngineSettings,
    cacheUsedBytes: Long,
    devices: List<ConnectedAudioDevice>,
    activeDevice: ConnectedAudioDevice?,
    mediaState: MediaPlayerState,
    activeSignalMode: SignalGeneratorMode,
    measuredLatencyMs: Float,
    dspHardwareApplied: Boolean,
    viewModel: ApexTuneViewModel,
    onRequestBtPermission: () -> Unit
) {
    val selectedCal = workbench.channels.first { it.channel == workbench.selectedChannel }
    val detectedChannels = workbench.channels.filter { it.detected }
    val detectedCount = detectedChannels.size
    val hasSub = detectedChannels.any { it.channel == SpeakerChannel.SUBWOOFER }
    val fullRangeCount = detectedCount - if (hasSub) 1 else 0

    val animatedProgress by animateFloatAsState(
        targetValue = if (mediaState.durationSec > 0) mediaState.positionSec.toFloat() / mediaState.durationSec else 0f,
        animationSpec = tween(250),
        label = "song_progress"
    )

    var showResetDefaultsDialog by remember { mutableStateOf(false) }

    if (showResetDefaultsDialog) {
        AlertDialog(
            onDismissRequest = { showResetDefaultsDialog = false },
            title = { Text("Reset All Calibration Settings?") },
            text = {
                Text(
                    "This restores all speaker EQ bands, crossovers, time alignment delays, compressor bands, harmonic saturation, limiter, and vocal autotune back to factory defaults.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDefaultsDialog = false
                        viewModel.resetAllCalibrationToDefaults()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonCoralRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_reset_defaults_button")
                ) {
                    Text("Reset Defaults", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetDefaultsDialog = false },
                    modifier = Modifier.testTag("cancel_reset_defaults_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (workbench.lastUploadReport != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissUploadReport() },
            title = { Text("Car DSP Calibration Synced") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Live DynamicsProcessing EQ active on device stream and REW biquad package ready for head unit:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                    ) {
                        LazyColumn(modifier = Modifier.padding(10.dp)) {
                            item {
                                Text(
                                    text = workbench.lastUploadReport,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonCyan
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissUploadReport() }) {
                    Text("Done", color = NeonCyan)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. Master App & Background DSP Engine ON/OFF + Dashboard Reset Defaults
        item {
            val activeAccent = if (workbench.dspMasterEnabled) NeonLime else NeonAmber
            StudioCard(accentColor = activeAccent.copy(alpha = 0.55f)) {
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
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(activeAccent.copy(alpha = 0.16f))
                                .border(1.5.dp, activeAccent, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PowerSettingsNew,
                                contentDescription = "Master DSP Power",
                                tint = activeAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (workbench.dspMasterEnabled) "App & DSP Engine: ON" else "App & DSP Engine: OFF",
                                style = MaterialTheme.typography.titleSmall,
                                color = activeAccent,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (workbench.dspMasterEnabled)
                                    "Runs in background while minimized • Switch OFF to stop"
                                else
                                    "Background & audio stopped • Saved setup preserved",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = workbench.dspMasterEnabled,
                        onCheckedChange = { viewModel.setDspMasterEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF042200),
                            checkedTrackColor = NeonLime,
                            uncheckedThumbColor = NeonAmber,
                            uncheckedTrackColor = MaterialTheme.colorScheme.background
                        ),
                        modifier = Modifier.testTag("master_dsp_all_settings_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryPill(
                        label = "BG",
                        value = if (workbench.dspMasterEnabled) "RUNNING" else "STOPPED",
                        accent = if (workbench.dspMasterEnabled) NeonLime else NeonCoralRed
                    )
                    OutlinedButton(
                        onClick = { showResetDefaultsDialog = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = NeonAmber
                        ),
                        border = androidx.compose.foundation.BorderStroke(1.dp, NeonAmber.copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("dashboard_reset_defaults_button")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Reset Defaults", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // 1. Car Audio Connection, Player Deck & Animated Song Visualizer
        item {
            StudioCard(accentColor = NeonCyan.copy(alpha = 0.45f)) {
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
                            imageVector = if (activeDevice?.transport == AudioTransport.USB_DAC)
                                Icons.Rounded.Usb else Icons.Rounded.BluetoothAudio,
                            contentDescription = "Audio Routing",
                            tint = NeonCyan,
                            modifier = Modifier.size(26.dp)
                        )
                        Column {
                            Text(
                                text = activeDevice?.name ?: "Car Audio Routing Ready",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${activeDevice?.transport?.label ?: "Select Output"} • ${(activeDevice?.sampleRateHz ?: 48000) / 1000}kHz • ${activeDevice?.channelCount ?: 2}ch",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            onRequestBtPermission()
                            viewModel.audioEngine.refreshDevices()
                        },
                        modifier = Modifier.testTag("refresh_audio_devices_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Scan Audio Devices", tint = NeonCyan)
                    }
                }

                // Telemetry Pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryPill("LATENCY", "${measuredLatencyMs}ms", NeonLime)
                    TelemetryPill(
                        "DSP",
                        when {
                            !workbench.dspMasterEnabled -> "BYPASS"
                            dspHardwareApplied -> "LIVE"
                            else -> "READY"
                        },
                        if (workbench.dspMasterEnabled) NeonCyan else NeonAmber
                    )
                    TelemetryPill(
                        "STAGE",
                        if (workbench.hasCompletedSpeakerScan) "$fullRangeCount.${if (hasSub) 1 else 0}" else "--",
                        if (workbench.hasCompletedSpeakerScan) NeonMagenta else NeonAmber
                    )
                }

                // Output Device Routing Pills (Bluetooth + USB + Aux)
                val outputs = devices.filter { !it.isInputCapable }
                if (outputs.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        outputs.forEach { dev ->
                            val selected = dev.id == activeDevice?.id
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.audioEngine.selectOutputDevice(dev) },
                                label = {
                                    Text(
                                        "${dev.transport.label.substringBefore(" ")} · ${dev.name.take(14)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when (dev.transport) {
                                            AudioTransport.USB_DAC -> Icons.Rounded.Usb
                                            AudioTransport.BLUETOOTH_A2DP, AudioTransport.BLE_AUDIO -> Icons.Rounded.Bluetooth
                                            else -> Icons.Rounded.Speaker
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NeonCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = NeonCyan,
                                    selectedLeadingIconColor = NeonCyan
                                )
                            )
                        }
                    }
                }

                // Song Playback Status + Transport + Visualizer Styles
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mediaState.trackTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (mediaState.isPlaying) NeonCyan else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = mediaState.trackSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${formatTime(mediaState.positionSec)} / ${formatTime(mediaState.durationSec)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonLime
                            )
                        }

                        // Animated Song Play Visualizer Canvas
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF070C16))
                                .border(1.dp, Color(0xFF1D2B44), RoundedCornerShape(10.dp))
                        ) {
                            SongVisualizerCanvas(
                                bars = mediaState.visualizerBars,
                                style = workbench.visualizerStyle,
                                isPlaying = mediaState.isPlaying || activeSignalMode != SignalGeneratorMode.OFF,
                                dspMasterEnabled = workbench.dspMasterEnabled
                            )
                        }

                        LinearProgressIndicator(
                            progress = { animatedProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = NeonCyan,
                            trackColor = Color(0xFF192438)
                        )

                        // Visualizer Bar Style Selector Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = NeonViolet, modifier = Modifier.size(16.dp))
                            VisualizerBarStyle.entries.forEach { barStyle ->
                                FilterChip(
                                    selected = workbench.visualizerStyle == barStyle,
                                    onClick = { viewModel.setVisualizerStyle(barStyle) },
                                    label = { Text(barStyle.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = NeonViolet.copy(alpha = 0.24f),
                                        selectedLabelColor = NeonViolet
                                    )
                                )
                            }
                        }

                        // Media Play/Pause/Prev/Next/Volume Controls
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { viewModel.previousMediaTrack() },
                                modifier = Modifier.testTag("car_media_prev")
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous Track")
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (mediaState.isPlaying) NeonLime.copy(alpha = 0.2f) else NeonCyan.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .border(1.dp, if (mediaState.isPlaying) NeonLime else NeonCyan, CircleShape)
                            ) {
                                IconButton(
                                    onClick = { viewModel.toggleMediaPlayPause() },
                                    modifier = Modifier.testTag("car_media_play_pause")
                                ) {
                                    Icon(
                                        imageVector = if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (mediaState.isPlaying) "Pause Audio" else "Play Audio",
                                        tint = if (mediaState.isPlaying) NeonLime else NeonCyan
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.nextMediaTrack() },
                                modifier = Modifier.testTag("car_media_next")
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next Track")
                            }
                            IconButton(
                                onClick = { viewModel.audioEngine.adjustHeadUnitVolume(false) },
                                modifier = Modifier.testTag("car_vol_down")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeDown, contentDescription = "Volume Down")
                            }
                            IconButton(
                                onClick = { viewModel.audioEngine.adjustHeadUnitVolume(true) },
                                modifier = Modifier.testTag("car_vol_up")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Volume Up")
                            }
                        }
                    }
                }

                // Low-Latency Calibration Reference Signal Generator
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "LOW-LATENCY REFERENCE TEST SIGNAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SignalGeneratorMode.entries.forEach { mode ->
                            val isRunning = activeSignalMode == mode && mode != SignalGeneratorMode.OFF
                            FilterChip(
                                selected = activeSignalMode == mode,
                                onClick = { viewModel.startTestSignal(mode) },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                                leadingIcon = if (isRunning) {
                                    { Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (mode == SignalGeneratorMode.OFF)
                                        MaterialTheme.colorScheme.surface else NeonMagenta.copy(alpha = 0.22f),
                                    selectedLabelColor = if (mode == SignalGeneratorMode.OFF)
                                        MaterialTheme.colorScheme.onSurfaceVariant else NeonMagenta
                                )
                            )
                        }
                    }
                }
            }
        }

        // 2. Interactive Car Cabin Soundstage & Auto Speaker/Subwoofer Detection (Short Detect Pill + Count Revealed After Scan)
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Cabin Soundstage & Driver Map", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (workbench.hasCompletedSpeakerScan)
                                "$detectedCount speakers found (${if (hasSub) "$fullRangeCount Door + 1 Sub" else "$detectedCount Full-Range"})"
                            else
                                "Tap Detect to scan connected speakers",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (workbench.hasCompletedSpeakerScan) NeonLime else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    FilledTonalButton(
                        onClick = { viewModel.autoDetectSpeakers() },
                        enabled = !workbench.isScanningSpeakers,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = NeonCyan.copy(alpha = 0.16f),
                            contentColor = NeonCyan
                        ),
                        modifier = Modifier.testTag("auto_detect_speakers_button")
                    ) {
                        Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Detect", maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold)
                    }
                }

                AnimatedVisibility(visible = workbench.isScanningSpeakers) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Pinging ${workbench.scanningChannelLabel}...",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonCyan
                        )
                        LinearProgressIndicator(
                            progress = { workbench.scanProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = NeonCyan
                        )
                    }
                }

                // Detected speaker badges revealed strictly after Auto-Detect scan completes
                AnimatedVisibility(visible = workbench.hasCompletedSpeakerScan && !workbench.isScanningSpeakers) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        detectedChannels.forEach { ch ->
                            TelemetryPill(
                                label = ch.channel.shortLabel,
                                value = "${ch.resonantHz.toInt()}Hz",
                                accent = if (ch.channel == SpeakerChannel.SUBWOOFER) NeonMagenta else NeonLime
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(265.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                ) {
                    CarCabinStageCanvas(
                        channels = workbench.channels,
                        selectedChannel = workbench.selectedChannel,
                        sweetSpot = workbench.sweetSpot,
                        isScanning = workbench.isScanningSpeakers,
                        scanningChannelLabel = workbench.scanningChannelLabel,
                        onSelectChannel = { viewModel.selectChannel(it) }
                    )
                }

                // Sweet-spot listening focus pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SweetSpotMode.entries.forEach { spot ->
                        FilterChip(
                            selected = workbench.sweetSpot == spot,
                            onClick = { viewModel.updateSweetSpot(spot) },
                            label = { Text(spot.label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                            modifier = Modifier.weight(1f),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonLime.copy(alpha = 0.18f),
                                selectedLabelColor = NeonLime
                            )
                        )
                    }
                }
            }
        }

        // 3. Rotary Console Knobs + Animated Time Alignment Bar + Upload
        item {
            StudioCard {
                Text("Pro Stage Knobs & Time Alignment", style = MaterialTheme.typography.titleMedium)

                // Interactive Animated Rotary Knobs Deck
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ProRotaryKnob(
                        label = "Master Gain",
                        value = workbench.masterGainDb,
                        valueRange = -12f..6f,
                        formattedValue = "${if (workbench.masterGainDb >= 0) "+" else ""}${"%.1f".format(workbench.masterGainDb)}dB",
                        onValueChange = { viewModel.updateMasterGain(it) },
                        accentColor = NeonCyan,
                        defaultValue = -1.0f
                    )
                    ProRotaryKnob(
                        label = "Sub Harmonic",
                        value = workbench.saturation.subHarmonicBoostDb,
                        valueRange = 0f..10f,
                        formattedValue = "+${"%.1f".format(workbench.saturation.subHarmonicBoostDb)}dB",
                        onValueChange = { v -> viewModel.updateSaturation { it.copy(subHarmonicBoostDb = ((v * 10f).toInt()) / 10f) } },
                        accentColor = NeonMagenta,
                        defaultValue = 2.0f
                    )
                    ProRotaryKnob(
                        label = "Stage Width",
                        value = workbench.limiter.stereoWidthPercent,
                        valueRange = 75f..145f,
                        formattedValue = "${workbench.limiter.stereoWidthPercent.toInt()}%",
                        onValueChange = { v -> viewModel.updateLimiter { it.copy(stereoWidthPercent = v) } },
                        accentColor = NeonLime,
                        defaultValue = 108f
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Time Alignment · ${selectedCal.channel.displayName}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Delay: ${"%.2f".format(selectedCal.delayMs)} ms · Fs: ${selectedCal.resonantHz.toInt()} Hz",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonCyan
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Active", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.width(6.dp))
                        Switch(
                            checked = selectedCal.detected,
                            onCheckedChange = { viewModel.updateChannelDetected(selectedCal.channel, it) }
                        )
                    }
                }

                ProFaderBar(
                    label = "Distance to Sweet Spot",
                    valueText = "${selectedCal.distanceCm.toInt()} cm (${"%.1f".format(selectedCal.distanceCm / 2.54f)} in)",
                    value = selectedCal.distanceCm,
                    valueRange = 40f..320f,
                    onValueChange = { viewModel.updateChannelDistance(selectedCal.channel, it) },
                    accentColor = NeonCyan
                )

                // Delay summary grid
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    workbench.channels.filter { it.detected }.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { ch ->
                                val isSel = ch.channel == workbench.selectedChannel
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSel) NeonCyan.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
                                    modifier = Modifier
                                        .weight(1f)
                                        .border(
                                            1.dp,
                                            if (isSel) NeonCyan else MaterialTheme.colorScheme.outline,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { viewModel.selectChannel(ch.channel) }
                                        .padding(10.dp)
                                ) {
                                    Column {
                                        Text(
                                            ch.channel.shortLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isSel) NeonCyan else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            "${"%.2f".format(ch.delayMs)} ms",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "${ch.distanceCm.toInt()} cm",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = workbench.isUploadingToCar) {
                    LinearProgressIndicator(
                        progress = { workbench.uploadProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = NeonLime
                    )
                }

                Button(
                    onClick = { viewModel.uploadCalibrationToCarDsp() },
                    enabled = !workbench.isUploadingToCar,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonCyan,
                        contentColor = Color(0xFF001C20)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("upload_to_car_dsp_button")
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Upload & Apply Calibration to Car DSP", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 4. Dashboard Cache Memory & Clear Cache Strip (Calibration Persists Across Close)
        item {
            val usedMb = cacheUsedBytes / (1024f * 1024f)
            StudioCard(accentColor = NeonViolet.copy(alpha = 0.45f)) {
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
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = NeonViolet)
                        Column {
                            Text("DSP Cache & Persistent Memory", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "EQ & calibration auto-saved · Sweep cache ${"%.2f".format(usedMb)}/${engineSettings.cacheBudgetMb} MB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.clearCache() },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("dashboard_clear_cache_button")
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear Cache", maxLines = 1, softWrap = false)
                    }
                }
                LinearProgressIndicator(
                    progress = { (usedMb / engineSettings.cacheBudgetMb.coerceAtLeast(1)).coerceIn(0.02f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = NeonViolet
                )
            }
        }
    }
}

private fun formatTime(totalSeconds: Int): String {
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return "%d:%02d".format(mins, secs)
}
