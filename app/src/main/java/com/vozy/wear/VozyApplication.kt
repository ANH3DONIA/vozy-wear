package com.vozy.wear

import android.app.Application
import com.vozy.wear.data.local.SettingsDataStore
import com.vozy.wear.data.local.VozyDatabase
import com.vozy.wear.data.repository.VozyRepository
import com.vozy.wear.data.sync.LocalFirstSyncGateway
import com.vozy.wear.data.sync.SyncGateway

class VozyAppContainer(application: Application) {
    val database: VozyDatabase by lazy { VozyDatabase.getInstance(application) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(application) }
    val syncGateway: SyncGateway by lazy { LocalFirstSyncGateway(database.syncJobDao()) }
    val repository: VozyRepository by lazy {
        VozyRepository(
            appContext = application,
            recordingDao = database.recordingDao(),
            settingsDataStore = settingsDataStore,
            syncGateway = syncGateway,
        )
    }
}

class VozyApplication : Application() {
    lateinit var container: VozyAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = VozyAppContainer(this)
    }
}
