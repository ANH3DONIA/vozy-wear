package com.vozy.wear.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.vozy.wear.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {
    @Transaction
    @Query("SELECT * FROM recordings ORDER BY createdAtMs DESC")
    fun observeAllWithMoments(): Flow<List<RecordingWithMoments>>

    @Transaction
    @Query("SELECT * FROM recordings WHERE id = :id")
    fun observeByIdWithMoments(id: String): Flow<RecordingWithMoments?>

    @Query("SELECT * FROM recordings WHERE id = :id")
    suspend fun getById(id: String): RecordingEntity?

    @Query("SELECT COUNT(*) FROM recordings")
    suspend fun countRecordings(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecording(recording: RecordingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMoments(moments: List<KeyMomentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMoment(moment: KeyMomentEntity)

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteRecordingById(id: String)

    @Query("UPDATE recordings SET syncStatus = :status, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateSyncStatus(id: String, status: SyncStatus, updatedAtMs: Long)
}
