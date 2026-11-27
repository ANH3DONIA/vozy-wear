package com.vozy.wear.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.vozy.wear.model.MomentTag
import com.vozy.wear.model.SyncOperation
import com.vozy.wear.model.SyncStatus

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey val id: String,
    val title: String,
    val filePath: String,
    val createdAtMs: Long,
    val durationMs: Long,
    val noiseReductionApplied: Boolean,
    val syncStatus: SyncStatus,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "key_moments",
    foreignKeys = [
        ForeignKey(
            entity = RecordingEntity::class,
            parentColumns = ["id"],
            childColumns = ["recordingId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index(value = ["recordingId"])],
)
data class KeyMomentEntity(
    @PrimaryKey val id: String,
    val recordingId: String,
    val timestampMs: Long,
    val tag: MomentTag,
    val noteText: String,
    val createdAtMs: Long,
)

@Entity(
    tableName = "sync_jobs",
    indices = [Index(value = ["entityId"])],
)
data class SyncJobEntity(
    @PrimaryKey val id: String,
    val entityId: String,
    val operation: SyncOperation,
    val retryCount: Int,
    val createdAtMs: Long,
)

data class RecordingWithMoments(
    @Embedded val recording: RecordingEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "recordingId",
    )
    val moments: List<KeyMomentEntity>,
)
