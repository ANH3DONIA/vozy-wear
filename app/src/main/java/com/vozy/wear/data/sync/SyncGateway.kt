package com.vozy.wear.data.sync

import com.vozy.wear.data.local.SyncJobDao
import com.vozy.wear.data.local.SyncJobEntity
import com.vozy.wear.model.SyncOperation
import kotlinx.coroutines.flow.Flow
import java.util.UUID

sealed interface SyncResult {
    data class LocalOnlyQueued(val pendingCount: Int) : SyncResult
    data class Synced(val count: Int) : SyncResult
    data class Failed(val reason: String) : SyncResult
}

/**
 * Decoupled synchronization port.
 * Phase 2 uses [LocalFirstSyncGateway] to queue mutations locally in Room;
 * later phases can swap in Wearable Data Layer or Cloud sync without changing UI or domain.
 */
interface SyncGateway {
    val pendingJobsCount: Flow<Int>
    suspend fun enqueueUpsert(recordingId: String)
    suspend fun enqueueDelete(recordingId: String)
    suspend fun syncNow(): SyncResult
}

class LocalFirstSyncGateway(
    private val syncJobDao: SyncJobDao,
) : SyncGateway {
    override val pendingJobsCount: Flow<Int> = syncJobDao.observePendingCount()

    override suspend fun enqueueUpsert(recordingId: String) {
        syncJobDao.deleteJobsForEntity(recordingId)
        syncJobDao.enqueue(
            SyncJobEntity(
                id = UUID.randomUUID().toString(),
                entityId = recordingId,
                operation = SyncOperation.UPSERT,
                retryCount = 0,
                createdAtMs = System.currentTimeMillis(),
            )
        )
    }

    override suspend fun enqueueDelete(recordingId: String) {
        syncJobDao.deleteJobsForEntity(recordingId)
        syncJobDao.enqueue(
            SyncJobEntity(
                id = UUID.randomUUID().toString(),
                entityId = recordingId,
                operation = SyncOperation.DELETE,
                retryCount = 0,
                createdAtMs = System.currentTimeMillis(),
            )
        )
    }

    override suspend fun syncNow(): SyncResult {
        val count = syncJobDao.getPendingCount()
        return SyncResult.LocalOnlyQueued(pendingCount = count)
    }
}
