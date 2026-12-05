package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val mediaType: String,
    val sourceAssetJson: String,
    val suiteJson: String,
    val thumbnailPath: String?,
    val lastExportPath: String?,
    val lastExportAt: Long?,
    val createdAt: Long,
    val updatedAt: Long
)

enum class JobStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

@Entity(tableName = "processing_jobs")
data class ProcessingJobEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val title: String,
    val mediaType: String,
    val status: String,
    val priority: Int,
    val progress: Float,
    val speedLabel: String,
    val outputPath: String?,
    val outputSizeBytes: Long,
    val errorMessage: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "sharpen_profiles")
data class SharpenProfileEntity(
    @PrimaryKey val name: String,
    val paramsJson: String,
    val createdAt: Long
)
