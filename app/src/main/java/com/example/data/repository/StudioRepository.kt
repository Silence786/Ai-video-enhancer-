package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.JobStatus
import com.example.data.local.ProcessingJobEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.SharpenProfileEntity
import com.example.data.model.CustomSharpenProfile
import com.example.data.model.EnhancementSuite
import com.example.data.model.MediaAsset
import com.example.data.model.SharpenParams
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

data class StudioProject(
    val id: String,
    val name: String,
    val asset: MediaAsset,
    val suite: EnhancementSuite,
    val thumbnailPath: String?,
    val lastExportPath: String?,
    val lastExportAt: Long?,
    val createdAt: Long,
    val updatedAt: Long
)

class StudioRepository(private val db: AppDatabase) {
    private val projectDao = db.projectDao()
    private val jobDao = db.processingJobDao()

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val assetAdapter = moshi.adapter(MediaAsset::class.java)
    private val suiteAdapter = moshi.adapter(EnhancementSuite::class.java)
    private val sharpenAdapter = moshi.adapter(SharpenParams::class.java)

    val projectsFlow: Flow<List<StudioProject>> = projectDao.observeAllProjects().map { list ->
        list.mapNotNull { entity -> entity.toDomain() }
    }

    val jobsFlow: Flow<List<ProcessingJobEntity>> = jobDao.observeAllJobs()

    val sharpenProfilesFlow: Flow<List<CustomSharpenProfile>> = projectDao.observeSharpenProfiles().map { list ->
        list.mapNotNull { entity ->
            runCatching {
                val params = sharpenAdapter.fromJson(entity.paramsJson) ?: return@mapNotNull null
                CustomSharpenProfile(name = entity.name, params = params)
            }.getOrNull()
        }
    }

    suspend fun createOrSaveProject(project: StudioProject) {
        val entity = ProjectEntity(
            id = project.id,
            name = project.name,
            mediaType = project.asset.mediaType.name,
            sourceAssetJson = assetAdapter.toJson(project.asset),
            suiteJson = suiteAdapter.toJson(project.suite),
            thumbnailPath = project.thumbnailPath ?: project.asset.thumbnailPath,
            lastExportPath = project.lastExportPath,
            lastExportAt = project.lastExportAt,
            createdAt = project.createdAt,
            updatedAt = System.currentTimeMillis()
        )
        projectDao.upsertProject(entity)
    }

    suspend fun getProject(id: String): StudioProject? {
        return projectDao.getProjectById(id)?.toDomain()
    }

    suspend fun renameProject(id: String, newName: String) {
        val existing = projectDao.getProjectById(id) ?: return
        projectDao.upsertProject(
            existing.copy(
                name = newName.trim().ifBlank { existing.name },
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun duplicateProject(id: String): StudioProject? {
        val existing = projectDao.getProjectById(id)?.toDomain() ?: return null
        val now = System.currentTimeMillis()
        val copy = existing.copy(
            id = UUID.randomUUID().toString(),
            name = "${existing.name} (Copy)",
            createdAt = now,
            updatedAt = now,
            lastExportPath = null,
            lastExportAt = null
        )
        createOrSaveProject(copy)
        return copy
    }

    suspend fun deleteProject(id: String) {
        projectDao.deleteProjectById(id)
    }

    suspend fun saveSharpenProfile(name: String, params: SharpenParams) {
        projectDao.upsertSharpenProfile(
            SharpenProfileEntity(
                name = name.trim(),
                paramsJson = sharpenAdapter.toJson(params),
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteSharpenProfile(name: String) {
        projectDao.deleteSharpenProfile(name)
    }

    suspend fun upsertJob(job: ProcessingJobEntity) = jobDao.upsertJob(job)

    suspend fun getJob(id: String) = jobDao.getJobById(id)

    suspend fun deleteJob(id: String) = jobDao.deleteJobById(id)

    suspend fun clearJobHistory() = jobDao.clearHistory()

    suspend fun recoverInterruptedJobs() {
        val running = jobDao.getInterruptedRunningJobs()
        for (job in running) {
            jobDao.upsertJob(
                job.copy(
                    status = JobStatus.PAUSED.name,
                    speedLabel = "Interrupted — Tap Resume/Retry",
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private fun ProjectEntity.toDomain(): StudioProject? {
        return runCatching {
            val asset = assetAdapter.fromJson(sourceAssetJson) ?: return null
            val suite = suiteAdapter.fromJson(suiteJson) ?: EnhancementSuite()
            StudioProject(
                id = id,
                name = name,
                asset = asset,
                suite = suite,
                thumbnailPath = thumbnailPath,
                lastExportPath = lastExportPath,
                lastExportAt = lastExportAt,
                createdAt = createdAt,
                updatedAt = updatedAt
            )
        }.getOrNull()
    }
}
