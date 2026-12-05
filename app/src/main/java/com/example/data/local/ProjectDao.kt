package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)

    @Query("SELECT * FROM sharpen_profiles ORDER BY createdAt DESC")
    fun observeSharpenProfiles(): Flow<List<SharpenProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSharpenProfile(profile: SharpenProfileEntity)

    @Query("DELETE FROM sharpen_profiles WHERE name = :name")
    suspend fun deleteSharpenProfile(name: String)
}

@Dao
interface ProcessingJobDao {
    @Query("SELECT * FROM processing_jobs ORDER BY priority DESC, createdAt DESC")
    fun observeAllJobs(): Flow<List<ProcessingJobEntity>>

    @Query("SELECT * FROM processing_jobs WHERE id = :id LIMIT 1")
    suspend fun getJobById(id: String): ProcessingJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: ProcessingJobEntity)

    @Query("DELETE FROM processing_jobs WHERE id = :id")
    suspend fun deleteJobById(id: String)

    @Query("DELETE FROM processing_jobs WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearHistory()

    @Query("SELECT * FROM processing_jobs WHERE status = 'RUNNING'")
    suspend fun getInterruptedRunningJobs(): List<ProcessingJobEntity>
}
