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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.AudioParams
import com.example.data.model.BuiltInPresets
import com.example.data.model.EffectsParams
import com.example.data.model.ExportCodec
import com.example.data.model.ExportConfig
import com.example.data.model.ExportContainer
import com.example.data.model.ExportQualityPreset
import com.example.data.model.ExportResolution
import com.example.data.model.HardwareCapabilitiesInfo
import com.example.data.model.MediaAsset
import com.example.data.model.MediaType
import com.example.data.model.PhotoExportFormat
import com.example.data.model.TextOverlayPosition
import com.example.data.model.TransitionEffectType
import com.example.data.model.VideoEditParams
import com.example.engine.HardwareCapabilities
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTonalButton
import com.example.ui.components.ProSliderControl
import com.example.ui.components.ProSwitchRow
import com.example.ui.theme.LocalUltraGlass
import java.io.File
import kotlin.math.roundToLong

@Composable
fun EffectsLibraryToolPanel(
    effects: EffectsParams,
    onUpdateEffects: ((EffectsParams) -> EffectsParams) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Custom Effect Presets", style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = { onUpdateEffects { EffectsParams() } }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset Effects")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                BuiltInPresets.effectPresets.forEach { (name, preset) ->
                    FilterChip(
                        selected = effects == preset,
                        onClick = { onUpdateEffects { preset } },
                        label = { Text(name) }
                    )
                }
            }
        }

        GlassCard {
            Text("Blur & Focus Optics", style = MaterialTheme.typography.titleSmall)
            ProSliderControl("Motion Blur", effects.motionBlur, 0f..1f, { v -> onUpdateEffects { it.copy(motionBlur = v) } })
            ProSliderControl("Directional Blur", effects.directionalBlur, 0f..1f, { v -> onUpdateEffects { it.copy(directionalBlur = v) } })
            ProSliderControl("Gaussian Blur", effects.gaussianBlur, 0f..1f, { v -> onUpdateEffects { it.copy(gaussianBlur = v) } })
            ProSliderControl("Lens Blur (Bokeh)", effects.lensBlur, 0f..1f, { v -> onUpdateEffects { it.copy(lensBlur = v) } })
            ProSliderControl("Soft Focus", effects.softFocus, 0f..1f, { v -> onUpdateEffects { it.copy(softFocus = v) } })

            Spacer(modifier = Modifier.height(6.dp))
            Text("Glow, Light & Optical Aberration", style = MaterialTheme.typography.titleSmall)
            ProSliderControl("Glow", effects.glow, 0f..1f, { v -> onUpdateEffects { it.copy(glow = v) } })
            ProSliderControl("Bloom", effects.bloom, 0f..1f, { v -> onUpdateEffects { it.copy(bloom = v) } })
            ProSliderControl("Neon Glow", effects.neonGlow, 0f..1f, { v -> onUpdateEffects { it.copy(neonGlow = v) } })
            ProSliderControl("Cinematic Glow", effects.cinematicGlow, 0f..1f, { v -> onUpdateEffects { it.copy(cinematicGlow = v) } })
            ProSliderControl("RGB Split", effects.rgbSplit, 0f..1f, { v -> onUpdateEffects { it.copy(rgbSplit = v) } })
            ProSliderControl("Chromatic Aberration", effects.chromaticAberration, 0f..1f, { v -> onUpdateEffects { it.copy(chromaticAberration = v) } })
            ProSliderControl("Light Leak", effects.lightLeak, 0f..1f, { v -> onUpdateEffects { it.copy(lightLeak = v) } })
            ProSliderControl("Lens Flare", effects.lensFlare, 0f..1f, { v -> onUpdateEffects { it.copy(lensFlare = v) } })

            Spacer(modifier = Modifier.height(6.dp))
            Text("Glass, Film & Stylization", style = MaterialTheme.typography.titleSmall)
            ProSliderControl("Glass Refraction", effects.glassEffect, 0f..1f, { v -> onUpdateEffects { it.copy(glassEffect = v) } })
            ProSliderControl("Glass Break Shards", effects.glassBreak, 0f..1f, { v -> onUpdateEffects { it.copy(glassBreak = v) } })
            ProSliderControl("Vignette", effects.vignette, 0f..1f, { v -> onUpdateEffects { it.copy(vignette = v) } })
            ProSliderControl("Film Grain", effects.filmGrain, 0f..1f, { v -> onUpdateEffects { it.copy(filmGrain = v) } })
            ProSliderControl("HDR Look", effects.hdrLook, 0f..1f, { v -> onUpdateEffects { it.copy(hdrLook = v) } })
            ProSliderControl("Vintage Look", effects.vintageLook, 0f..1f, { v -> onUpdateEffects { it.copy(vintageLook = v) } })
            ProSliderControl("Anime Color Style", effects.animeColorStyle, 0f..1f, { v -> onUpdateEffects { it.copy(animeColorStyle = v) } })
            ProSliderControl("Colorize Intensity", effects.colorize, 0f..1f, { v -> onUpdateEffects { it.copy(colorize = v) } })
            if (effects.colorize > 0.01f) {
                ProSliderControl("Colorize Hue", effects.colorizeHue, 0f..360f, { v -> onUpdateEffects { it.copy(colorizeHue = v) } }, defaultValue = 200f, unitSuffix = "°")
            }
        }
    }
}

@Composable
fun VideoEditorToolPanel(
    asset: MediaAsset,
    edit: VideoEditParams,
    currentFrameMs: Long,
    onSeekFrame: (Long) -> Unit,
    onUpdateEdit: ((VideoEditParams) -> VideoEditParams) -> Unit
) {
    val glass = LocalUltraGlass.current
    val duration = asset.durationMs.coerceAtLeast(1000L)
    var timelineZoom by remember { mutableFloatStateOf(1f) }
    val frameStepMs = (1000f / asset.frameRate.coerceIn(15f, 120f)).roundToLong().coerceAtLeast(16L)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (asset.mediaType == MediaType.VIDEO) {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Timeline & Frame Scrubber", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${currentFrameMs / 1000f}s / ${duration / 1000f}s",
                        style = MaterialTheme.typography.labelMedium,
                        color = glass.accentCyan
                    )
                }
                Slider(
                    value = currentFrameMs.toFloat().coerceIn(0f, duration.toFloat()),
                    onValueChange = { onSeekFrame(it.roundToLong()) },
                    valueRange = 0f..duration.toFloat()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GlassTonalButton(
                            text = "-1f",
                            icon = Icons.Rounded.ChevronLeft,
                            onClick = { onSeekFrame((currentFrameMs - frameStepMs).coerceAtLeast(0L)) }
                        )
                        GlassTonalButton(
                            text = "+1f",
                            icon = Icons.Rounded.ChevronRight,
                            onClick = { onSeekFrame((currentFrameMs + frameStepMs).coerceAtMost(duration)) }
                        )
                    }
                    GlassTonalButton(
                        text = "Split (${edit.splitPointsMs.size})",
                        icon = Icons.Rounded.ContentCut,
                        onClick = {
                            onUpdateEdit { it.copy(splitPointsMs = (it.splitPointsMs + currentFrameMs).distinct().sorted()) }
                        }
                    )
                }
                ProSliderControl(
                    label = "Timeline Zoom",
                    value = timelineZoom,
                    valueRange = 1f..5f,
                    onValueChange = { timelineZoom = it },
                    defaultValue = 1f,
                    unitSuffix = "×",
                    decimalPlaces = 1
                )

                val trimStart = edit.trimStartMs.toFloat().coerceIn(0f, duration.toFloat())
                val trimEnd = (edit.trimEndMs.takeIf { it > 0L } ?: duration).toFloat().coerceIn(trimStart, duration.toFloat())
                Text(
                    "Trim Range: ${(trimStart / 1000f)}s – ${(trimEnd / 1000f)}s",
                    style = MaterialTheme.typography.labelMedium
                )
                RangeSlider(
                    value = trimStart..trimEnd,
                    onValueChange = { range ->
                        onUpdateEdit {
                            it.copy(
                                trimStartMs = range.start.roundToLong(),
                                trimEndMs = range.endInclusive.roundToLong().coerceAtLeast(range.start.roundToLong() + 200L)
                            )
                        }
                    },
                    valueRange = 0f..duration.toFloat()
                )

                Text("Speed (Slow Motion / Fast Motion)", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf(0.25f to "0.25× Slow", 0.5f to "0.5× Slow", 1.0f to "1.0× Normal", 1.5f to "1.5×", 2.0f to "2× Fast", 4.0f to "4×").forEach { (spd, lbl) ->
                        FilterChip(
                            selected = kotlin.math.abs(edit.speedMultiplier - spd) < 0.05f,
                            onClick = { onUpdateEdit { it.copy(speedMultiplier = spd) } },
                            label = { Text(lbl) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("Transition Effect", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    TransitionEffectType.entries.forEach { tr ->
                        FilterChip(
                            selected = edit.transitionType == tr,
                            onClick = { onUpdateEdit { it.copy(transitionType = tr) } },
                            label = { Text(tr.label) }
                        )
                    }
                }
            }
        }

        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Crop & Rotation", style = MaterialTheme.typography.titleSmall)
                GlassTonalButton(
                    text = "Rotate +90° (${edit.rotationDegrees}°)",
                    icon = Icons.Rounded.RotateRight,
                    onClick = { onUpdateEdit { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) } }
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                FilterChip(
                    selected = edit.cropLeft == 0f && edit.cropTop == 0f && edit.cropRight == 1f && edit.cropBottom == 1f,
                    onClick = { onUpdateEdit { it.copy(cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f) } },
                    label = { Text("Original") }
                )
                FilterChip(
                    selected = edit.cropLeft > 0.1f && edit.cropRight < 0.9f,
                    onClick = { onUpdateEdit { it.copy(cropLeft = 0.12f, cropTop = 0.05f, cropRight = 0.88f, cropBottom = 0.95f) } },
                    label = { Text("Center Tight") }
                )
                FilterChip(
                    selected = edit.cropTop > 0.12f && edit.cropBottom < 0.88f,
                    onClick = { onUpdateEdit { it.copy(cropLeft = 0f, cropTop = 0.15f, cropRight = 1f, cropBottom = 0.85f) } },
                    label = { Text("Cinema 21:9") }
                )
            }
            ProSliderControl("Crop Left", edit.cropLeft, 0f..0.45f, { v -> onUpdateEdit { it.copy(cropLeft = v) } })
            ProSliderControl("Crop Right", edit.cropRight, 0.55f..1f, { v -> onUpdateEdit { it.copy(cropRight = v) } }, defaultValue = 1f)
            ProSliderControl("Crop Top", edit.cropTop, 0f..0.45f, { v -> onUpdateEdit { it.copy(cropTop = v) } })
            ProSliderControl("Crop Bottom", edit.cropBottom, 0.55f..1f, { v -> onUpdateEdit { it.copy(cropBottom = v) } }, defaultValue = 1f)
        }

        GlassCard {
            Text("Text Overlays & Subtitles", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = edit.textOverlay,
                onValueChange = { txt -> onUpdateEdit { it.copy(textOverlay = txt) } },
                label = { Text("Title / Watermark Overlay") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextOverlayPosition.entries.forEach { pos ->
                    FilterChip(
                        selected = edit.textOverlayPosition == pos,
                        onClick = { onUpdateEdit { it.copy(textOverlayPosition = pos) } },
                        label = { Text(pos.label) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = edit.subtitleText,
                onValueChange = { txt -> onUpdateEdit { it.copy(subtitleText = txt) } },
                label = { Text("Subtitle Caption") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
    }
}

@Composable
fun AudioToolsPanel(
    audio: AudioParams,
    waveform: List<Float>,
    onImportBgMusic: (Uri) -> Unit,
    onUpdateAudio: ((AudioParams) -> AudioParams) -> Unit
) {
    val glass = LocalUltraGlass.current
    val bgPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportBgMusic(uri)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard {
            Text("Audio Waveform", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(10.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
            ) {
                val bars = if (waveform.isNotEmpty()) waveform else List(60) { 0.1f }
                val barW = (size.width / bars.size) * 0.65f
                val step = size.width / bars.size
                val midY = size.height * 0.5f
                bars.forEachIndexed { idx, amp ->
                    val h = (amp * size.height * (if (audio.muteOriginal) 0.15f else audio.originalVolume.coerceIn(0.2f, 1.5f))).coerceIn(4f, size.height)
                    drawRoundRect(
                        color = glass.accentCyan,
                        topLeft = Offset(idx * step, midY - h / 2f),
                        size = Size(barW.coerceAtLeast(2f), h),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
            }
        }

        GlassCard {
            ProSliderControl("Original Audio Volume", audio.originalVolume, 0f..2.0f, { v -> onUpdateAudio { it.copy(originalVolume = v) } }, defaultValue = 1.0f, unitSuffix = "×", decimalPlaces = 2)
            ProSwitchRow(
                title = "Mute Original Audio",
                checked = audio.muteOriginal,
                onCheckedChange = { c -> onUpdateAudio { it.copy(muteOriginal = c) } }
            )
            ProSwitchRow(
                title = "Audio Normalization",
                subtitle = "Automatic loudness boost & dynamic leveling",
                checked = audio.normalizeAudio,
                onCheckedChange = { c -> onUpdateAudio { it.copy(normalizeAudio = c) } }
            )
            ProSliderControl("Audio Noise Reduction", audio.noiseReduction, 0f..1f, { v -> onUpdateAudio { it.copy(noiseReduction = v) } })
            ProSliderControl("Fade In", audio.fadeInMs.toFloat(), 0f..5000f, { v -> onUpdateAudio { it.copy(fadeInMs = v.roundToLong()) } }, unitSuffix = " ms")
            ProSliderControl("Fade Out", audio.fadeOutMs.toFloat(), 0f..5000f, { v -> onUpdateAudio { it.copy(fadeOutMs = v.roundToLong()) } }, unitSuffix = " ms")
            ProSwitchRow(
                title = "Extract Audio Only (.m4a)",
                subtitle = "Export audio track without video stream",
                checked = audio.extractAudioOnly,
                onCheckedChange = { c -> onUpdateAudio { it.copy(extractAudioOnly = c) } }
            )
        }

        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Background Music Track", style = MaterialTheme.typography.titleSmall)
                    Text(
                        audio.bgMusicName ?: "None selected",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                GlassTonalButton(
                    text = if (audio.bgMusicName == null) "Import Audio" else "Replace",
                    icon = Icons.Rounded.AudioFile,
                    onClick = { bgPicker.launch(arrayOf("audio/*")) }
                )
            }
            if (audio.bgMusicUri != null) {
                Spacer(modifier = Modifier.height(6.dp))
                ProSliderControl("Background Music Volume", audio.bgMusicVolume, 0f..1.5f, { v -> onUpdateAudio { it.copy(bgMusicVolume = v) } }, defaultValue = 0.7f, unitSuffix = "×", decimalPlaces = 2)
                ProSwitchRow(
                    title = "Replace Original Audio Completely",
                    checked = audio.replaceOriginalAudio,
                    onCheckedChange = { c -> onUpdateAudio { it.copy(replaceOriginalAudio = c) } }
                )
            }
        }
    }
}

@Composable
fun ExportWorkspacePanel(
    asset: MediaAsset,
    exportConfig: ExportConfig,
    extractAudioOnly: Boolean,
    hardwareCaps: HardwareCapabilitiesInfo,
    lastExportedFile: File?,
    onUpdateExport: ((ExportConfig) -> ExportConfig) -> Unit,
    onExportNow: (Boolean) -> Unit,
    onShareFile: (File) -> Unit
) {
    val glass = LocalUltraGlass.current
    val durationSec = (asset.durationMs / 1000f).coerceAtLeast(1f)
    val estVideoMb = (exportConfig.bitrateMbps * exportConfig.qualityPreset.bitrateScale * durationSec) / 8f

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (asset.mediaType == MediaType.PHOTO) {
            GlassCard {
                Text("Photo Export Settings", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhotoExportFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = exportConfig.photoFormat == fmt,
                            onClick = { onUpdateExport { it.copy(photoFormat = fmt) } },
                            label = { Text(fmt.label) }
                        )
                    }
                }
                ProSliderControl("Compression Quality", exportConfig.photoQuality.toFloat(), 50f..100f, { v -> onUpdateExport { it.copy(photoQuality = v.toInt()) } }, defaultValue = 95f, unitSuffix = "%")
                ProSwitchRow(
                    title = "Preserve EXIF Camera Metadata",
                    checked = exportConfig.preserveExif,
                    onCheckedChange = { c -> onUpdateExport { it.copy(preserveExif = c) } }
                )
            }
        } else {
            GlassCard {
                Text("Output Resolution (Hardware-Verified)", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Device encoder max: ${hardwareCaps.maxSupportedWidth}×${hardwareCaps.maxSupportedHeight} • ${hardwareCaps.maxSupportedFps} FPS",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    ExportResolution.entries.forEach { res ->
                        val supported = HardwareCapabilities.isResolutionSupported(res, hardwareCaps)
                        FilterChip(
                            selected = exportConfig.resolution == res,
                            enabled = supported,
                            onClick = { onUpdateExport { it.copy(resolution = res) } },
                            label = { Text(if (supported) res.label else "${res.label} (N/A)") }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Frame Rate (FPS)", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf(24, 30, 60, 120).forEach { fps ->
                        val supported = HardwareCapabilities.isFpsSupported(fps, hardwareCaps)
                        FilterChip(
                            selected = exportConfig.fps == fps,
                            enabled = supported,
                            onClick = { onUpdateExport { it.copy(fps = fps) } },
                            label = { Text(if (supported) "$fps FPS" else "$fps (Unsupported)") }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Codec & Container", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    ExportCodec.entries.forEach { codec ->
                        val supported = codec == ExportCodec.H264 || hardwareCaps.supportsHevc
                        FilterChip(
                            selected = exportConfig.codec == codec,
                            enabled = supported,
                            onClick = { onUpdateExport { it.copy(codec = codec) } },
                            label = { Text(codec.label) }
                        )
                    }
                    ExportContainer.entries.forEach { cont ->
                        FilterChip(
                            selected = exportConfig.container == cont,
                            onClick = { onUpdateExport { it.copy(container = cont) } },
                            label = { Text(cont.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Quality Preset", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    ExportQualityPreset.entries.forEach { qp ->
                        FilterChip(
                            selected = exportConfig.qualityPreset == qp,
                            onClick = { onUpdateExport { it.copy(qualityPreset = qp) } },
                            label = { Text(qp.label) }
                        )
                    }
                }

                ProSliderControl("Target Bitrate", exportConfig.bitrateMbps.toFloat(), 2f..80f, { v -> onUpdateExport { it.copy(bitrateMbps = v.toInt()) } }, defaultValue = 14f, unitSuffix = " Mbps")

                Text(
                    text = if (extractAudioOnly) "Audio Extraction Mode (.m4a)" else String.format("Estimated Output Size: %.1f MB", estVideoMb),
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.accentCyan
                )
            }
        }

        GlassCard(elevated = true) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                GlassPrimaryButton(
                    text = "Export Now",
                    icon = Icons.Rounded.Bolt,
                    onClick = { onExportNow(true) },
                    modifier = Modifier.weight(1f),
                    testTag = "export_now_button"
                )
                GlassTonalButton(
                    text = "Add to Queue",
                    icon = Icons.Rounded.Download,
                    onClick = { onExportNow(false) },
                    modifier = Modifier.weight(1f),
                    testTag = "export_queue_button"
                )
            }

            if (lastExportedFile != null && lastExportedFile.exists()) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Last Verified Export", style = MaterialTheme.typography.titleSmall, color = glass.success)
                        Text(
                            "${lastExportedFile.name} • ${lastExportedFile.length() / 1024} KB",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    GlassTonalButton(
                        text = "Share",
                        icon = Icons.Rounded.Share,
                        onClick = { onShareFile(lastExportedFile) },
                        testTag = "share_export_button"
                    )
                }
            }
        }
    }
}
