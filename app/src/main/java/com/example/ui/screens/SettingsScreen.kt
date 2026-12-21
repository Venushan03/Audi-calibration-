package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.EngineSettings
import com.example.ui.components.StudioCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.viewmodel.ApexTuneViewModel

@Composable
fun SettingsScreen(
    engineSettings: EngineSettings,
    cacheUsedBytes: Long,
    measuredLatencyMs: Float,
    apiKeyTestStatus: String?,
    viewModel: ApexTuneViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var apiKeyDraft by remember(engineSettings.geminiApiKey) { mutableStateOf(engineSettings.geminiApiKey) }
    var selectedModel by remember(engineSettings.geminiModel) { mutableStateOf(engineSettings.geminiModel) }
    var requirePermission by remember(engineSettings.aiRequirePermissionBeforeAction) {
        mutableStateOf(engineSettings.aiRequirePermissionBeforeAction)
    }
    var fullAppControl by remember(engineSettings.aiFullAppControlEnabled) {
        mutableStateOf(engineSettings.aiFullAppControlEnabled)
    }
    var showApiKey by remember { mutableStateOf(false) }

    val availableModels = listOf(
        "gemini-3.8-flash-lite",
        "gemini-3.8-flash",
        "gemini-3.5-flash-lite",
        "gemini-4-hydrogen"
    )
    val usedMb = cacheUsedBytes / (1024f * 1024f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = NeonCyan
                        )
                    }
                    Column {
                        Text("Settings", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Gemini AI Key, Permissions & DSP Engine",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TelemetryPill(
                    label = "AI KEY",
                    value = if (engineSettings.geminiApiKey.isNotBlank()) "ACTIVE" else "NOT SET",
                    accent = if (engineSettings.geminiApiKey.isNotBlank()) NeonLime else NeonAmber
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Gemini AI & API Key Configuration
            item {
                StudioCard(accentColor = NeonCyan.copy(alpha = 0.55f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = NeonCyan)
                            Column {
                                Text("Google Gemini AI Engine", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Built-in AI acoustic engineer (Gemini 3.8 Flash Lite)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = apiKeyDraft,
                        onValueChange = {
                            apiKeyDraft = it
                            viewModel.clearApiKeyTestStatus()
                        },
                        label = { Text("Gemini API Key") },
                        placeholder = { Text("Paste your Gemini API key") },
                        leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null, tint = NeonCyan) },
                        trailingIcon = {
                            Row {
                                IconButton(onClick = { showApiKey = !showApiKey }) {
                                    Icon(
                                        imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showApiKey) "Hide API Key" else "Show API Key"
                                    )
                                }
                                if (apiKeyDraft.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            apiKeyDraft = ""
                                            viewModel.clearGeminiApiKey()
                                        }
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Clear Key",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        },
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_gemini_api_key_input")
                    )

                    Text("MODEL SELECTION", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        availableModels.forEach { modelId ->
                            FilterChip(
                                selected = selectedModel == modelId,
                                onClick = { selectedModel = modelId },
                                label = { Text(modelId, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NeonCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = NeonCyan
                                )
                            )
                        }
                    }

                    if (!apiKeyTestStatus.isNullOrBlank()) {
                        val isError = apiKeyTestStatus.startsWith("Failed")
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = (if (isError) MaterialTheme.colorScheme.error else NeonLime).copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = apiKeyTestStatus,
                                color = if (isError) MaterialTheme.colorScheme.error else NeonLime,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.testGeminiApiKey(apiKeyDraft, selectedModel) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_test_gemini_key_button")
                        ) {
                            Text("Test Key")
                        }
                        Button(
                            onClick = {
                                viewModel.saveGeminiSettings(apiKeyDraft, selectedModel, requirePermission, fullAppControl)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonCyan,
                                contentColor = Color(0xFF001C20)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_save_gemini_button")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save AI Config", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 2. AI Full Control Permission Policy
            item {
                StudioCard(accentColor = NeonMagenta.copy(alpha = 0.45f)) {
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
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = NeonMagenta)
                            Column {
                                Text("AI Action Permission Gate", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Require your explicit approval before Gemini executes device scans, speaker EQ, crossovers, or DSP changes",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Switch(
                            checked = requirePermission,
                            onCheckedChange = { checked ->
                                requirePermission = checked
                                viewModel.saveGeminiSettings(apiKeyDraft, selectedModel, checked, fullAppControl)
                            },
                            modifier = Modifier.testTag("settings_ai_permission_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Full App Control Access", style = MaterialTheme.typography.titleSmall, color = NeonCyan)
                            Text(
                                "Allow Gemini AI to calibrate Stage, EQ, REW Lab, Rack Plugins, Vocal & 3D Spatial, Upscale, Master Bass/Tone, and Engine settings",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Switch(
                            checked = fullAppControl,
                            onCheckedChange = { checked ->
                                fullAppControl = checked
                                viewModel.saveGeminiSettings(apiKeyDraft, selectedModel, requirePermission, checked)
                            },
                            modifier = Modifier.testTag("settings_ai_full_control_switch")
                        )
                    }
                }
            }

            // 3. Audio Engine, Theme & 500 MB Cache Settings
            item {
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Memory, contentDescription = null, tint = NeonViolet)
                            Text("DSP Engine & Cache Memory", style = MaterialTheme.typography.titleMedium)
                        }
                        TelemetryPill("LATENCY", "${measuredLatencyMs}ms", NeonLime)
                    }

                    Text("DSP AUDIO BUFFER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(64, 128, 256, 512).forEach { frames ->
                            FilterChip(
                                selected = engineSettings.bufferSizeFrames == frames,
                                onClick = { viewModel.setBufferFrames(frames) },
                                label = { Text("${frames}f", style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }

                    Text("SAMPLE RATE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(44100, 48000, 96000).forEach { sr ->
                            FilterChip(
                                selected = engineSettings.sampleRateHz == sr,
                                onClick = { viewModel.setSampleRate(sr) },
                                label = { Text("${sr / 1000f}kHz", style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                            Text("Impulse & Sweep Cache Budget", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${"%.2f".format(usedMb)} MB / ${engineSettings.cacheBudgetMb} MB",
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonViolet
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (usedMb / engineSettings.cacheBudgetMb.coerceAtLeast(1)).coerceIn(0.01f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = NeonViolet
                        )
                        Slider(
                            value = engineSettings.cacheBudgetMb.toFloat(),
                            onValueChange = { viewModel.setCacheBudgetMb(it.toInt()) },
                            valueRange = 50f..500f,
                            steps = 8
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Dark Neon UI", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.width(10.dp))
                            Switch(
                                checked = engineSettings.darkTheme,
                                onCheckedChange = { viewModel.setDarkTheme(it) }
                            )
                        }
                        OutlinedButton(onClick = { viewModel.clearCache() }) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Purge Cache")
                        }
                    }
                }
            }
        }
    }
}
