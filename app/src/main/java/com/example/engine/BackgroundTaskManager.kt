package com.example.engine

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Transformer
import com.example.data.local.JobStatus
import com.example.data.local.ProcessingJobEntity
import com.example.data.model.EnhancementSuite
import com.example.data.model.MediaAsset
import com.example.data.model.MediaType
import com.example.data.repository.StudioRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@OptIn(UnstableApi::class)
class BackgroundTaskManager(
    private val context: Context,
    private val repository: StudioRepository,
    private val scope: CoroutineScope
) {
    private data class QueuedPayload(
        val jobId: String,
        val projectId: String,
        val title: String,
        val asset: MediaAsset,
        val suite: EnhancementSuite,
        val notifyWhenDone: Boolean,
        val onExportSuccess: (File) -> Unit
    )

    private val payloads = ConcurrentHashMap<String, QueuedPayload>()
    private val activeTransformers = ConcurrentHashMap<String, Transformer>()
    private var workerJob: Job? = null
    private var currentRunningJobId: String? = null

    fun enqueueExport(
        projectId: String,
        title: String,
        asset: MediaAsset,
        suite: EnhancementSuite,
        prioritize: Boolean,
        notifyWhenDone: Boolean,
        onExportSuccess: (File) -> Unit
    ): String {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val entity = ProcessingJobEntity(
            id = id,
            projectId = projectId,
            title = title,
            mediaType = asset.mediaType.name,
            status = JobStatus.QUEUED.name,
            priority = if (prioritize) 10 else 1,
            progress = 0f,
            speedLabel = "Queued",
            outputPath = null,
            outputSizeBytes = 0L,
            errorMessage = null,
            createdAt = now,
            updatedAt = now
        )
        payloads[id] = QueuedPayload(id, projectId, title, asset, suite, notifyWhenDone, onExportSuccess)
        scope.launch(Dispatchers.IO) {
            repository.upsertJob(entity)
            scheduleNextIfIdle()
        }
        return id
    }

    fun boostPriority(jobId: String) {
        scope.launch(Dispatchers.IO) {
            val existing = repository.getJob(jobId) ?: return@launch
            repository.upsertJob(
                existing.copy(priority = existing.priority + 10, updatedAt = System.currentTimeMillis())
            )
        }
    }

    fun pauseJob(jobId: String) {
        scope.launch(Dispatchers.IO) {
            val existing = repository.getJob(jobId) ?: return@launch
            if (existing.status == JobStatus.QUEUED.name || existing.status == JobStatus.RUNNING.name) {
                if (currentRunningJobId == jobId) {
                    activeTransformers[jobId]?.let { t ->
                        scope.launch(Dispatchers.Main) { runCatching { t.cancel() } }
                    }
                    workerJob?.cancel()
                    currentRunningJobId = null
                }
                repository.upsertJob(
                    existing.copy(
                        status = JobStatus.PAUSED.name,
                        speedLabel = "Paused by user",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                scheduleNextIfIdle()
            }
        }
    }

    fun resumeJob(jobId: String) {
        scope.launch(Dispatchers.IO) {
            val existing = repository.getJob(jobId) ?: return@launch
            if (existing.status == JobStatus.PAUSED.name || existing.status == JobStatus.FAILED.name) {
                val payload = payloads[jobId]
                if (payload == null) {
                    val proj = repository.getProject(existing.projectId) ?: return@launch
                    payloads[jobId] = QueuedPayload(
                        jobId = jobId,
                        projectId = proj.id,
                        title = proj.name,
                        asset = proj.asset,
                        suite = proj.suite,
                        notifyWhenDone = true,
                        onExportSuccess = {}
                    )
                }
                repository.upsertJob(
                    existing.copy(
                        status = JobStatus.QUEUED.name,
                        errorMessage = null,
                        speedLabel = "Queued for resume",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                scheduleNextIfIdle()
            }
        }
    }

    fun cancelJob(jobId: String) {
        scope.launch(Dispatchers.IO) {
            if (currentRunningJobId == jobId) {
                activeTransformers[jobId]?.let { t ->
                    scope.launch(Dispatchers.Main) { runCatching { t.cancel() } }
                }
                workerJob?.cancel()
                currentRunningJobId = null
            }
            val existing = repository.getJob(jobId)
            if (existing != null) {
                repository.upsertJob(
                    existing.copy(
                        status = JobStatus.CANCELLED.name,
                        speedLabel = "Cancelled",
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            payloads.remove(jobId)
            scheduleNextIfIdle()
        }
    }

    private fun scheduleNextIfIdle() {
        if (workerJob?.isActive == true) return
        workerJob = scope.launch(Dispatchers.IO) {
            while (true) {
                val nextJob = pickHighestPriorityQueuedJob() ?: break
                val payload = payloads[nextJob.id] ?: run {
                    val proj = repository.getProject(nextJob.projectId)
                    if (proj == null) {
                        repository.upsertJob(
                            nextJob.copy(
                                status = JobStatus.FAILED.name,
                                errorMessage = "Project data no longer exists.",
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        null
                    } else {
                        QueuedPayload(
                            jobId = nextJob.id,
                            projectId = proj.id,
                            title = proj.name,
                            asset = proj.asset,
                            suite = proj.suite,
                            notifyWhenDone = true,
                            onExportSuccess = {}
                        )
                    }
                } ?: continue

                currentRunningJobId = nextJob.id
                executePayload(nextJob, payload)
                currentRunningJobId = null
            }
        }
    }

    private suspend fun pickHighestPriorityQueuedJob(): ProcessingJobEntity? {
        // Query via Flow snapshot from payloads or DB
        var candidate: ProcessingJobEntity? = null
        for (id in payloads.keys) {
            val job = repository.getJob(id) ?: continue
            if (job.status == JobStatus.QUEUED.name) {
                if (candidate == null || job.priority > candidate.priority ||
                    (job.priority == candidate.priority && job.createdAt < candidate.createdAt)
                ) {
                    candidate = job
                }
            }
        }
        return candidate
    }

    private suspend fun executePayload(entity: ProcessingJobEntity, payload: QueuedPayload) {
        val startTime = System.currentTimeMillis()
        repository.upsertJob(
            entity.copy(
                status = JobStatus.RUNNING.name,
                progress = 0.05f,
                speedLabel = "Initializing pipeline...",
                updatedAt = startTime
            )
        )

        try {
            val srcPath = payload.asset.localCachePath
                ?: throw IllegalStateException("Local cached media path missing.")

            if (payload.asset.mediaType == MediaType.PHOTO) {
                repository.upsertJob(
                    entity.copy(
                        status = JobStatus.RUNNING.name,
                        progress = 0.35f,
                        speedLabel = "Processing pixels & sharpening...",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                val outFile = BitmapProcessingEngine.exportPhotoToFile(
                    context = context,
                    sourcePath = srcPath,
                    suite = payload.suite,
                    fileNamePrefix = payload.title,
                    saveToGallery = true
                ).getOrThrow()

                val elapsedSec = ((System.currentTimeMillis() - startTime) / 1000f).coerceAtLeast(0.2f)
                val mb = outFile.length() / (1024f * 1024f)
                val speed = String.format("%.2f MB/s", mb / elapsedSec)

                repository.upsertJob(
                    entity.copy(
                        status = JobStatus.COMPLETED.name,
                        progress = 1f,
                        speedLabel = "Verified • $speed",
                        outputPath = outFile.absolutePath,
                        outputSizeBytes = outFile.length(),
                        updatedAt = System.currentTimeMillis()
                    )
                )
                payload.onExportSuccess(outFile)
                if (payload.notifyWhenDone) {
                    ExportNotificationHelper.notifyExportComplete(
                        context,
                        "Photo Export Complete",
                        "${payload.title} saved (${outFile.name})",
                        payload.jobId.hashCode()
                    )
                }
            } else {
                var lastUiUpdate = 0L
                val result = VideoExportEngine.exportVideo(
                    context = context,
                    sourcePath = srcPath,
                    sourceDurationMs = payload.asset.durationMs,
                    suite = payload.suite,
                    fileNamePrefix = payload.title,
                    saveToGallery = true,
                    onProgress = { pct ->
                        val now = System.currentTimeMillis()
                        if (now - lastUiUpdate > 350L || pct >= 0.99f) {
                            lastUiUpdate = now
                            val elapsed = ((now - startTime) / 1000f).coerceAtLeast(0.5f)
                            val estMb = (payload.asset.sizeBytes / (1024f * 1024f)) * pct
                            val speed = String.format("%.1f%% • %.2f MB/s", pct * 100f, estMb / elapsed)
                            scope.launch(Dispatchers.IO) {
                                val latest = repository.getJob(entity.id)
                                if (latest?.status == JobStatus.RUNNING.name) {
                                    repository.upsertJob(
                                        latest.copy(
                                            progress = pct.coerceIn(0.05f, 0.99f),
                                            speedLabel = speed,
                                            updatedAt = now
                                        )
                                    )
                                }
                            }
                        }
                    },
                    onTransformerReady = { transformer ->
                        activeTransformers[entity.id] = transformer
                    }
                ).getOrThrow()

                activeTransformers.remove(entity.id)
                val elapsedSec = ((System.currentTimeMillis() - startTime) / 1000f).coerceAtLeast(0.5f)
                val mb = result.sizeBytes / (1024f * 1024f)
                val speed = String.format("%.2f MB/s", mb / elapsedSec)

                repository.upsertJob(
                    entity.copy(
                        status = JobStatus.COMPLETED.name,
                        progress = 1f,
                        speedLabel = "Verified ${result.verifiedWidth}×${result.verifiedHeight} • $speed",
                        outputPath = result.file.absolutePath,
                        outputSizeBytes = result.sizeBytes,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                payload.onExportSuccess(result.file)
                if (payload.notifyWhenDone) {
                    ExportNotificationHelper.notifyExportComplete(
                        context,
                        "Media Export Complete",
                        "${payload.title} ready (${result.file.name})",
                        payload.jobId.hashCode()
                    )
                }
            }
        } catch (ce: CancellationException) {
            activeTransformers.remove(entity.id)
            throw ce
        } catch (e: Exception) {
            activeTransformers.remove(entity.id)
            val current = repository.getJob(entity.id)
            if (current?.status != JobStatus.PAUSED.name && current?.status != JobStatus.CANCELLED.name) {
                repository.upsertJob(
                    entity.copy(
                        status = JobStatus.FAILED.name,
                        speedLabel = "Export failed",
                        errorMessage = e.localizedMessage ?: "Transcoding or encoding error",
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }
}
