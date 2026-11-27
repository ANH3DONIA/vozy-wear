package com.vozy.wear.data.local

import androidx.room.TypeConverter
import com.vozy.wear.model.MomentTag
import com.vozy.wear.model.SyncOperation
import com.vozy.wear.model.SyncStatus

class VozyConverters {
    @TypeConverter
    fun fromMomentTag(tag: MomentTag): String = tag.name

    @TypeConverter
    fun toMomentTag(value: String): MomentTag =
        MomentTag.entries.firstOrNull { it.name == value } ?: MomentTag.KEY

    @TypeConverter
    fun fromSyncStatus(status: SyncStatus): String = status.name

    @TypeConverter
    fun toSyncStatus(value: String): SyncStatus =
        SyncStatus.entries.firstOrNull { it.name == value } ?: SyncStatus.LOCAL_ONLY

    @TypeConverter
    fun fromSyncOperation(operation: SyncOperation): String = operation.name

    @TypeConverter
    fun toSyncOperation(value: String): SyncOperation =
        SyncOperation.entries.firstOrNull { it.name == value } ?: SyncOperation.UPSERT
}
