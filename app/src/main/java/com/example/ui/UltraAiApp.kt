package com.example.ui

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.JobStatus
import com.example.ui.components.AnimatedNavIcon
import com.example.ui.components.GlassBackdrop
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioWorkspaceScreen
import com.example.ui.theme.LocalUltraGlass
import com.example.ui.theme.UltraAiTheme

private enum class AppDestination(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
) {
    HOME("Home", Icons.Outlined.Home, Icons.Rounded.Home),
    STUDIO("Studio", Icons.Outlined.AutoFixHigh, Icons.Rounded.AutoFixHigh),
    PROJECTS("Projects", Icons.Outlined.Folder, Icons.Rounded.Folder),
    QUEUE("Queue", Icons.Outlined.Queue, Icons.Rounded.Queue),
    SETTINGS("Settings", Icons.Outlined.Settings, Icons.Rounded.Settings)
}

@Composable
fun UltraAiApp(viewModel: StudioViewModel = viewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val jobs by viewModel.jobs.collectAsStateWithLifecycle()
    val sharpenProfiles by viewModel.sharpenProfiles.collectAsStateWithLifecycle()
    val hardwareCaps by viewModel.hardwareCaps.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val importedAssets by viewModel.importedAssets.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val originalBitmap by viewModel.originalBitmap.collectAsStateWithLifecycle()
    val processedBitmap by viewModel.processedBitmap.collectAsStateWithLifecycle()
    val isRenderingPreview by viewModel.isRenderingPreview.collectAsStateWithLifecycle()
    val audioWaveform by viewModel.audioWaveform.collectAsStateWithLifecycle()
    val videoFramePos by viewModel.videoFramePositionMs.collectAsStateWithLifecycle()
    val aiState by viewModel.aiAnalysisState.collectAsStateWithLifecycle()
    val cloudRestoreState by viewModel.cloudRestoreState.collectAsStateWithLifecycle()
    val endpointCheck by viewModel.endpointCheck.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val importError by viewModel.importError.collectAsStateWithLifecycle()
    val lastExportedFile by viewModel.lastExportedFile.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AppDestination.HOME) }
    var studioToolTab by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    importError?.let { errMsg ->
        AlertDialog(
            onDismissRequest = { viewModel.clearImportError() },
            title = { Text("Import Validation Error") },
            text = { Text(errMsg) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearImportError() }) { Text("OK") }
            }
        )
    }

    if (currentTab != AppDestination.HOME) {
        BackHandler { currentTab = AppDestination.HOME }
    }

    UltraAiTheme(themeMode = settings.themeMode) {
        val glass = LocalUltraGlass.current
        val config = LocalConfiguration.current
        val isWideScreen = config.screenWidthDp >= 600 ||
            config.orientation == Configuration.ORIENTATION_LANDSCAPE && config.screenWidthDp >= 580

        val activeQueueCount = jobs.count {
            it.status == JobStatus.RUNNING.name || it.status == JobStatus.QUEUED.name
        }

        GlassBackdrop(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.statusBars,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!isWideScreen) {
                        NavigationBar(
                            containerColor = glass.glassSurfaceElevated,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            AppDestination.entries.forEach { dest ->
                                val selected = currentTab == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = dest },
                                    icon = {
                                        if (dest == AppDestination.QUEUE && activeQueueCount > 0) {
                                            BadgedBox(badge = { Badge { Text("$activeQueueCount") } }) {
                                                AnimatedNavIcon(dest.icon, dest.selectedIcon, selected, dest.label)
                                            }
                                        } else {
                                            AnimatedNavIcon(dest.icon, dest.selectedIcon, selected, dest.label)
                                        }
                                    },
                                    label = { Text(dest.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        indicatorColor = glass.accentCyan.copy(alpha = 0.16f)
                                    )
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isWideScreen) {
                        NavigationRail(
                            containerColor = glass.glassSurfaceElevated,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            AppDestination.entries.forEach { dest ->
                                val selected = currentTab == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = dest },
                                    icon = {
                                        AnimatedNavIcon(dest.icon, dest.selectedIcon, selected, dest.label)
                                    },
                                    label = { Text(dest.label) }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        AnimatedContent(
                            targetState = currentTab,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "screenTransition"
                        ) { dest ->
                            when (dest) {
                                AppDestination.HOME -> HomeDashboardScreen(
                                    projects = projects,
                                    jobs = jobs,
                                    settings = settings,
                                    hardwareCaps = hardwareCaps,
                                    storageStats = storageStats,
                                    onImportUris = { uris, forced ->
                                        viewModel.importMediaUris(uris, forced) {
                                            currentTab = AppDestination.STUDIO
                                        }
                                    },
                                    onOpenStudioTab = { toolIdx ->
                                        studioToolTab = toolIdx
                                        currentTab = AppDestination.STUDIO
                                    },
                                    onOpenProject = { id ->
                                        viewModel.openProject(id)
                                        currentTab = AppDestination.STUDIO
                                    },
                                    onApplyPresetAndOpenStudio = { preset ->
                                        if (activeProject != null) {
                                            viewModel.applyPresetSuite(preset.suite)
                                            currentTab = AppDestination.STUDIO
                                        } else if (projects.isNotEmpty()) {
                                            viewModel.openProject(projects.first().id)
                                            viewModel.applyPresetSuite(preset.suite)
                                            currentTab = AppDestination.STUDIO
                                        } else {
                                            currentTab = AppDestination.STUDIO
                                        }
                                    },
                                    onOpenProjectsTab = { currentTab = AppDestination.PROJECTS },
                                    onOpenQueueTab = { currentTab = AppDestination.QUEUE },
                                    onOpenSettingsTab = { currentTab = AppDestination.SETTINGS }
                                )

                                AppDestination.STUDIO -> StudioWorkspaceScreen(
                                    activeProject = activeProject,
                                    importedAssets = importedAssets,
                                    originalBitmap = originalBitmap,
                                    processedBitmap = processedBitmap,
                                    isRenderingPreview = isRenderingPreview,
                                    audioWaveform = audioWaveform,
                                    videoFramePositionMs = videoFramePos,
                                    aiState = aiState,
                                    cloudRestoreState = cloudRestoreState,
                                    sharpenProfiles = sharpenProfiles,
                                    hardwareCaps = hardwareCaps,
                                    lastExportedFile = lastExportedFile,
                                    canUndo = canUndo,
                                    canRedo = canRedo,
                                    selectedTabIndex = studioToolTab,
                                    onSelectTab = { studioToolTab = it },
                                    onImportUris = { uris -> viewModel.importMediaUris(uris) },
                                    onReplaceMedia = { uri -> viewModel.replaceActiveMedia(uri) },
                                    onSelectImportedAsset = { asset -> viewModel.createAndOpenProject(asset) },
                                    onRemoveAsset = { id -> viewModel.removeImportedAsset(id) },
                                    onUpdateSuite = { fn -> viewModel.updateSuite(true, fn) },
                                    onUndo = { viewModel.undo() },
                                    onRedo = { viewModel.redo() },
                                    onResetSharpen = { viewModel.resetSharpen() },
                                    onResetAll = { viewModel.resetAllEnhancements() },
                                    onSaveSharpenProfile = { name -> viewModel.saveSharpenProfile(name) },
                                    onDeleteSharpenProfile = { name -> viewModel.deleteSharpenProfile(name) },
                                    onImportCubeLut = { uri -> viewModel.importCustomCubeLut(uri) },
                                    onImportBgMusic = { uri -> viewModel.importBackgroundMusic(uri) },
                                    onSeekVideoFrame = { ms -> viewModel.seekVideoFrame(ms) },
                                    onRunAiAnalysis = { viewModel.runAiSceneAnalysis() },
                                    onRunCloudRestore = { viewModel.runCloudPhotoRestore() },
                                    onExportNow = { priority ->
                                        viewModel.enqueueExport(priority)
                                        currentTab = AppDestination.QUEUE
                                    },
                                    onShareFile = { file ->
                                        viewModel.buildShareIntent(file)?.let { intent ->
                                            context.startActivity(android.content.Intent.createChooser(intent, "Share Enhanced Media"))
                                        }
                                    }
                                )

                                AppDestination.PROJECTS -> ProjectsScreen(
                                    projects = projects,
                                    autoSaveEnabled = settings.autoSaveProjects,
                                    onCreateFromUri = { uris ->
                                        viewModel.importMediaUris(uris) { currentTab = AppDestination.STUDIO }
                                    },
                                    onOpenProject = { id ->
                                        viewModel.openProject(id)
                                        currentTab = AppDestination.STUDIO
                                    },
                                    onRenameProject = { id, name -> viewModel.renameProject(id, name) },
                                    onDuplicateProject = { id -> viewModel.duplicateProject(id) },
                                    onDeleteProject = { id -> viewModel.deleteProject(id) },
                                    onShareFile = { file ->
                                        viewModel.buildShareIntent(file)?.let { intent ->
                                            context.startActivity(android.content.Intent.createChooser(intent, "Share Export"))
                                        }
                                    }
                                )

                                AppDestination.QUEUE -> QueueScreen(
                                    jobs = jobs,
                                    onPauseJob = { viewModel.pauseJob(it) },
                                    onResumeJob = { viewModel.resumeJob(it) },
                                    onCancelJob = { viewModel.cancelJob(it) },
                                    onBoostPriority = { viewModel.boostJobPriority(it) },
                                    onClearHistory = { viewModel.clearJobHistory() },
                                    onShareFile = { file ->
                                        viewModel.buildShareIntent(file)?.let { intent ->
                                            context.startActivity(android.content.Intent.createChooser(intent, "Share Export"))
                                        }
                                    }
                                )

                                AppDestination.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    hardwareCaps = hardwareCaps,
                                    storageStats = storageStats,
                                    hasCustomKey = viewModel.hasCustomApiKey(),
                                    maskedKey = viewModel.readCustomApiKeyMasked(),
                                    endpointCheck = endpointCheck,
                                    onUpdateSettings = { viewModel.updateSettings(it) },
                                    onSaveCustomApiKey = { viewModel.saveCustomApiKey(it) },
                                    onTestEndpoint = { viewModel.testCustomEndpoint(it) },
                                    onClearCache = { viewModel.clearAppCache() },
                                    onResetAllSettings = { viewModel.resetAllSettings() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
