package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.data.model.BuiltInPresets
import com.example.data.model.ColorGradingParams
import com.example.data.model.CustomSharpenProfile
import com.example.data.model.EnhancementSuite
import com.example.data.model.FilmLutPreset
import com.example.data.model.FrameInterpolationTarget
import com.example.data.model.MediaType
import com.example.data.model.RgbColorSharpenParams
import com.example.data.model.SelectiveHueBand
import com.example.data.model.SharpenParams
import com.example.data.model.UpscaleFactor
import com.example.ui.AiAnalysisUiState
import com.example.ui.CloudRestoreUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSectionHeader
import com.example.ui.components.GlassTonalButton
import com.example.ui.components.ProSliderControl
import com.example.ui.components.ProSwitchRow
import com.example.ui.components.ShimmerBox
import com.example.ui.theme.LocalUltraGlass

@Composable
fun AiEnhanceToolPanel(
    mediaType: MediaType,
    suite: EnhancementSuite,
    aiState: AiAnalysisUiState,
    cloudRestoreState: CloudRestoreUiState,
    onRunAiAnalysis: () -> Unit,
    onRunCloudRestore: () -> Unit,
    onUpdateSuite: ((EnhancementSuite) -> EnhancementSuite) -> Unit
) {
    val glass = LocalUltraGlass.current
    val ai = suite.ai

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard(elevated = true) {
            GlassSectionHeader(
                title = "Gemini AI Scene & Quality Engine",
                subtitle = if (ai.detectedSceneLabel.isNotBlank()) "Detected: ${ai.detectedSceneLabel}" else "Real multimodal frame analysis & parameter synthesis"
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                GlassPrimaryButton(
                    text = "AI Analyze",
                    icon = Icons.Rounded.AutoAwesome,
                    onClick = onRunAiAnalysis,
                    enabled = aiState !is AiAnalysisUiState.Loading && mediaType != MediaType.AUDIO,
                    modifier = Modifier.weight(1f),
                    testTag = "ai_analyze_button"
                )
                GlassTonalButton(
                    text = "Cloud Restore",
                    icon = Icons.Rounded.AutoFixHigh,
                    onClick = onRunCloudRestore,
                    enabled = cloudRestoreState !is CloudRestoreUiState.Loading && mediaType != MediaType.AUDIO,
                    modifier = Modifier.weight(1f),
                    testTag = "ai_cloud_restore_button"
                )
            }

            when (aiState) {
                is AiAnalysisUiState.Loading -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = glass.accentCyan)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Analyzing exposure, noise, blur & scene context...", style = MaterialTheme.typography.bodySmall)
                    }
                }
                is AiAnalysisUiState.Success -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "${aiState.result.sceneType} • Quality ${aiState.result.qualityScore}/100 (${aiState.result.modelUsed})",
                        style = MaterialTheme.typography.titleSmall,
                        color = glass.success
                    )
                    Text(aiState.result.diagnosis, style = MaterialTheme.typography.bodySmall)
                }
                is AiAnalysisUiState.Error -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "AI Error: ${aiState.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.danger
                    )
                }
                AiAnalysisUiState.Idle -> Unit
            }

            when (cloudRestoreState) {
                is CloudRestoreUiState.Loading -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    ShimmerBox(height = 46.dp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Gemini Nano Banana 2.1 restoring frame (30–60s)...", style = MaterialTheme.typography.bodySmall)
                }
                is CloudRestoreUiState.Error -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Cloud Restore Error: ${cloudRestoreState.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.danger
                    )
                }
                is CloudRestoreUiState.Success -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Cloud AI restoration applied to canvas.", style = MaterialTheme.typography.bodySmall, color = glass.success)
                }
                CloudRestoreUiState.Idle -> Unit
            }
        }

        GlassCard {
            Text("AI Upscaling", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                UpscaleFactor.entries.forEach { factor ->
                    FilterChip(
                        selected = ai.upscaleFactor == factor,
                        onClick = { onUpdateSuite { it.copy(ai = it.ai.copy(upscaleFactor = factor)) } },
                        label = { Text(factor.label) }
                    )
                }
            }

            if (mediaType == MediaType.VIDEO) {
                Spacer(modifier = Modifier.height(8.dp))
                Text("AI Frame Interpolation", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    FrameInterpolationTarget.entries.forEach { target ->
                        FilterChip(
                            selected = ai.frameInterpolation == target,
                            onClick = { onUpdateSuite { it.copy(ai = it.ai.copy(frameInterpolation = target)) } },
                            label = { Text(target.label) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            ProSwitchRow(
                title = "Automatic Quality Optimization",
                subtitle = "Balances contrast, micro-detail & tonal roll-off",
                checked = ai.autoQualityOptimize,
                onCheckedChange = { c -> onUpdateSuite { it.copy(ai = it.ai.copy(autoQualityOptimize = c)) } }
            )
            if (mediaType == MediaType.VIDEO) {
                ProSwitchRow(
                    title = "AI Video Stabilization",
                    subtitle = "Applies motion smoothing & edge-safe crop margin",
                    checked = ai.videoStabilization,
                    onCheckedChange = { c -> onUpdateSuite { it.copy(ai = it.ai.copy(videoStabilization = c)) } }
                )
            }

            ProSliderControl("AI Detail Reconstruction", ai.detailReconstruction, 0f..1f, { v -> onUpdateSuite { it.copy(ai = it.ai.copy(detailReconstruction = v)) } })
            ProSliderControl("AI Texture Reconstruction", ai.textureReconstruction, 0f..1f, { v -> onUpdateSuite { it.copy(ai = it.ai.copy(textureReconstruction = v)) } })
            ProSliderControl("AI Noise Removal / Denoising", ai.noiseRemoval, 0f..1f, { v -> onUpdateSuite { it.copy(ai = it.ai.copy(noiseRemoval = v)) } })
            ProSliderControl("Motion Blur Reduction / Deblur", ai.motionBlurReduction, 0f..1f, { v -> onUpdateSuite { it.copy(ai = it.ai.copy(motionBlurReduction = v)) } })
            ProSliderControl("Face & Portrait Restoration", ai.faceRestoration, 0f..1f, { v -> onUpdateSuite { it.copy(ai = it.ai.copy(faceRestoration = v)) } })
            ProSliderControl("Skin Detail Preservation", ai.skinDetailPreservation, 0f..1f, { v -> onUpdateSuite { it.copy(ai = it.ai.copy(skinDetailPreservation = v)) } }, defaultValue = 0.65f)
            ProSliderControl("Low-Light Enhancement", ai.lowLightEnhancement, 0f..1f, { v -> onUpdateSuite { it.copy(ai = it.ai.copy(lowLightEnhancement = v)) } })
            ProSliderControl("AI Color Restoration", ai.colorRestoration, 0f..1f, { v -> onUpdateSuite { it.copy(ai = it.ai.copy(colorRestoration = v)) } })
            ProSliderControl("Compression Artifact Removal", ai.artifactRemoval, 0f..1f, { v -> onUpdateSuite { it.copy(ai = it.ai.copy(artifactRemoval = v)) } })
        }
    }
}

@Composable
fun SharpenEngineToolPanel(
    sharpen: SharpenParams,
    customProfiles: List<CustomSharpenProfile>,
    onUpdateSharpen: ((SharpenParams) -> SharpenParams) -> Unit,
    onResetSharpen: () -> Unit,
    onSaveProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    var profileName by remember { mutableStateOf("") }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Sharpen Profile") },
            text = {
                OutlinedTextField(
                    value = profileName,
                    onValueChange = { profileName = it },
                    label = { Text("Profile Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (profileName.isNotBlank()) {
                        onSaveProfile(profileName)
                        profileName = ""
                        showSaveDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sharpening Presets & Profiles", style = MaterialTheme.typography.titleSmall)
                Row {
                    IconButton(onClick = { showSaveDialog = true }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Save Profile", tint = LocalUltraGlass.current.accentCyan)
                    }
                    IconButton(onClick = onResetSharpen, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset Sharpen")
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                BuiltInPresets.sharpenPresets.forEach { (name, preset) ->
                    FilterChip(
                        selected = sharpen == preset,
                        onClick = { onUpdateSharpen { preset } },
                        label = { Text(name) }
                    )
                }
                customProfiles.forEach { profile ->
                    FilterChip(
                        selected = sharpen == profile.params,
                        onClick = { onUpdateSharpen { profile.params } },
                        label = { Text(profile.name) },
                        trailingIcon = {
                            IconButton(
                                onClick = { onDeleteProfile(profile.name) },
                                modifier = Modifier.size(16.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Delete profile", modifier = Modifier.size(12.dp))
                            }
                        }
                    )
                }
            }
        }

        GlassCard {
            ProSliderControl("Master Sharpen", sharpen.masterSharpen, 0f..1f, { v -> onUpdateSharpen { it.copy(masterSharpen = v) } }, testTag = "slider_master_sharpen")
            ProSliderControl("Detail Sharpen", sharpen.detailSharpen, 0f..1f, { v -> onUpdateSharpen { it.copy(detailSharpen = v) } })
            ProSliderControl("Texture Sharpen", sharpen.textureSharpen, 0f..1f, { v -> onUpdateSharpen { it.copy(textureSharpen = v) } })
            ProSliderControl("Structure Sharpen", sharpen.structureSharpen, 0f..1f, { v -> onUpdateSharpen { it.copy(structureSharpen = v) } })
            ProSliderControl("Edge Sharpen", sharpen.edgeSharpen, 0f..1f, { v -> onUpdateSharpen { it.copy(edgeSharpen = v) } })
            ProSliderControl("Micro Contrast", sharpen.microContrast, 0f..1f, { v -> onUpdateSharpen { it.copy(microContrast = v) } })
            ProSliderControl("Fine Detail", sharpen.fineDetail, 0f..1f, { v -> onUpdateSharpen { it.copy(fineDetail = v) } })
            ProSliderControl("Clarity", sharpen.clarity, 0f..1f, { v -> onUpdateSharpen { it.copy(clarity = v) } })
            ProSliderControl("Sharpness Radius", sharpen.radius, 0.5f..5.0f, { v -> onUpdateSharpen { it.copy(radius = v) } }, defaultValue = 1.4f, unitSuffix = " px", decimalPlaces = 1)
            ProSliderControl("Sharpen Intensity", sharpen.intensity, 0f..2.0f, { v -> onUpdateSharpen { it.copy(intensity = v) } }, defaultValue = 1.0f, unitSuffix = "×", decimalPlaces = 2)
            ProSliderControl("Threshold Control", sharpen.threshold, 0f..1f, { v -> onUpdateSharpen { it.copy(threshold = v) } }, defaultValue = 0.08f)
            ProSliderControl("Halo Reduction", sharpen.haloReduction, 0f..1f, { v -> onUpdateSharpen { it.copy(haloReduction = v) } }, defaultValue = 0.35f)
            ProSliderControl("Noise Protection", sharpen.noiseProtection, 0f..1f, { v -> onUpdateSharpen { it.copy(noiseProtection = v) } }, defaultValue = 0.25f)
        }
    }
}

@Composable
fun RgbColorSharpenToolPanel(
    rgb: RgbColorSharpenParams,
    onUpdateRgb: ((RgbColorSharpenParams) -> RgbColorSharpenParams) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("RGB Color Sharpen Presets", style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = { onUpdateRgb { RgbColorSharpenParams() } }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset RGB Sharpen")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                BuiltInPresets.rgbSharpenPresets.forEach { (name, preset) ->
                    FilterChip(
                        selected = rgb == preset,
                        onClick = { onUpdateRgb { preset } },
                        label = { Text(name) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Individual Color Preview Mask", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                FilterChip(
                    selected = rgb.previewColorBand == null,
                    onClick = { onUpdateRgb { it.copy(previewColorBand = null) } },
                    label = { Text("Full RGB") }
                )
                SelectiveHueBand.entries.forEach { band ->
                    FilterChip(
                        selected = rgb.previewColorBand == band,
                        onClick = { onUpdateRgb { it.copy(previewColorBand = band) } },
                        label = { Text(band.label) }
                    )
                }
            }
        }

        GlassCard {
            ProSliderControl("Master RGB Intensity", rgb.masterRgbIntensity, 0f..1f, { v -> onUpdateRgb { it.copy(masterRgbIntensity = v) } })
            ProSliderControl("Red Sharpen", rgb.redSharpen, 0f..1f, { v -> onUpdateRgb { it.copy(redSharpen = v) } }, accentColor = Color(0xFFFF453A))
            ProSliderControl("Green Sharpen", rgb.greenSharpen, 0f..1f, { v -> onUpdateRgb { it.copy(greenSharpen = v) } }, accentColor = Color(0xFF30D158))
            ProSliderControl("Blue Sharpen", rgb.blueSharpen, 0f..1f, { v -> onUpdateRgb { it.copy(blueSharpen = v) } }, accentColor = Color(0xFF0A84FF))
            ProSliderControl("Yellow Sharpen", rgb.yellowSharpen, 0f..1f, { v -> onUpdateRgb { it.copy(yellowSharpen = v) } }, accentColor = Color(0xFFFFD60A))
            ProSliderControl("Orange Sharpen", rgb.orangeSharpen, 0f..1f, { v -> onUpdateRgb { it.copy(orangeSharpen = v) } }, accentColor = Color(0xFFFF9F0A))
            ProSliderControl("Pink Sharpen", rgb.pinkSharpen, 0f..1f, { v -> onUpdateRgb { it.copy(pinkSharpen = v) } }, accentColor = Color(0xFFFF375F))
            ProSliderControl("Purple Sharpen", rgb.purpleSharpen, 0f..1f, { v -> onUpdateRgb { it.copy(purpleSharpen = v) } }, accentColor = Color(0xFFBF5AF2))
            ProSliderControl("Cyan Sharpen", rgb.cyanSharpen, 0f..1f, { v -> onUpdateRgb { it.copy(cyanSharpen = v) } }, accentColor = Color(0xFF00D2FF))
            ProSliderControl("Color Detail", rgb.colorDetail, 0f..1f, { v -> onUpdateRgb { it.copy(colorDetail = v) } })
            ProSliderControl("Color Edge Enhancement", rgb.colorEdgeEnhancement, 0f..1f, { v -> onUpdateRgb { it.copy(colorEdgeEnhancement = v) } })
            ProSliderControl("Red Channel Gain", rgb.redGain, 0.5f..1.5f, { v -> onUpdateRgb { it.copy(redGain = v) } }, defaultValue = 1f, unitSuffix = "×", decimalPlaces = 2, accentColor = Color(0xFFFF453A))
            ProSliderControl("Green Channel Gain", rgb.greenGain, 0.5f..1.5f, { v -> onUpdateRgb { it.copy(greenGain = v) } }, defaultValue = 1f, unitSuffix = "×", decimalPlaces = 2, accentColor = Color(0xFF30D158))
            ProSliderControl("Blue Channel Gain", rgb.blueGain, 0.5f..1.5f, { v -> onUpdateRgb { it.copy(blueGain = v) } }, defaultValue = 1f, unitSuffix = "×", decimalPlaces = 2, accentColor = Color(0xFF0A84FF))
            ProSliderControl("Color Masking", rgb.colorMasking, 0f..1f, { v -> onUpdateRgb { it.copy(colorMasking = v) } }, defaultValue = 0.2f)
            ProSliderControl("Color Protection", rgb.colorProtection, 0f..1f, { v -> onUpdateRgb { it.copy(colorProtection = v) } }, defaultValue = 0.3f)
            ProSliderControl("Color Sensitivity", rgb.colorSensitivity, 0f..1f, { v -> onUpdateRgb { it.copy(colorSensitivity = v) } }, defaultValue = 0.5f)
        }
    }
}

@Composable
fun ColorGradingToolPanel(
    color: ColorGradingParams,
    onUpdateColor: ((ColorGradingParams) -> ColorGradingParams) -> Unit,
    onImportCustomLut: (Uri) -> Unit
) {
    val glass = LocalUltraGlass.current
    val lutPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportCustomLut(uri)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Film LUTs & Auto Color", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassTonalButton(
                        text = "Auto Color",
                        icon = Icons.Rounded.AutoFixHigh,
                        onClick = {
                            onUpdateColor {
                                it.copy(exposure = 0.08f, contrast = 0.14f, vibrance = 0.20f, shadows = 0.12f, highlights = -0.1f)
                            }
                        }
                    )
                    GlassTonalButton(
                        text = ".cube LUT",
                        icon = Icons.Rounded.FolderOpen,
                        onClick = { lutPicker.launch(arrayOf("*/*")) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                FilmLutPreset.entries.forEach { preset ->
                    if (preset != FilmLutPreset.CUSTOM_CUBE || !color.customLutName.isNullOrBlank()) {
                        FilterChip(
                            selected = color.lutPreset == preset,
                            onClick = { onUpdateColor { it.copy(lutPreset = preset) } },
                            label = {
                                Text(
                                    if (preset == FilmLutPreset.CUSTOM_CUBE) color.customLutName ?: "Custom LUT"
                                    else preset.label
                                )
                            }
                        )
                    }
                }
            }
            if (color.lutPreset != FilmLutPreset.NONE) {
                ProSliderControl("LUT Intensity", color.lutIntensity, 0f..1f, { v -> onUpdateColor { it.copy(lutIntensity = v) } }, defaultValue = 0.75f)
            }
        }

        GlassCard {
            Text("Primary Exposure & Tone", style = MaterialTheme.typography.titleSmall)
            ProSliderControl("Exposure", color.exposure, -1f..1f, { v -> onUpdateColor { it.copy(exposure = v) } }, decimalPlaces = 2, unitSuffix = " EV")
            ProSliderControl("Brightness", color.brightness, -0.5f..0.5f, { v -> onUpdateColor { it.copy(brightness = v) } }, decimalPlaces = 2)
            ProSliderControl("Contrast", color.contrast, -0.5f..0.8f, { v -> onUpdateColor { it.copy(contrast = v) } }, decimalPlaces = 2)
            ProSliderControl("Saturation", color.saturation, -0.8f..0.8f, { v -> onUpdateColor { it.copy(saturation = v) } }, decimalPlaces = 2)
            ProSliderControl("Vibrance", color.vibrance, -0.6f..0.8f, { v -> onUpdateColor { it.copy(vibrance = v) } }, decimalPlaces = 2)
            ProSliderControl("Temperature", color.temperature, -0.6f..0.6f, { v -> onUpdateColor { it.copy(temperature = v) } }, decimalPlaces = 2)
            ProSliderControl("Tint", color.tint, -0.6f..0.6f, { v -> onUpdateColor { it.copy(tint = v) } }, decimalPlaces = 2)
            ProSliderControl("Highlights", color.highlights, -0.8f..0.8f, { v -> onUpdateColor { it.copy(highlights = v) } }, decimalPlaces = 2)
            ProSliderControl("Shadows", color.shadows, -0.8f..0.8f, { v -> onUpdateColor { it.copy(shadows = v) } }, decimalPlaces = 2)
            ProSliderControl("Whites", color.whites, -0.6f..0.6f, { v -> onUpdateColor { it.copy(whites = v) } }, decimalPlaces = 2)
            ProSliderControl("Blacks", color.blacks, -0.6f..0.6f, { v -> onUpdateColor { it.copy(blacks = v) } }, decimalPlaces = 2)
            ProSliderControl("Gamma", color.gamma, 0.5f..2.0f, { v -> onUpdateColor { it.copy(gamma = v) } }, defaultValue = 1.0f, decimalPlaces = 2)
            ProSliderControl("Hue Shift", color.hue, -180f..180f, { v -> onUpdateColor { it.copy(hue = v) } }, unitSuffix = "°")
        }

        // RGB Curves Visualization & Controls
        GlassCard {
            Text("RGB Tone Curve", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
            ) {
                val w = size.width
                val h = size.height
                for (i in 1..3) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.12f),
                        start = Offset(w * i / 4f, 0f),
                        end = Offset(w * i / 4f, h),
                        strokeWidth = 1f
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.12f),
                        start = Offset(0f, h * i / 4f),
                        end = Offset(w, h * i / 4f),
                        strokeWidth = 1f
                    )
                }
                val p0 = Offset(0f, h)
                val p1 = Offset(w * 0.25f, (h * 0.75f - color.curveShadow * h * 0.3f).coerceIn(0f, h))
                val p2 = Offset(w * 0.5f, (h * 0.5f - color.curveMidtone * h * 0.35f).coerceIn(0f, h))
                val p3 = Offset(w * 0.75f, (h * 0.25f - color.curveHighlight * h * 0.3f).coerceIn(0f, h))
                val p4 = Offset(w, 0f)
                val path = Path().apply {
                    moveTo(p0.x, p0.y)
                    cubicTo(p1.x, p1.y, p2.x, p2.y, p2.x, p2.y)
                    cubicTo(p3.x, p3.y, p4.x, p4.y, p4.x, p4.y)
                }
                drawPath(path, color = glass.accentCyan, style = Stroke(width = 4f, cap = StrokeCap.Round))
            }
            ProSliderControl("Curve Shadows", color.curveShadow, -0.8f..0.8f, { v -> onUpdateColor { it.copy(curveShadow = v) } }, decimalPlaces = 2)
            ProSliderControl("Curve Midtones", color.curveMidtone, -0.8f..0.8f, { v -> onUpdateColor { it.copy(curveMidtone = v) } }, decimalPlaces = 2)
            ProSliderControl("Curve Highlights", color.curveHighlight, -0.8f..0.8f, { v -> onUpdateColor { it.copy(curveHighlight = v) } }, decimalPlaces = 2)
        }

        // Lift / Gamma / Gain Color Wheels + Selective HSL
        GlassCard {
            Text("Color Wheels (Lift / Gamma / Gain)", style = MaterialTheme.typography.titleSmall)
            ProSliderControl("Lift Red (Shadows)", color.liftR, -0.5f..0.5f, { v -> onUpdateColor { it.copy(liftR = v) } }, decimalPlaces = 2, accentColor = Color(0xFFFF453A))
            ProSliderControl("Lift Blue (Shadows)", color.liftB, -0.5f..0.5f, { v -> onUpdateColor { it.copy(liftB = v) } }, decimalPlaces = 2, accentColor = Color(0xFF0A84FF))
            ProSliderControl("Gamma Wheel Red", color.gammaWheelR, -0.5f..0.5f, { v -> onUpdateColor { it.copy(gammaWheelR = v) } }, decimalPlaces = 2, accentColor = Color(0xFFFF9F0A))
            ProSliderControl("Gamma Wheel Green", color.gammaWheelG, -0.5f..0.5f, { v -> onUpdateColor { it.copy(gammaWheelG = v) } }, decimalPlaces = 2, accentColor = Color(0xFF30D158))
            ProSliderControl("Gain Red (Highlights)", color.gainR, -0.5f..0.5f, { v -> onUpdateColor { it.copy(gainR = v) } }, decimalPlaces = 2, accentColor = Color(0xFFFF375F))
            ProSliderControl("Gain Blue (Highlights)", color.gainB, -0.5f..0.5f, { v -> onUpdateColor { it.copy(gainB = v) } }, decimalPlaces = 2, accentColor = Color(0xFF00D2FF))

            Spacer(modifier = Modifier.height(8.dp))
            Text("Selective HSL Range", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                SelectiveHueBand.entries.forEach { band ->
                    FilterChip(
                        selected = color.hslBand == band,
                        onClick = { onUpdateColor { it.copy(hslBand = band) } },
                        label = { Text(band.label) }
                    )
                }
            }
            ProSliderControl("${color.hslBand.label} Hue", color.hslHueShift, -60f..60f, { v -> onUpdateColor { it.copy(hslHueShift = v) } }, unitSuffix = "°")
            ProSliderControl("${color.hslBand.label} Saturation", color.hslSaturation, -0.8f..0.8f, { v -> onUpdateColor { it.copy(hslSaturation = v) } }, decimalPlaces = 2)
            ProSliderControl("${color.hslBand.label} Lightness", color.hslLightness, -0.8f..0.8f, { v -> onUpdateColor { it.copy(hslLightness = v) } }, decimalPlaces = 2)
        }
    }
}
