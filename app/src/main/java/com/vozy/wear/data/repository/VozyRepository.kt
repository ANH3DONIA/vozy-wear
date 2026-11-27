package com.vozy.wear.data.repository

import android.content.Context
import com.vozy.wear.data.local.KeyMomentEntity
import com.vozy.wear.data.local.RecordingDao
import com.vozy.wear.data.local.RecordingEntity
import com.vozy.wear.data.local.RecordingWithMoments
import com.vozy.wear.data.local.SettingsDataStore
import com.vozy.wear.data.sync.SyncGateway
import com.vozy.wear.data.sync.SyncResult
import com.vozy.wear.model.KeyMoment
import com.vozy.wear.model.MomentTag
import com.vozy.wear.model.Recording
import com.vozy.wear.model.SampleVozyData
import com.vozy.wear.model.SyncStatus
import com.vozy.wear.model.VozySettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class VozyRepository(
    private val appContext: Context,
    private val recordingDao: RecordingDao,
    private val settingsDataStore: SettingsDataStore,
    private val syncGateway: SyncGateway,
) {
    val recordings: Flow<List<Recording>> = recordingDao.observeAllWithMoments().map { list ->
        list.map { it.toDomain() }
    }

    val settings: Flow<VozySettings> = settingsDataStore.settingsFlow

    val pendingSyncCount: Flow<Int> = syncGateway.pendingJobsCount

    fun recordingsDirectory(): File =
        File(appContext.filesDir, "recordings").apply { mkdirs() }

    suspend fun seedSampleDataIfEmpty() = withContext(Dispatchers.IO) {
        if (recordingDao.countRecordings() > 0) return@withContext
        val now = System.currentTimeMillis()
        SampleVozyData.initialRecordings.forEachIndexed { index, sample ->
            val createdAt = now - (index * 86_400_000L) - (index * 3_600_000L)
            recordingDao.upsertRecording(
                RecordingEntity(
                    id = sample.id,
                    title = sample.title,
                    filePath = "",
                    createdAtMs = createdAt,
                    durationMs = sample.durationMs,
                    noiseReductionApplied = sample.noiseReductionApplied,
                    syncStatus = sample.syncStatus,
                    updatedAtMs = createdAt,
                )
            )
            val momentEntities = sample.moments.map { moment ->
                KeyMomentEntity(
                    id = moment.id,
                    recordingId = sample.id,
                    timestampMs = moment.timestampMs,
                    tag = moment.tag,
                    noteText = moment.noteText,
                    createdAtMs = createdAt,
                )
            }
            recordingDao.insertMoments(momentEntities)
        }
    }

    suspend fun saveRecording(
        title: String,
        filePath: String,
        durationMs: Long,
        noiseReductionApplied: Boolean,
        moments: List<KeyMoment>,
    ): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val id = "rec-${UUID.randomUUID().toString().take(8)}"
        recordingDao.upsertRecording(
            RecordingEntity(
                id = id,
                title = title,
                filePath = filePath,
                createdAtMs = now,
                durationMs = durationMs.coerceAtLeast(1_000L),
                noiseReductionApplied = noiseReductionApplied,
                syncStatus = SyncStatus.LOCAL_ONLY,
                updatedAtMs = now,
            )
        )
        if (moments.isNotEmpty()) {
            recordingDao.insertMoments(
                moments.map { moment ->
                    KeyMomentEntity(
                        id = moment.id.ifBlank { "m-${UUID.randomUUID().toString().take(6)}" },
                        recordingId = id,
                        timestampMs = moment.timestampMs,
                        tag = moment.tag,
                        noteText = moment.noteText,
                        createdAtMs = now,
                    )
                }
            )
        }
        syncGateway.enqueueUpsert(id)
        id
    }

    suspend fun addMoment(
        recordingId: String,
        timestampMs: Long,
        tag: MomentTag,
        noteText: String = "",
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        recordingDao.insertMoment(
            KeyMomentEntity(
                id = "m-${UUID.randomUUID().toString().take(6)}",
                recordingId = recordingId,
                timestampMs = timestampMs.coerceAtLeast(0L),
                tag = tag,
                noteText = noteText,
                createdAtMs = now,
            )
        )
        recordingDao.updateSyncStatus(recordingId, SyncStatus.PENDING, now)
        syncGateway.enqueueUpsert(recordingId)
    }

    suspend fun deleteRecording(recordingId: String) = withContext(Dispatchers.IO) {
        val existing = recordingDao.getById(recordingId)
        if (existing != null && existing.filePath.isNotBlank()) {
            runCatching { File(existing.filePath).delete() }
        }
        recordingDao.deleteRecordingById(recordingId)
        syncGateway.enqueueDelete(recordingId)
    }

    suspend fun updateSettings(settings: VozySettings) {
        settingsDataStore.updateSettings(settings)
    }

    suspend fun triggerSync(): SyncResult = syncGateway.syncNow()

    private fun RecordingWithMoments.toDomain(): Recording {
        return Recording(
            id = recording.id,
            title = recording.title,
            filePath = recording.filePath,
            createdAtMs = recording.createdAtMs,
            createdAtLabel = formatRelativeTimestamp(recording.createdAtMs),
            durationMs = recording.durationMs,
            noiseReductionApplied = recording.noiseReductionApplied,
            syncStatus = recording.syncStatus,
            moments = moments
                .sortedBy { it.timestampMs }
                .map { entity ->
                    KeyMoment(
                        id = entity.id,
                        timestampMs = entity.timestampMs,
                        tag = entity.tag,
                        noteText = entity.noteText,
                    )
                },
        )
    }

    private fun formatRelativeTimestamp(timestampMs: Long): String {
        val locale = Locale.getDefault()
        val timeFmt = SimpleDateFormat("HH:mm", locale)
        val target = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val today = Calendar.getInstance()
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }

        return when {
            target.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
                target.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) ->
                "Hoy · ${timeFmt.format(Date(timestampMs))}"

            target.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
                target.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR) ->
                "Ayer · ${timeFmt.format(Date(timestampMs))}"

            else -> {
                val dateFmt = SimpleDateFormat("d MMM · HH:mm", locale)
                dateFmt.format(Date(timestampMs))
            }
        }
    }
}
