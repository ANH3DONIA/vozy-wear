package com.vozy.wear.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        RecordingEntity::class,
        KeyMomentEntity::class,
        SyncJobEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(VozyConverters::class)
abstract class VozyDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao
    abstract fun syncJobDao(): SyncJobDao

    companion object {
        @Volatile
        private var instance: VozyDatabase? = null

        fun getInstance(context: Context): VozyDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    VozyDatabase::class.java,
                    "vozy_wear.db",
                ).build().also { instance = it }
            }
        }
    }
}
