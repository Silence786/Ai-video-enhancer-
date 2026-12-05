package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.AiModelOption
import com.example.data.local.AppLanguage
import com.example.data.local.AppSettings
import com.example.data.local.PreviewQuality
import com.example.data.model.ExportCodec
import com.example.data.model.ExportResolution
import com.example.data.model.HardwareCapabilitiesInfo
import com.example.data.model.StorageStats
import com.example.engine.EndpointCheckResult
import com.example.engine.HardwareCapabilities
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSectionHeader
import com.example.ui.components.GlassTonalButton
import com.example.ui.components.ProSliderControl
import com.example.ui.components.ProSwitchRow
import com.example.ui.theme.LocalUltraGlass
import com.example.ui.theme.ThemeMode

@Composable
fun SettingsScreen(
    settings: AppSettings,
    hardwareCaps: HardwareCapabilitiesInfo,
    storageStats: StorageStats,
    hasCustomKey: Boolean,
    maskedKey: String,
    endpointCheck: EndpointCheckResult?,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onSaveCustomApiKey: (String) -> Unit,
    onTestEndpoint: (String) -> Unit,
    onClearCache: () -> Unit,
    onResetAllSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalUltraGlass.current
    var apiKeyInput by remember { mutableStateOf("") }
    var showResetDialog by remember { mutableStateOf(false) }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset All Settings?") },
            text = { Text("This restores default theme, export presets, AI model selection, and clears any custom API key.") },
            confirmButton = {
                TextButton(onClick = {
                    onResetAllSettings()
                    showResetDialog = false
                }) { Text("Reset", color = glass.danger) }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassSectionHeader(
                title = "Settings & Advanced Engine",
                subtitle = "Theme, Language, AI Models, Hardware & Privacy"
            )
        }

        // Theme & Language
        item {
            GlassCard {
                Text("Appearance Theme", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("theme_chip_${mode.name}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Application Language", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.language == lang,
                            onClick = { onUpdateSettings { it.copy(language = lang) } },
                            label = { Text(lang.label) }
                        )
                    }
                }
            }
        }

        // Preview & Default Export Settings
        item {
            GlassCard {
                Text("Preview & Default Export", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    PreviewQuality.entries.forEach { pq ->
                        FilterChip(
                            selected = settings.previewQuality == pq,
                            onClick = { onUpdateSettings { it.copy(previewQuality = pq) } },
                            label = { Text(pq.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Default Output Resolution", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    ExportResolution.entries.forEach { res ->
                        val ok = HardwareCapabilities.isResolutionSupported(res, hardwareCaps)
                        FilterChip(
                            selected = settings.defaultResolution == res,
                            enabled = ok,
                            onClick = { onUpdateSettings { it.copy(defaultResolution = res) } },
                            label = { Text(res.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Default Codec", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportCodec.entries.forEach { codec ->
                        val ok = codec == ExportCodec.H264 || hardwareCaps.supportsHevc
                        FilterChip(
                            selected = settings.defaultCodec == codec,
                            enabled = ok,
                            onClick = { onUpdateSettings { it.copy(defaultCodec = codec) } },
                            label = { Text(codec.label) }
                        )
                    }
                }

                ProSliderControl(
                    label = "Default Enhancement Strength",
                    value = settings.defaultEnhancementStrength,
                    valueRange = 0.1f..1.0f,
                    onValueChange = { v -> onUpdateSettings { it.copy(defaultEnhancementStrength = v) } },
                    defaultValue = 0.5f
                )
            }
        }

        // AI Model Selection & Configurable Endpoint + Encrypted Credentials
        item {
            GlassCard {
                Text("AI Model & Cloud Engine", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Built-in Gemini models authenticate via Firebase App Check (no API key needed).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiModelOption.entries.forEach { opt ->
                        FilterChip(
                            selected = settings.selectedAiModel == opt,
                            onClick = { onUpdateSettings { it.copy(selectedAiModel = opt) } },
                            label = { Text("${opt.label} — ${opt.subtitle}") }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Custom AI Endpoint (Optional)", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = settings.customEndpointUrl,
                    onValueChange = { url -> onUpdateSettings { it.copy(customEndpointUrl = url) } },
                    label = { Text("Endpoint URL (https://...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = {
                        Text(if (hasCustomKey) "Stored Key ($maskedKey) — enter new to replace" else "Bearer API Key (Encrypted via Android Keystore)")
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassTonalButton(
                        text = "Save Key",
                        icon = Icons.Rounded.Security,
                        onClick = {
                            onSaveCustomApiKey(apiKeyInput)
                            apiKeyInput = ""
                        }
                    )
                    GlassTonalButton(
                        text = "Test Connection",
                        icon = Icons.Rounded.NetworkCheck,
                        onClick = { onTestEndpoint(settings.customEndpointUrl) },
                        testTag = "settings_test_endpoint_button"
                    )
                }
                if (endpointCheck != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = endpointCheck.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (endpointCheck.ok) glass.success else glass.danger
                    )
                }
            }
        }

        // Network, Privacy & Project Preferences
        item {
            GlassCard {
                Text("Network, Auto-Save & Privacy", style = MaterialTheme.typography.titleSmall)
                ProSwitchRow(
                    title = "Wi-Fi Only for Cloud AI",
                    subtitle = "Prevent cellular data usage during cloud restoration",
                    checked = settings.wifiOnlyCloudAi,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(wifiOnlyCloudAi = c) } }
                )
                ProSwitchRow(
                    title = "Auto-Save Projects",
                    subtitle = "Persist every slider edit locally to Room database",
                    checked = settings.autoSaveProjects,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(autoSaveProjects = c) } }
                )
                ProSwitchRow(
                    title = "Notify When Exports Finish",
                    checked = settings.notifyOnExportComplete,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(notifyOnExportComplete = c) } }
                )
                ProSwitchRow(
                    title = "Strip Camera EXIF on Export",
                    subtitle = "Privacy option to remove device metadata from photos",
                    checked = settings.stripLocationExifOnExport,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(stripLocationExifOnExport = c) } }
                )
            }
        }

        // Hardware Diagnostics & Cache / Reset
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Memory, contentDescription = null, tint = glass.accentCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Hardware & Cache Diagnostics", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "GPU: ${hardwareCaps.gpuRenderer}\n" +
                        "RAM: ${hardwareCaps.availableRamMb} MB free / ${hardwareCaps.totalRamMb} MB total\n" +
                        "Max Encoder: ${hardwareCaps.maxSupportedWidth}×${hardwareCaps.maxSupportedHeight} @ ${hardwareCaps.maxSupportedFps} FPS (HEVC: ${if (hardwareCaps.supportsHevc) "Yes" else "No"})\n" +
                        "App Cache: ${storageStats.cacheBytes / 1024} KB • Exports: ${storageStats.exportsBytes / 1024} KB",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassTonalButton(
                        text = "Clear Cache",
                        icon = Icons.Rounded.CleaningServices,
                        onClick = onClearCache,
                        testTag = "settings_clear_cache_button"
                    )
                    GlassTonalButton(
                        text = "Reset Settings",
                        icon = Icons.Rounded.RestartAlt,
                        accentColor = glass.danger,
                        onClick = { showResetDialog = true },
                        testTag = "settings_reset_button"
                    )
                }
            }
        }
    }
}
