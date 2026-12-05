package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.model.CustomSharpenProfile
import com.example.data.model.EnhancementSuite
import com.example.data.model.HardwareCapabilitiesInfo
import com.example.data.model.MediaAsset
import com.example.data.model.MediaType
import com.example.data.repository.StudioProject
import com.example.engine.VideoGlEffectFactory
import com.example.ui.AiAnalysisUiState
import com.example.ui.CloudRestoreUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTonalButton
import com.example.ui.theme.LocalUltraGlass
import java.io.File
import kotlin.math.roundToInt

private val STUDIO_TABS = listOf(
    "AI Enhance",
    "Sharpen Pro",
    "RGB Sharpen",
    "Color Grade",
    "Effects FX",
    "Edit & Cut",
    "Audio Lab",
    "Export"
)

@OptIn(UnstableApi::class)
@Composable
fun StudioWorkspaceScreen(
    activeProject: StudioProject?,
    importedAssets: List<MediaAsset>,
    originalBitmap: Bitmap?,
    processedBitmap: Bitmap?,
    isRenderingPreview: Boolean,
    audioWaveform: List<Float>,
    videoFramePositionMs: Long,
    aiState: AiAnalysisUiState,
    cloudRestoreState: CloudRestoreUiState,
    sharpenProfiles: List<CustomSharpenProfile>,
    hardwareCaps: HardwareCapabilitiesInfo,
    lastExportedFile: File?,
    canUndo: Boolean,
    canRedo: Boolean,
    selectedTabIndex: Int,
    onSelectTab: (Int) -> Unit,
    onImportUris: (List<Uri>) -> Unit,
    onReplaceMedia: (Uri) -> Unit,
    onSelectImportedAsset: (MediaAsset) -> Unit,
    onRemoveAsset: (String) -> Unit,
    onUpdateSuite: ((EnhancementSuite) -> EnhancementSuite) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onResetSharpen: () -> Unit,
    onResetAll: () -> Unit,
    onSaveSharpenProfile: (String) -> Unit,
    onDeleteSharpenProfile: (String) -> Unit,
    onImportCubeLut: (Uri) -> Unit,
    onImportBgMusic: (Uri) -> Unit,
    onSeekVideoFrame: (Long) -> Unit,
    onRunAiAnalysis: () -> Unit,
    onRunCloudRestore: () -> Unit,
    onExportNow: (Boolean) -> Unit,
    onShareFile: (File) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalUltraGlass.current
    val context = LocalContext.current

    val visualPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris -> if (uris.isNotEmpty()) onImportUris(uris) }

    val replacePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onReplaceMedia(uri) }

    if (activeProject == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(elevated = true) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_media_1796459781585),
                    contentDescription = "Empty Studio",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text("No Media Loaded in Studio", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Import a photo, video, or audio file to access AI Enhancement, Professional Sharpening, RGB Color Grading, Effects, Timeline Editor, and Export.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))
                GlassPrimaryButton(
                    text = "Import Media",
                    icon = Icons.Rounded.AddPhotoAlternate,
                    onClick = {
                        visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "studio_empty_import_button"
                )
            }
        }
        return
    }

    val asset = activeProject.asset
    val suite = activeProject.suite
    var liveVideoMode by remember(activeProject.id) { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        // Top Toolbar: Project Title, Undo/Redo, Reset, Compare/Live Video
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeProject.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${asset.resolutionLabel} • ${asset.formattedSize}" +
                        if (asset.mediaType == MediaType.VIDEO) " • ${asset.formattedDuration} • ${asset.frameRate.roundToInt()}fps • ${asset.videoCodec}"
                        else if (asset.mediaType == MediaType.AUDIO) " • ${asset.formattedDuration} • ${asset.audioCodec}"
                        else " • ${asset.mimeType}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                }
                IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                }
                IconButton(onClick = onResetAll, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset All")
                }
            }
        }

        // Imported Multi-File Bin Chips + Replace/Remove Actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassTonalButton(
                text = "Replace",
                icon = Icons.Rounded.SwapHoriz,
                onClick = {
                    replacePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                }
            )
            GlassTonalButton(
                text = "Remove",
                icon = Icons.Rounded.DeleteOutline,
                accentColor = glass.danger,
                onClick = { onRemoveAsset(asset.id) }
            )
            importedAssets.forEach { binAsset ->
                FilterChip(
                    selected = binAsset.id == asset.id,
                    onClick = { onSelectImportedAsset(binAsset) },
                    label = { Text(binAsset.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }

        // Preview Viewport (Before/After Split Slider OR Live Media3 ExoPlayer with GlEffects OR Audio Player)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(235.dp)
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF05070D))
                .border(1.dp, glass.glassBorder, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (asset.mediaType == MediaType.AUDIO || (asset.mediaType == MediaType.VIDEO && liveVideoMode)) {
                LiveExoPlayerViewport(
                    mediaPath = asset.localCachePath.orEmpty(),
                    suite = suite,
                    isAudioOnly = asset.mediaType == MediaType.AUDIO
                )
            } else {
                BeforeAfterSplitPreview(
                    original = originalBitmap,
                    processed = processedBitmap,
                    isRendering = isRenderingPreview
                )
            }

            if (asset.mediaType == MediaType.VIDEO) {
                Surface(
                    onClick = { liveVideoMode = !liveVideoMode },
                    shape = RoundedCornerShape(99.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (liveVideoMode) Icons.Rounded.Compare else Icons.Rounded.PlayArrow,
                            contentDescription = "Toggle Video / Compare",
                            tint = glass.accentCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (liveVideoMode) "A/B Split" else "Live Video GL",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Scrollable 8-Tab Pro Tool Dock
        ScrollableTabRow(
            selectedTabIndex = selectedTabIndex,
            containerColor = Color.Transparent,
            contentColor = glass.accentCyan,
            edgePadding = 12.dp,
            divider = {}
        ) {
            STUDIO_TABS.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTabIndex == idx,
                    onClick = { onSelectTab(idx) },
                    text = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selectedTabIndex == idx) glass.accentCyan else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    modifier = Modifier.testTag("studio_tab_$idx")
                )
            }
        }

        // Active Tool Panel
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                when (selectedTabIndex) {
                    0 -> AiEnhanceToolPanel(
                        mediaType = asset.mediaType,
                        suite = suite,
                        aiState = aiState,
                        cloudRestoreState = cloudRestoreState,
                        onRunAiAnalysis = onRunAiAnalysis,
                        onRunCloudRestore = onRunCloudRestore,
                        onUpdateSuite = onUpdateSuite
                    )
                    1 -> SharpenEngineToolPanel(
                        sharpen = suite.sharpen,
                        customProfiles = sharpenProfiles,
                        onUpdateSharpen = { fn -> onUpdateSuite { s -> s.copy(sharpen = fn(s.sharpen)) } },
                        onResetSharpen = onResetSharpen,
                        onSaveProfile = onSaveSharpenProfile,
                        onDeleteProfile = onDeleteSharpenProfile
                    )
                    2 -> RgbColorSharpenToolPanel(
                        rgb = suite.rgbSharpen,
                        onUpdateRgb = { fn -> onUpdateSuite { s -> s.copy(rgbSharpen = fn(s.rgbSharpen)) } }
                    )
                    3 -> ColorGradingToolPanel(
                        color = suite.color,
                        onUpdateColor = { fn -> onUpdateSuite { s -> s.copy(color = fn(s.color)) } },
                        onImportCustomLut = onImportCubeLut
                    )
                    4 -> EffectsLibraryToolPanel(
                        effects = suite.effects,
                        onUpdateEffects = { fn -> onUpdateSuite { s -> s.copy(effects = fn(s.effects)) } }
                    )
                    5 -> VideoEditorToolPanel(
                        asset = asset,
                        edit = suite.videoEdit,
                        currentFrameMs = videoFramePositionMs,
                        onSeekFrame = onSeekVideoFrame,
                        onUpdateEdit = { fn -> onUpdateSuite { s -> s.copy(videoEdit = fn(s.videoEdit)) } }
                    )
                    6 -> AudioToolsPanel(
                        audio = suite.audio,
                        waveform = audioWaveform,
                        onImportBgMusic = onImportBgMusic,
                        onUpdateAudio = { fn -> onUpdateSuite { s -> s.copy(audio = fn(s.audio)) } }
                    )
                    7 -> ExportWorkspacePanel(
                        asset = asset,
                        exportConfig = suite.export,
                        extractAudioOnly = suite.audio.extractAudioOnly,
                        hardwareCaps = hardwareCaps,
                        lastExportedFile = lastExportedFile,
                        onUpdateExport = { fn -> onUpdateSuite { s -> s.copy(export = fn(s.export)) } },
                        onExportNow = onExportNow,
                        onShareFile = onShareFile
                    )
                }
            }
        }
    }
}

@Composable
private fun BeforeAfterSplitPreview(
    original: Bitmap?,
    processed: Bitmap?,
    isRendering: Boolean
) {
    val glass = LocalUltraGlass.current
    var splitFraction by remember { mutableFloatStateOf(0.55f) }

    if (original == null) {
        CircularProgressIndicator(color = glass.accentCyan)
        return
    }

    val afterBmp = processed ?: original
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    splitFraction = (splitFraction + dragAmount / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                }
            }
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val splitPx = totalWidthPx * splitFraction

        // Base: AFTER (processed)
        Image(
            bitmap = afterBmp.asImageBitmap(),
            contentDescription = "Enhanced After Preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        // Clipped Left Overlay: BEFORE (original)
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(with(density) { splitPx.toDp() })
                .clipToBounds()
        ) {
            Image(
                bitmap = original.asImageBitmap(),
                contentDescription = "Original Before Preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxHeight()
                    .width(this@BoxWithConstraints.maxWidth)
            )
        }

        // Vertical Divider Line + Handle
        Box(
            modifier = Modifier
                .offset { IntOffset(splitPx.roundToInt() - 1, 0) }
                .fillMaxHeight()
                .width(2.dp)
                .background(Color.White.copy(alpha = 0.9f))
        )
        Box(
            modifier = Modifier
                .offset { IntOffset(splitPx.roundToInt() - 14, 96) }
                .size(28.dp)
                .clip(CircleShape)
                .background(glass.accentCyan)
                .border(2.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Compare,
                contentDescription = "Drag Before After Split",
                tint = Color.Black,
                modifier = Modifier.size(16.dp)
            )
        }

        // Before / After Labels
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color.Black.copy(alpha = 0.6f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = "BEFORE",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = glass.accentCyan.copy(alpha = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
        ) {
            Text(
                text = if (isRendering) "RENDERING..." else "AFTER",
                style = MaterialTheme.typography.labelSmall,
                color = Color.Black,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun LiveExoPlayerViewport(
    mediaPath: String,
    suite: EnhancementSuite,
    isAudioOnly: Boolean
) {
    val context = LocalContext.current
    val player = remember(mediaPath) {
        ExoPlayer.Builder(context).build().apply {
            if (mediaPath.isNotBlank()) {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(File(mediaPath))))
                prepare()
            }
        }
    }

    LaunchedEffect(suite, isAudioOnly) {
        if (!isAudioOnly) {
            player.setVideoEffects(VideoGlEffectFactory.buildPreviewVideoEffects(suite))
        }
        player.volume = if (suite.audio.muteOriginal) 0f else suite.audio.originalVolume.coerceIn(0f, 1f)
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    if (isAudioOnly) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Rounded.AudioFile,
                    contentDescription = "Audio Track",
                    tint = LocalUltraGlass.current.accentCyan,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text("Audio Preview Player", style = MaterialTheme.typography.titleSmall, color = Color.White)
            }
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = true
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}
