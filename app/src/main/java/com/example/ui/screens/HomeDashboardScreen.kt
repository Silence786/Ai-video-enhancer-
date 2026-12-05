package com.example.ui.screens

import android.content.ClipDescription
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropTarget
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.AppSettings
import com.example.data.local.JobStatus
import com.example.data.local.ProcessingJobEntity
import com.example.data.model.BuiltInPresets
import com.example.data.model.HardwareCapabilitiesInfo
import com.example.data.model.MediaType
import com.example.data.model.StorageStats
import com.example.data.model.StudioPreset
import com.example.data.repository.StudioProject
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSectionHeader
import com.example.ui.components.GlassTonalButton
import com.example.ui.theme.LocalUltraGlass
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeDashboardScreen(
    projects: List<StudioProject>,
    jobs: List<ProcessingJobEntity>,
    settings: AppSettings,
    hardwareCaps: HardwareCapabilitiesInfo,
    storageStats: StorageStats,
    onImportUris: (List<Uri>, MediaType?) -> Unit,
    onOpenStudioTab: (Int) -> Unit,
    onOpenProject: (String) -> Unit,
    onApplyPresetAndOpenStudio: (StudioPreset) -> Unit,
    onOpenProjectsTab: () -> Unit,
    onOpenQueueTab: () -> Unit,
    onOpenSettingsTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalUltraGlass.current
    var isDragOver by remember { mutableStateOf(false) }

    val multiVisualPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        if (uris.isNotEmpty()) onImportUris(uris, null)
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        if (uris.isNotEmpty()) onImportUris(uris, MediaType.PHOTO)
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(6)
    ) { uris ->
        if (uris.isNotEmpty()) onImportUris(uris, MediaType.VIDEO)
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onImportUris(uris, MediaType.AUDIO)
    }

    val dragTarget = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) { isDragOver = true }
            override fun onExited(event: DragAndDropEvent) { isDragOver = false }
            override fun onEnded(event: DragAndDropEvent) { isDragOver = false }
            override fun onDrop(event: DragAndDropEvent): Boolean {
                isDragOver = false
                val clipData = event.toAndroidDragEvent().clipData ?: return false
                val uris = (0 until clipData.itemCount).mapNotNull { clipData.getItemAt(it).uri }
                if (uris.isNotEmpty()) {
                    onImportUris(uris, null)
                    return true
                }
                return false
            }
        }
    }

    val runningJobsCount = jobs.count { it.status == JobStatus.RUNNING.name || it.status == JobStatus.QUEUED.name }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .dragAndDropTarget(
                shouldStartDragAndDrop = { event ->
                    event.mimeTypes().any {
                        it.startsWith("image/") || it.startsWith("video/") || it.startsWith("audio/") ||
                            it == ClipDescription.MIMETYPE_TEXT_URILIST
                    }
                },
                target = dragTarget
            ),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Top Brand Header + Settings Shortcut
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.img_launcher_prism_1796459779137),
                        contentDescription = "ULTRA AI ENHANCER Logo",
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .border(1.dp, glass.glassBorder, RoundedCornerShape(13.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "ULTRA AI ENHANCER",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Pro Cinema & Photo Lab • iOS Glass Studio",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.accentCyan
                        )
                    }
                }
                IconButton(
                    onClick = onOpenSettingsTab,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(glass.glassSurface)
                        .border(1.dp, glass.glassBorder, CircleShape)
                        .testTag("home_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "User Settings",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // 2. Hero Welcome & Drop-Zone Card
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isDragOver) Modifier.border(2.dp, glass.accentCyan, RoundedCornerShape(24.dp))
                        else Modifier
                    ),
                shape = RoundedCornerShape(24.dp),
                elevated = true,
                contentPadding = PaddingValues(0.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_studio_1796459779861),
                        contentDescription = "Studio Ambient Banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x66070910),
                                        Color(0xEE0B0E17)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = glass.accentCyan.copy(alpha = 0.18f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = glass.accentCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isDragOver) "DROP MEDIA TO IMPORT" else "${settings.selectedAiModel.label} • READY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.accentCyan
                                )
                            }
                        }

                        Text(
                            text = "Transform Every Frame to Master 4K Clarity",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Import photos, videos, or audio. Real GPU OpenGL shaders, multi-band RGB sharpening, .cube LUTs, and Gemini AI restoration.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.8f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GlassPrimaryButton(
                                text = "Import Media",
                                icon = Icons.Rounded.AddPhotoAlternate,
                                onClick = {
                                    multiVisualPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                testTag = "home_import_media_button"
                            )
                            GlassTonalButton(
                                text = "AI Enhance",
                                icon = Icons.Rounded.AutoFixHigh,
                                onClick = {
                                    if (projects.isNotEmpty()) {
                                        onOpenProject(projects.first().id)
                                        onOpenStudioTab(0)
                                    } else {
                                        multiVisualPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                testTag = "home_ai_enhance_button"
                            )
                        }
                    }
                }
            }
        }

        // 3. Photo / Video / Audio Enhancer Shortcuts
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShortcutGlassCard(
                    title = "Photo Enhancer",
                    subtitle = "Upscale, Denoise & HDR",
                    icon = Icons.Rounded.PhotoCamera,
                    accent = glass.accentCyan,
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "home_photo_shortcut"
                )
                ShortcutGlassCard(
                    title = "Video Enhancer",
                    subtitle = "60/120 FPS & GL FX",
                    icon = Icons.Rounded.Videocam,
                    accent = glass.accentViolet,
                    onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "home_video_shortcut"
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShortcutGlassCard(
                    title = "Audio Lab Import",
                    subtitle = "Waveform, Noise & Mix",
                    icon = Icons.Rounded.AudioFile,
                    accent = glass.success,
                    onClick = {
                        audioPicker.launch(arrayOf("audio/*"))
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "home_audio_shortcut"
                )
                ShortcutGlassCard(
                    title = "AI Processing Status",
                    subtitle = if (runningJobsCount > 0) "$runningJobsCount active job(s)" else "Idle • ${hardwareCaps.maxSupportedWidth}×${hardwareCaps.maxSupportedHeight}",
                    icon = Icons.Rounded.AutoAwesome,
                    accent = glass.warning,
                    onClick = onOpenQueueTab,
                    modifier = Modifier.weight(1f),
                    testTag = "home_ai_status_card"
                )
            }
        }

        // 4. Enhancement Presets Carousel
        item {
            GlassSectionHeader(
                title = "Enhancement Presets",
                subtitle = "One-tap studio recipes"
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(BuiltInPresets.dashboardPresets, key = { it.id }) { preset ->
                    GlassCard(
                        modifier = Modifier
                            .width(210.dp)
                            .testTag("preset_card_${preset.id}"),
                        onClick = { onApplyPresetAndOpenStudio(preset) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(glass.accentCyan.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoFixHigh,
                                    contentDescription = null,
                                    tint = glass.accentCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = preset.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 5. Recent Projects
        item {
            GlassSectionHeader(
                title = "Recent Projects",
                subtitle = "${projects.size} saved locally",
                trailing = {
                    GlassTonalButton(
                        text = "All",
                        icon = Icons.Rounded.FolderOpen,
                        onClick = onOpenProjectsTab
                    )
                }
            )
        }
        if (projects.isEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        multiVisualPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_media_1796459781585),
                            contentDescription = "No recent projects",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Start Your First Enhancement",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Tap here to import a photo or video from your device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(projects.take(8), key = { it.id }) { proj ->
                        GlassCard(
                            modifier = Modifier
                                .width(190.dp)
                                .testTag("recent_project_${proj.id}"),
                            onClick = { onOpenProject(proj.id) },
                            contentPadding = PaddingValues(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(100.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!proj.thumbnailPath.isNullOrBlank() && File(proj.thumbnailPath).exists()) {
                                    AsyncImage(
                                        model = File(proj.thumbnailPath),
                                        contentDescription = proj.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.AudioFile,
                                        contentDescription = null,
                                        tint = glass.accentCyan,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = proj.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${proj.asset.mediaType.name} • ${proj.asset.resolutionLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 6. Processing History & Storage Information
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassCard(
                    modifier = Modifier.weight(1f),
                    onClick = onOpenQueueTab
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = glass.accentCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("History", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val completed = jobs.count { it.status == JobStatus.COMPLETED.name }
                    Text(
                        text = "$completed completed • ${jobs.size} total",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    jobs.firstOrNull()?.let { latest ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = glass.success,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = latest.title,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                GlassCard(
                    modifier = Modifier.weight(1f),
                    onClick = onOpenSettingsTab
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Storage, contentDescription = null, tint = glass.accentViolet)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Storage", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val usedMb = (storageStats.appFilesBytes + storageStats.cacheBytes + storageStats.exportsBytes) / (1024f * 1024f)
                    val freeGb = storageStats.freeDeviceBytes / (1024f * 1024f * 1024f)
                    Text(
                        text = String.format("%.1f MB app • %.1f GB free", usedMb, freeGb),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val ratio = if (storageStats.totalDeviceBytes > 0L) {
                        1f - (storageStats.freeDeviceBytes.toFloat() / storageStats.totalDeviceBytes)
                    } else 0.3f
                    LinearProgressIndicator(
                        progress = { ratio.coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = glass.accentViolet
                    )
                }
            }
        }

        // 7. Pro Feature Modules Showcase (Clickable deep links into Studio tabs)
        item {
            GlassSectionHeader(
                title = "Pro Studio Modules",
                subtitle = "Tap any engine to jump straight to its workspace"
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val modules = listOf(
                    Triple("Professional Sharpen Engine", "13 controls: Detail, Texture, Structure, Halo Reduction", 1 to Icons.Rounded.Tune),
                    Triple("RGB Color Sharpening", "8-band spectral sharpen + masking + channel gain", 2 to Icons.Rounded.ColorLens),
                    Triple("Color Grading & .cube LUTs", "RGB Curves, Lift/Gamma/Gain Wheels, HSL & Film LUTs", 3 to Icons.Rounded.Palette),
                    Triple("22 Video & Optical Effects", "Motion Blur, Glass Break, Neon Glow, Lens Flare, HDR", 4 to Icons.Rounded.BlurOn),
                    Triple("Timeline Editor & Audio Lab", "Trim, Split, Crop, Speed, Waveform, Mix & Extract", 5 to Icons.Rounded.MovieFilter)
                )
                modules.forEach { (title, desc, tabAndIcon) ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onOpenStudioTab(tabAndIcon.first) },
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(glass.accentCyan.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = tabAndIcon.second,
                                    contentDescription = null,
                                    tint = glass.accentCyan
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Open module",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutGlassCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    GlassCard(
        modifier = modifier.testTag(testTag),
        onClick = onClick
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
