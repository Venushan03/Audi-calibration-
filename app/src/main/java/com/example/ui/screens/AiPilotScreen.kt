package com.example.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.example.data.EngineSettings
import com.example.model.AiConsoleLogEntry
import com.example.model.AiExecutionPlan
import com.example.model.ConnectedAudioDevice
import com.example.ui.components.StudioCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.viewmodel.ApexTuneViewModel
import com.example.viewmodel.DspWorkbenchState

@Composable
fun AiPilotScreen(
    workbench: DspWorkbenchState,
    engineSettings: EngineSettings,
    devices: List<ConnectedAudioDevice>,
    activeDevice: ConnectedAudioDevice?,
    measuredLatencyMs: Float,
    isPlanning: Boolean,
    planError: String?,
    consoleLogs: List<AiConsoleLogEntry>,
    viewModel: ApexTuneViewModel,
    onOpenSettings: () -> Unit
) {
    var commandText by remember { mutableStateOf("") }
    val hasApiKey = engineSettings.geminiApiKey.isNotBlank()
    val detectedCount = workbench.channels.count { it.detected }

    val quickWorkflows = listOf(
        "Full App Pro Calibration (All Tabs)" to "Use full app control to inspect hardware and calibrate EVERY tab: Stage, EQ, Crossovers, Time Alignment, REW Lab, Rack 5 plugins, Compressor, Saturation, Limiter, Vocal Clarity & 3D Spatial, Hi-Res Upscale, Master Bass/Sub/Punch/Deep/Booster/Treble/Mid/Vocal, and Engine buffer/sample rate.",
        "Deep 808 + Master Bass Booster" to "Calibrate Master tab Bass/Subwoofer/Punch/Deep bars, Bass Volume Gain Booster knob with Soft-Clip Guard, subwoofer LPF, Pultec EQP-1A sub boost, and Transient Punch Shaper.",
        "3D Vocal Studio & Autotune Pro" to "Optimize Vocal tab singer clarity, presence, micro-beats focus, Dolby Digital or Auro-3D spatial imaging, vocal autotune scale, and Master vocal/treble presence.",
        "Hi-Res FLAC/WAV Upscale & Rack Polish" to "Enable Hi-Res WAV 32-bit or FLAC 192kHz upscaling, Sinc-128 filter, HF restore, Aural Exciter air sheen, M/S Stereo Imager, and -11 LUFS mastering target."
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Gemini AI Full-Control Engineer Header & Hardware Snapshot
        item {
            StudioCard(accentColor = NeonMagenta.copy(alpha = 0.55f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Engineering, contentDescription = null, tint = NeonMagenta, modifier = Modifier.size(28.dp))
                        Column {
                            Text("Gemini Pro Audio Engineer", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Model: ${engineSettings.geminiModel} · Full App Control",
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonCyan
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("ai_pilot_open_settings_button")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (hasApiKey) "API Key" else "Set Key")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryPill(
                        label = "KEY",
                        value = if (hasApiKey) "READY" else "CONFIGURE IN SETTINGS",
                        accent = if (hasApiKey) NeonLime else NeonAmber
                    )
                    TelemetryPill(
                        label = "GATE",
                        value = if (engineSettings.aiRequirePermissionBeforeAction) "ASK PERMISSION" else "AUTO",
                        accent = NeonMagenta
                    )
                    TelemetryPill(
                        label = "ACCESS",
                        value = if (engineSettings.aiFullAppControlEnabled) "ALL 8 TABS" else "BASIC EQ",
                        accent = if (engineSettings.aiFullAppControlEnabled) NeonLime else NeonAmber
                    )
                    TelemetryPill("DRIVERS", "${detectedCount}ch", NeonCyan)
                }

                // Live Connected Car Hardware Summary
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.BluetoothAudio, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Connected Device: ${activeDevice?.name ?: "Auto-Detect Ready"}",
                                style = MaterialTheme.typography.titleSmall,
                                color = NeonCyan
                            )
                        }
                        Text(
                            text = "${activeDevice?.transport?.label ?: "Audio HAL"} · ${(activeDevice?.sampleRateHz ?: 48000) / 1000}kHz · ${activeDevice?.channelCount ?: 2}ch · ${measuredLatencyMs}ms latency · ${devices.size} total endpoints",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Cabin Floor: ${workbench.measurement.noiseFloorDb} dBFS · Modal Peak: ${workbench.measurement.peakResonanceHz.toInt()} Hz · Target: ${workbench.targetCurve.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonAmber
                        )
                    }
                }

                Button(
                    onClick = {
                        viewModel.requestAiSystemControl(
                            "Full app calibration across ALL tabs: detect connected device and speakers, run REW sweep, tune every speaker's 10-band EQ/crossover/phase/time alignment, tune Rack 5 studio plugins + compressor + saturation + limiter, tune Vocal clarity/micro-beats/3D spatial/autotune, configure Hi-Res FLAC/WAV upscale, tune Master 4-layer Bass + Booster knob + Treble/Mid/Vocal + Soft-Clip guard, optimize Engine sample rate/buffer, and upload to Car DSP."
                        )
                    },
                    enabled = !isPlanning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonMagenta,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("ai_full_auto_calibrate_button")
                ) {
                    if (isPlanning) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Gemini AI Inspecting Hardware & Planning...")
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Auto-Detect & AI Full Car Calibration", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 1b. Full-App AI Control Permission Scope Matrix
        item {
            val fullControl = engineSettings.aiFullAppControlEnabled
            val scopes = listOf(
                "Stage & Speakers",
                "10-Band EQ & XO",
                "Time Alignment",
                "REW Sweep & RTA",
                "Rack 5 Plugins",
                "Comp & Saturation",
                "Vocal & 3D Spatial",
                "Autotune Pro",
                "Hi-Res Upscale",
                "Master Bass/Booster",
                "Treble/Mid/Vocal",
                "Engine & Playback"
            )
            StudioCard(accentColor = if (fullControl) NeonLime.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Full App AI Control Permissions", style = MaterialTheme.typography.titleSmall, color = if (fullControl) NeonLime else NeonAmber)
                        Text(
                            if (fullControl) "Gemini AI has permission to calibrate every option & setting across the app"
                            else "Restricted mode — enable to grant full app access",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = fullControl,
                        onCheckedChange = { enabled ->
                            viewModel.saveGeminiSettings(
                                apiKey = engineSettings.geminiApiKey,
                                model = engineSettings.geminiModel,
                                requirePermission = engineSettings.aiRequirePermissionBeforeAction,
                                fullAppControlEnabled = enabled
                            )
                        },
                        modifier = Modifier.testTag("ai_pilot_full_control_switch")
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    scopes.forEach { scopeLabel ->
                        TelemetryPill(
                            label = scopeLabel,
                            value = if (fullControl) "ON" else "LOCK",
                            accent = if (fullControl) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2. Natural Language Pro Engineer Command Bar + Quick Presets
        item {
            StudioCard {
                Text("Command Gemini AI Engineer", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Tell Gemini how to tune speakers, crossovers, bass, or mastering tools. Gemini always asks your permission before making changes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickWorkflows.forEach { (label, prompt) ->
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.requestAiSystemControl(prompt) },
                            enabled = !isPlanning,
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = commandText,
                    onValueChange = { commandText = it },
                    label = { Text("Ask AI Engineer (e.g., Tune for punchy bass & vocal clarity)") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_command_input")
                )

                Button(
                    onClick = {
                        val goal = commandText
                        commandText = ""
                        viewModel.requestAiSystemControl(goal)
                    },
                    enabled = !isPlanning && commandText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonCyan,
                        contentColor = Color(0xFF001C20)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_ask_command_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Generate Calibrated Action Plan", fontWeight = FontWeight.Bold)
                }

                if (!planError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(planError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            if (!hasApiKey) {
                                TextButton(onClick = onOpenSettings) {
                                    Text("Open Settings to Enter Gemini API Key", color = NeonCyan)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. AI Action Audit & Console Log
        item {
            Text(
                "AI ENGINEER AUDIT LOG",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (consoleLogs.isEmpty()) {
            item {
                StudioCard {
                    Text(
                        "No AI engineering sessions yet. Tap 'Auto-Detect & AI Full Car Calibration' above to inspect your connected car system and review Gemini's proposed calibration actions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(consoleLogs, key = { it.id }) { entry ->
                val accent = when (entry.role) {
                    "PERMISSION_GRANTED" -> NeonLime
                    "PERMISSION_DENIED" -> MaterialTheme.colorScheme.error
                    "GEMINI" -> NeonMagenta
                    "USER" -> NeonCyan
                    else -> NeonAmber
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(entry.title, style = MaterialTheme.typography.titleSmall, color = accent)
                            Text(entry.role, style = MaterialTheme.typography.labelSmall, color = accent)
                        }
                        Text(entry.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun AiPermissionApprovalDialog(
    plan: AiExecutionPlan,
    onToggleAction: (String) -> Unit,
    onApproveSelected: () -> Unit,
    onApproveAll: () -> Unit,
    onDenyAll: () -> Unit
) {
    val approvedCount = plan.actions.count { it.approved }

    AlertDialog(
        onDismissRequest = onDenyAll,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, tint = NeonAmber)
                Column {
                    Text("AI Permission Request", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${plan.modelUsed} · Acoustic Score ${plan.healthScore}/100",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("HARDWARE INSPECTED", style = MaterialTheme.typography.labelSmall, color = NeonAmber)
                        Text(plan.deviceTelemetrySummary, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(2.dp))
                        Text("ENGINEER DIAGNOSIS", style = MaterialTheme.typography.labelSmall, color = NeonMagenta)
                        Text(plan.engineerDiagnosis, style = MaterialTheme.typography.bodySmall)
                    }
                }

                Text(
                    "Select actions to permit (${approvedCount}/${plan.actions.size}):",
                    style = MaterialTheme.typography.labelMedium,
                    color = NeonCyan
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(plan.actions, key = { it.id }) { action ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    if (action.approved) NeonLime.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onToggleAction(action.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Checkbox(
                                    checked = action.approved,
                                    onCheckedChange = { onToggleAction(action.id) },
                                    colors = CheckboxDefaults.colors(checkedColor = NeonLime)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        action.category.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NeonViolet
                                    )
                                    Text(action.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        action.parameterPreview,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NeonCyan
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = onApproveAll,
                    modifier = Modifier.testTag("ai_permission_approve_all_button")
                ) {
                    Text("Allow All", color = NeonCyan)
                }
                Button(
                    onClick = onApproveSelected,
                    enabled = approvedCount > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonLime,
                        contentColor = Color(0xFF062100)
                    ),
                    modifier = Modifier.testTag("ai_permission_approve_selected_button")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Execute ($approvedCount)", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDenyAll,
                modifier = Modifier.testTag("ai_permission_deny_button")
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Deny")
            }
        }
    )
}
