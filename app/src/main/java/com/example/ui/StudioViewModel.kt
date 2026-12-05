package com.example.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AiModelOption
import com.example.data.local.AppDatabase
import com.example.data.local.AppLanguage
import com.example.data.local.AppSettings
import com.example.data.local.AppSettingsDataStore
import com.example.data.local.PreviewQuality
import com.example.data.local.ProcessingJobEntity
import com.example.data.local.SecureCredentialStore
import com.example.data.model.CustomSharpenProfile
import com.example.data.model.EnhancementSuite
import com.example.data.model.ExportConfig
import com.example.data.model.HardwareCapabilitiesInfo
import com.example.data.model.ImportValidationResult
import com.example.data.model.MediaAsset
import com.example.data.model.MediaType
import com.example.data.model.SharpenParams
import com.example.data.model.StorageStats
import com.example.data.repository.StudioProject
import com.example.data.repository.StudioRepository
import com.example.engine.AiEnhancementEngine
import com.example.engine.AiSceneAnalysisResult
import com.example.engine.BackgroundTaskManager
import com.example.engine.BitmapProcessingEngine
import com.example.engine.CubeLutParser
import com.example.engine.EndpointCheckResult
import com.example.engine.HardwareCapabilities
import com.example.engine.MediaInspector
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface AiAnalysisUiState {
    data object Idle : AiAnalysisUiState
    data object Loading : AiAnalysisUiState
    data class Success(val result: AiSceneAnalysisResult) : AiAnalysisUiState
    data class Error(val message: String) : AiAnalysisUiState
}

sealed interface CloudRestoreUiState {
    data object Idle : CloudRestoreUiState
    data object Loading : CloudRestoreUiState
    data class Success(val bitmap: Bitmap) : CloudRestoreUiState
    data class Error(val message: String) : CloudRestoreUiState
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val db = AppDatabase.getInstance(appContext)
    private val repository = StudioRepository(db)
    private val settingsStore = AppSettingsDataStore(appContext)
    private val credentialStore = SecureCredentialStore(appContext)
    private val taskManager = BackgroundTaskManager(appContext, repository, viewModelScope)

    val projects: StateFlow<List<StudioProject>> = repository.projectsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val jobs: StateFlow<List<ProcessingJobEntity>> = repository.jobsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sharpenProfiles: StateFlow<List<CustomSharpenProfile>> = repository.sharpenProfilesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _hardwareCaps = MutableStateFlow(HardwareCapabilities.inspect(appContext))
    val hardwareCaps: StateFlow<HardwareCapabilitiesInfo> = _hardwareCaps.asStateFlow()

    private val _storageStats = MutableStateFlow(HardwareCapabilities.queryStorageStats(appContext))
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _importedAssets = MutableStateFlow<List<MediaAsset>>(emptyList())
    val importedAssets: StateFlow<List<MediaAsset>> = _importedAssets.asStateFlow()

    private val _activeProject = MutableStateFlow<StudioProject?>(null)
    val activeProject: StateFlow<StudioProject?> = _activeProject.asStateFlow()

    private val _originalBitmap = MutableStateFlow<Bitmap?>(null)
    val originalBitmap: StateFlow<Bitmap?> = _originalBitmap.asStateFlow()

    private val _processedBitmap = MutableStateFlow<Bitmap?>(null)
    val processedBitmap: StateFlow<Bitmap?> = _processedBitmap.asStateFlow()

    private val _isRenderingPreview = MutableStateFlow(false)
    val isRenderingPreview: StateFlow<Boolean> = _isRenderingPreview.asStateFlow()

    private val _audioWaveform = MutableStateFlow<List<Float>>(emptyList())
    val audioWaveform: StateFlow<List<Float>> = _audioWaveform.asStateFlow()

    private val _aiAnalysisState = MutableStateFlow<AiAnalysisUiState>(AiAnalysisUiState.Idle)
    val aiAnalysisState: StateFlow<AiAnalysisUiState> = _aiAnalysisState.asStateFlow()

    private val _cloudRestoreState = MutableStateFlow<CloudRestoreUiState>(CloudRestoreUiState.Idle)
    val cloudRestoreState: StateFlow<CloudRestoreUiState> = _cloudRestoreState.asStateFlow()

    private val _endpointCheck = MutableStateFlow<EndpointCheckResult?>(null)
    val endpointCheck: StateFlow<EndpointCheckResult?> = _endpointCheck.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _importError = MutableStateFlow<String?>(null)
    val importError: StateFlow<String?> = _importError.asStateFlow()

    private val _videoFramePositionMs = MutableStateFlow(0L)
    val videoFramePositionMs: StateFlow<Long> = _videoFramePositionMs.asStateFlow()

    private val _lastExportedFile = MutableStateFlow<File?>(null)
    val lastExportedFile: StateFlow<File?> = _lastExportedFile.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val undoStack = ArrayDeque<EnhancementSuite>()
    private val redoStack = ArrayDeque<EnhancementSuite>()
    private var previewRenderJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.recoverInterruptedJobs()
            refreshStorageStats()
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun clearImportError() {
        _importError.value = null
    }

    fun refreshStorageStats() {
        viewModelScope.launch(Dispatchers.IO) {
            _storageStats.value = HardwareCapabilities.queryStorageStats(appContext)
        }
    }

    fun importMediaUris(
        uris: List<Uri>,
        forcedType: MediaType? = null,
        onOpenedInStudio: () -> Unit = {}
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            var firstValid: MediaAsset? = null
            val added = mutableListOf<MediaAsset>()
            val errors = mutableListOf<String>()

            for (uri in uris) {
                when (val res = MediaInspector.inspectAndCacheImport(appContext, uri, forcedType)) {
                    is ImportValidationResult.Valid -> {
                        added.add(res.asset)
                        if (firstValid == null) firstValid = res.asset
                    }
                    is ImportValidationResult.Error -> {
                        errors.add(if (res.fileName.isNotBlank()) "${res.fileName}: ${res.message}" else res.message)
                    }
                }
            }

            if (added.isNotEmpty()) {
                _importedAssets.value = (added + _importedAssets.value).distinctBy { it.id }
                firstValid?.let { asset ->
                    createAndOpenProject(asset)
                    onOpenedInStudio()
                }
                refreshStorageStats()
            }

            if (errors.isNotEmpty()) {
                _importError.value = errors.joinToString("\n")
            } else if (added.isNotEmpty()) {
                _statusMessage.value = "Imported ${added.size} file(s). Original media preserved."
            }
        }
    }

    fun replaceActiveMedia(uri: Uri) {
        val current = _activeProject.value ?: return
        viewModelScope.launch {
            when (val res = MediaInspector.inspectAndCacheImport(appContext, uri, current.asset.mediaType)) {
                is ImportValidationResult.Valid -> {
                    val updated = current.copy(
                        asset = res.asset,
                        thumbnailPath = res.asset.thumbnailPath,
                        updatedAt = System.currentTimeMillis()
                    )
                    _activeProject.value = updated
                    repository.createOrSaveProject(updated)
                    loadPreviewAndWaveform(updated)
                    _statusMessage.value = "Replaced media with ${res.asset.displayName}"
                }
                is ImportValidationResult.Error -> _importError.value = res.message
            }
        }
    }

    fun removeImportedAsset(assetId: String) {
        val target = _importedAssets.value.find { it.id == assetId }
        _importedAssets.value = _importedAssets.value.filterNot { it.id == assetId }
        target?.localCachePath?.let { path -> runCatching { File(path).delete() } }
        if (_activeProject.value?.asset?.id == assetId) {
            _activeProject.value = null
            _originalBitmap.value = null
            _processedBitmap.value = null
        }
        refreshStorageStats()
    }

    fun createAndOpenProject(asset: MediaAsset, initialSuite: EnhancementSuite? = null) {
        viewModelScope.launch {
            val s = settings.value
            val caps = _hardwareCaps.value
            val safeRes = if (HardwareCapabilities.isResolutionSupported(s.defaultResolution, caps)) {
                s.defaultResolution
            } else {
                com.example.data.model.ExportResolution.RES_1080P
            }
            val safeFps = if (HardwareCapabilities.isFpsSupported(s.defaultFps, caps)) s.defaultFps else 30

            val suite = (initialSuite ?: EnhancementSuite(
                export = ExportConfig(
                    resolution = safeRes,
                    fps = safeFps,
                    codec = s.defaultCodec,
                    preserveExif = !s.stripLocationExifOnExport
                )
            )).let { base ->
                if (asset.mediaType == MediaType.VIDEO) {
                    base.copy(
                        videoEdit = base.videoEdit.copy(
                            trimStartMs = 0L,
                            trimEndMs = asset.durationMs
                        )
                    )
                } else base
            }

            val now = System.currentTimeMillis()
            val project = StudioProject(
                id = UUID.randomUUID().toString(),
                name = asset.displayName.substringBeforeLast('.').ifBlank { "Untitled Project" },
                asset = asset,
                suite = suite,
                thumbnailPath = asset.thumbnailPath,
                lastExportPath = null,
                lastExportAt = null,
                createdAt = now,
                updatedAt = now
            )
            undoStack.clear()
            redoStack.clear()
            updateUndoRedoFlags()
            _activeProject.value = project
            _aiAnalysisState.value = AiAnalysisUiState.Idle
            _cloudRestoreState.value = CloudRestoreUiState.Idle
            _lastExportedFile.value = null
            repository.createOrSaveProject(project)
            loadPreviewAndWaveform(project)
        }
    }

    fun openProject(projectId: String) {
        viewModelScope.launch {
            val loaded = repository.getProject(projectId) ?: return@launch
            undoStack.clear()
            redoStack.clear()
            updateUndoRedoFlags()
            _activeProject.value = loaded
            _aiAnalysisState.value = AiAnalysisUiState.Idle
            _cloudRestoreState.value = CloudRestoreUiState.Idle
            _lastExportedFile.value = loaded.lastExportPath?.let { File(it) }?.takeIf { it.exists() }
            loadPreviewAndWaveform(loaded)
        }
    }

    fun renameProject(projectId: String, newName: String) {
        viewModelScope.launch {
            repository.renameProject(projectId, newName)
            if (_activeProject.value?.id == projectId) {
                _activeProject.value = _activeProject.value?.copy(name = newName)
            }
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            repository.duplicateProject(projectId)
            _statusMessage.value = "Project duplicated."
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            if (_activeProject.value?.id == projectId) {
                _activeProject.value = null
                _originalBitmap.value = null
                _processedBitmap.value = null
            }
            _statusMessage.value = "Project deleted."
        }
    }

    fun updateSuite(recordUndo: Boolean = true, transform: (EnhancementSuite) -> EnhancementSuite) {
        val current = _activeProject.value ?: return
        val nextSuite = transform(current.suite)
        if (nextSuite == current.suite) return

        if (recordUndo) {
            if (undoStack.size >= 30) undoStack.removeFirst()
            undoStack.addLast(current.suite)
            redoStack.clear()
            updateUndoRedoFlags()
        }

        val updated = current.copy(suite = nextSuite, updatedAt = System.currentTimeMillis())
        _activeProject.value = updated

        if (settings.value.autoSaveProjects) {
            viewModelScope.launch(Dispatchers.IO) {
                repository.createOrSaveProject(updated)
            }
        }
        schedulePreviewRender(updated)
    }

    fun undo() {
        val current = _activeProject.value ?: return
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(current.suite)
        updateUndoRedoFlags()
        val updated = current.copy(suite = prev, updatedAt = System.currentTimeMillis())
        _activeProject.value = updated
        schedulePreviewRender(updated)
    }

    fun redo() {
        val current = _activeProject.value ?: return
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(current.suite)
        updateUndoRedoFlags()
        val updated = current.copy(suite = next, updatedAt = System.currentTimeMillis())
        _activeProject.value = updated
        schedulePreviewRender(updated)
    }

    private fun updateUndoRedoFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    fun applyPresetSuite(presetSuite: EnhancementSuite) {
        updateSuite { current ->
            presetSuite.copy(
                videoEdit = current.videoEdit,
                audio = current.audio,
                export = current.export
            )
        }
        _statusMessage.value = "Preset applied."
    }

    fun resetSharpen() {
        updateSuite { it.copy(sharpen = SharpenParams()) }
    }

    fun resetAllEnhancements() {
        updateSuite { current ->
            EnhancementSuite(
                videoEdit = current.videoEdit.copy(
                    cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f,
                    rotationDegrees = 0, speedMultiplier = 1f,
                    textOverlay = "", subtitleText = ""
                ),
                export = current.export
            )
        }
        _statusMessage.value = "All enhancements reset to original."
    }

    fun saveSharpenProfile(name: String) {
        val current = _activeProject.value ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.saveSharpenProfile(name, current.suite.sharpen)
            _statusMessage.value = "Saved sharpen profile '$name'."
        }
    }

    fun deleteSharpenProfile(name: String) {
        viewModelScope.launch { repository.deleteSharpenProfile(name) }
    }

    fun importCustomCubeLut(uri: Uri) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { CubeLutParser.importAndParse(appContext, uri) }
            res.onSuccess { (path, lut) ->
                updateSuite { suite ->
                    suite.copy(
                        color = suite.color.copy(
                            lutPreset = com.example.data.model.FilmLutPreset.CUSTOM_CUBE,
                            customLutPath = path,
                            customLutName = lut.title
                        )
                    )
                }
                _statusMessage.value = "Loaded .cube LUT: ${lut.title} (${lut.size}³)"
            }.onFailure { err ->
                _importError.value = err.localizedMessage ?: "Invalid .cube LUT file."
            }
        }
    }

    fun importBackgroundMusic(uri: Uri) {
        viewModelScope.launch {
            when (val res = MediaInspector.inspectAndCacheImport(appContext, uri, MediaType.AUDIO)) {
                is ImportValidationResult.Valid -> {
                    updateSuite { suite ->
                        suite.copy(
                            audio = suite.audio.copy(
                                bgMusicUri = res.asset.uriString,
                                bgMusicName = res.asset.displayName
                            )
                        )
                    }
                    _statusMessage.value = "Added background audio: ${res.asset.displayName}"
                }
                is ImportValidationResult.Error -> _importError.value = res.message
            }
        }
    }

    fun seekVideoFrame(positionMs: Long) {
        val proj = _activeProject.value ?: return
        if (proj.asset.mediaType != MediaType.VIDEO) return
        _videoFramePositionMs.value = positionMs.coerceIn(0L, proj.asset.durationMs.coerceAtLeast(1L))
        val path = proj.asset.localCachePath ?: return
        viewModelScope.launch {
            val maxDim = (settings.value.previewQuality.maxDim * _hardwareCaps.value.recommendedPreviewScale).toInt()
            val frame = MediaInspector.extractVideoFrame(path, _videoFramePositionMs.value, maxDim)
            if (frame != null) {
                _originalBitmap.value = frame
                renderProcessedBitmap(frame, proj.suite)
            }
        }
    }

    fun runAiSceneAnalysis() {
        val proj = _activeProject.value ?: return
        val sample = _originalBitmap.value ?: run {
            _aiAnalysisState.value = AiAnalysisUiState.Error("No visual frame loaded to analyze.")
            return
        }
        viewModelScope.launch {
            _aiAnalysisState.value = AiAnalysisUiState.Loading
            val res = AiEnhancementEngine.analyzeAndOptimizeFrame(
                sampleBitmap = sample,
                currentSuite = proj.suite,
                preferredModelName = settings.value.selectedAiModel.modelId
            )
            res.onSuccess { analysis ->
                _aiAnalysisState.value = AiAnalysisUiState.Success(analysis)
                updateSuite { analysis.recommendedSuite }
                _statusMessage.value = "AI Scene: ${analysis.sceneType} (Score ${analysis.qualityScore}/100)"
            }.onFailure { err ->
                _aiAnalysisState.value = AiAnalysisUiState.Error(
                    err.localizedMessage ?: "AI scene analysis failed."
                )
            }
        }
    }

    fun runCloudPhotoRestore(instruction: String = "Restore, upscale, sharpen fine details, reduce noise and compression artifacts, and preserve natural skin and true colors.") {
        val proj = _activeProject.value ?: return
        val base = _originalBitmap.value ?: run {
            _cloudRestoreState.value = CloudRestoreUiState.Error("Load a photo or frame first.")
            return
        }
        viewModelScope.launch {
            _cloudRestoreState.value = CloudRestoreUiState.Loading
            val res = AiEnhancementEngine.cloudRestorePhoto(base, instruction)
            res.onSuccess { restored ->
                _cloudRestoreState.value = CloudRestoreUiState.Success(restored)
                _originalBitmap.value = restored
                renderProcessedBitmap(restored, proj.suite)
                _statusMessage.value = "Gemini Nano Banana restoration complete."
            }.onFailure { err ->
                _cloudRestoreState.value = CloudRestoreUiState.Error(
                    err.localizedMessage ?: "Cloud AI restoration failed."
                )
            }
        }
    }

    fun enqueueExport(prioritize: Boolean = false) {
        val proj = _activeProject.value ?: return
        val notify = settings.value.notifyOnExportComplete
        taskManager.enqueueExport(
            projectId = proj.id,
            title = proj.name,
            asset = proj.asset,
            suite = proj.suite,
            prioritize = prioritize,
            notifyWhenDone = notify,
            onExportSuccess = { outFile ->
                _lastExportedFile.value = outFile
                viewModelScope.launch(Dispatchers.IO) {
                    val updated = proj.copy(
                        lastExportPath = outFile.absolutePath,
                        lastExportAt = System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis()
                    )
                    repository.createOrSaveProject(updated)
                    if (_activeProject.value?.id == proj.id) {
                        _activeProject.value = updated
                    }
                    refreshStorageStats()
                }
                _statusMessage.value = "Export verified & saved: ${outFile.name}"
            }
        )
        _statusMessage.value = "Export queued in Background Task Manager."
    }

    fun buildShareIntent(file: File): Intent? {
        return try {
            val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
            val mime = when (file.extension.lowercase()) {
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "mov" -> "video/quicktime"
                "m4a" -> "audio/mp4"
                else -> "video/mp4"
            }
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun pauseJob(jobId: String) = taskManager.pauseJob(jobId)
    fun resumeJob(jobId: String) = taskManager.resumeJob(jobId)
    fun cancelJob(jobId: String) = taskManager.cancelJob(jobId)
    fun boostJobPriority(jobId: String) = taskManager.boostPriority(jobId)
    fun clearJobHistory() {
        viewModelScope.launch(Dispatchers.IO) { repository.clearJobHistory() }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsStore.update(transform) }
    }

    fun readCustomApiKeyMasked(): String {
        val raw = credentialStore.readCustomApiKey()
        return if (raw.length <= 6) raw else "${raw.take(3)}••••${raw.takeLast(3)}"
    }

    fun hasCustomApiKey(): Boolean = credentialStore.hasCustomApiKey()

    fun saveCustomApiKey(key: String) {
        credentialStore.saveCustomApiKey(key)
        _statusMessage.value = if (key.isBlank()) "Cleared custom API key." else "API key encrypted in Android Keystore."
    }

    fun testCustomEndpoint(url: String) {
        viewModelScope.launch {
            val key = credentialStore.readCustomApiKey()
            _endpointCheck.value = AiEnhancementEngine.testCustomEndpoint(url, key)
        }
    }

    fun clearAppCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val freed = HardwareCapabilities.clearAppCache(appContext)
            refreshStorageStats()
            _statusMessage.value = "Cleared ${freed / 1024} KB of cache & temporary files."
        }
    }

    fun resetAllSettings() {
        viewModelScope.launch {
            settingsStore.resetAll()
            credentialStore.saveCustomApiKey("")
            _endpointCheck.value = null
            _statusMessage.value = "Application settings reset to defaults."
        }
    }

    private fun loadPreviewAndWaveform(project: StudioProject) {
        val path = project.asset.localCachePath ?: return
        viewModelScope.launch {
            val maxDim = (settings.value.previewQuality.maxDim * _hardwareCaps.value.recommendedPreviewScale)
                .toInt().coerceIn(480, 1600)
            when (project.asset.mediaType) {
                MediaType.PHOTO -> {
                    val bmp = withContext(Dispatchers.IO) { MediaInspector.loadNormalizedBitmap(path, maxDim) }
                    _originalBitmap.value = bmp
                    if (bmp != null) renderProcessedBitmap(bmp, project.suite)
                    _audioWaveform.value = emptyList()
                }
                MediaType.VIDEO -> {
                    _videoFramePositionMs.value = 0L
                    val frame = MediaInspector.extractVideoFrame(path, 0L, maxDim)
                    _originalBitmap.value = frame
                    if (frame != null) renderProcessedBitmap(frame, project.suite)
                    _audioWaveform.value = MediaInspector.extractAudioWaveform(path)
                }
                MediaType.AUDIO -> {
                    _originalBitmap.value = null
                    _processedBitmap.value = null
                    _audioWaveform.value = MediaInspector.extractAudioWaveform(path)
                }
            }
        }
    }

    private fun schedulePreviewRender(project: StudioProject) {
        val orig = _originalBitmap.value ?: return
        previewRenderJob?.cancel()
        previewRenderJob = viewModelScope.launch {
            delay(80L)
            renderProcessedBitmap(orig, project.suite)
        }
    }

    private suspend fun renderProcessedBitmap(orig: Bitmap, suite: EnhancementSuite) {
        _isRenderingPreview.value = true
        val processed = BitmapProcessingEngine.processBitmap(orig, suite, applyUpscale = false)
        _processedBitmap.value = processed
        _isRenderingPreview.value = false
    }
}
