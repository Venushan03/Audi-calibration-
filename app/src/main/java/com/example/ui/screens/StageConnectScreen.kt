package com.example.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AudioTransport
import com.example.model.ConnectedAudioDevice
import com.example.model.SignalGeneratorMode
import com.example.model.SpeakerChannel
import com.example.ui.components.CarCabinStageCanvas
import com.example.ui.components.StudioCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NeonMagenta
import com.example.viewmodel.ApexTuneViewModel
import com.example.viewmodel.DspWorkbenchState
import com.example.viewmodel.SweetSpotMode

@Composable
fun StageConnectScreen(
    workbench: DspWorkbenchState,
    devices: List<ConnectedAudioDevice>,
    activeDevice: ConnectedAudioDevice?,
    activeSignalMode: SignalGeneratorMode,
    measuredLatencyMs: Float,
    dspHardwareApplied: Boolean,
    viewModel: ApexTuneViewModel,
    onRequestBtPermission: () -> Unit
) {
    val selectedCal = workbench.channels.first { it.channel == workbench.selectedChannel }
    val detectedCount = workbench.channels.count { it.detected }
    val hasSub = workbench.channels.any { it.channel == SpeakerChannel.SUBWOOFER && it.detected }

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
        // 1. Car Audio Connection & Routing Card
        item {
            StudioCard(accentColor = NeonCyan.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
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
                                style = MaterialTheme.typography.titleMedium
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
                    TelemetryPill("DSP", if (dspHardwareApplied) "LIVE" else "READY", NeonCyan)
                    TelemetryPill("STAGE", "${detectedCount - if (hasSub) 1 else 0}.${if (hasSub) 1 else 0}", NeonMagenta)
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
                                        style = MaterialTheme.typography.labelMedium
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

                // Head Unit Media Playback & Volume Transport Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.audioEngine.sendMediaTransportKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) },
                        modifier = Modifier.testTag("car_media_prev")
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous Track")
                    }
                    IconButton(
                        onClick = { viewModel.audioEngine.sendMediaTransportKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) },
                        modifier = Modifier.testTag("car_media_play_pause")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play or Pause Car Audio", tint = NeonCyan)
                    }
                    IconButton(
                        onClick = { viewModel.audioEngine.sendMediaTransportKey(KeyEvent.KEYCODE_MEDIA_NEXT) },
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
                                onClick = {
                                    if (mode == SignalGeneratorMode.OFF) viewModel.audioEngine.stopTestSignal()
                                    else viewModel.audioEngine.startTestSignal(mode)
                                },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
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

        // 2. Interactive Car Cabin Soundstage & Auto Speaker/Subwoofer Detection
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Cabin Soundstage & Driver Map", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Tap any speaker to calibrate · $detectedCount active drivers",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = { viewModel.autoDetectSpeakers() },
                        enabled = !workbench.isScanningSpeakers,
                        modifier = Modifier.testTag("auto_detect_speakers_button")
                    ) {
                        Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Auto-Detect")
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

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(270.dp)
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
                            label = { Text(spot.label, style = MaterialTheme.typography.labelMedium) },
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

        // 3. Time Alignment & Selected Speaker Quick Calibration
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Time Alignment · ${selectedCal.channel.displayName}",
                            style = MaterialTheme.typography.titleMedium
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

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Distance to Sweet Spot", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${selectedCal.distanceCm.toInt()} cm (${"%.1f".format(selectedCal.distanceCm / 2.54f)} in)",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonAmber
                        )
                    }
                    Slider(
                        value = selectedCal.distanceCm,
                        onValueChange = { viewModel.updateChannelDistance(selectedCal.channel, it) },
                        valueRange = 40f..320f,
                        colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonCyan)
                    )
                }

                // Delay summary grid for all active speakers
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
    }
}
