package com.vozy.wear.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vozy.wear.model.AudioQuality
import com.vozy.wear.model.VozySettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vozySettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vozy_settings"
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val NOISE_REDUCTION = booleanPreferencesKey("noise_reduction_enabled")
        val SKIP_SILENCE = booleanPreferencesKey("skip_silence_default")
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
    }

    val settingsFlow: Flow<VozySettings> = context.vozySettingsDataStore.data.map { prefs ->
        val qualityName = prefs[Keys.AUDIO_QUALITY]
        val quality = AudioQuality.entries.firstOrNull { it.name == qualityName }
            ?: AudioQuality.STANDARD
        VozySettings(
            noiseReductionEnabled = prefs[Keys.NOISE_REDUCTION] ?: true,
            skipSilenceDefault = prefs[Keys.SKIP_SILENCE] ?: true,
            audioQuality = quality,
        )
    }

    suspend fun updateSettings(settings: VozySettings) {
        context.vozySettingsDataStore.edit { prefs ->
            prefs[Keys.NOISE_REDUCTION] = settings.noiseReductionEnabled
            prefs[Keys.SKIP_SILENCE] = settings.skipSilenceDefault
            prefs[Keys.AUDIO_QUALITY] = settings.audioQuality.name
        }
    }
}
