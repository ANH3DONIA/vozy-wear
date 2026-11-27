package com.vozy.wear.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncJobDao {
    @Query("SELECT * FROM sync_jobs ORDER BY createdAtMs ASC")
    fun observePendingJobs(): Flow<List<SyncJobEntity>>

    @Query("SELECT COUNT(*) FROM sync_jobs")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_jobs")
    suspend fun getPendingCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(job: SyncJobEntity)

    @Query("DELETE FROM sync_jobs WHERE id = :id")
    suspend fun deleteJob(id: String)

    @Query("DELETE FROM sync_jobs WHERE entityId = :entityId")
    suspend fun deleteJobsForEntity(entityId: String)
}
