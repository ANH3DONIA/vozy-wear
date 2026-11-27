package com.vozy.wear.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vozy.wear.VozyApplication
import com.vozy.wear.data.repository.VozyRepository
import com.vozy.wear.data.sync.SyncResult
import com.vozy.wear.model.KeyMoment
import com.vozy.wear.model.MomentTag
import com.vozy.wear.model.Recording
import com.vozy.wear.model.VozySettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VozyUiState(
    val recordings: List<Recording> = emptyList(),
    val settings: VozySettings = VozySettings(),
    val pendingSyncCount: Int = 0,
    val syncMessage: String? = null,
    val isLoaded: Boolean = false,
)

class VozyViewModel(
    private val repository: VozyRepository,
) : ViewModel() {

    private val syncMessageFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<VozyUiState> = combine(
        repository.recordings,
        repository.settings,
        repository.pendingSyncCount,
        syncMessageFlow,
    ) { recordings, settings, pendingSyncCount, syncMessage ->
        VozyUiState(
            recordings = recordings,
            settings = settings,
            pendingSyncCount = pendingSyncCount,
            syncMessage = syncMessage,
            isLoaded = true,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = VozyUiState(),
    )

    init {
        viewModelScope.launch {
            repository.seedSampleDataIfEmpty()
        }
    }

    fun saveRecording(
        durationMs: Long,
        moments: List<KeyMoment>,
        filePath: String = "",
        onSaved: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val nextNumber = uiState.value.recordings.size + 1
            val id = repository.saveRecording(
                title = "Nota de voz #$nextNumber",
                filePath = filePath,
                durationMs = durationMs,
                noiseReductionApplied = uiState.value.settings.noiseReductionEnabled,
                moments = moments,
            )
            onSaved(id)
        }
    }

    fun deleteRecording(recordingId: String) {
        viewModelScope.launch {
            repository.deleteRecording(recordingId)
        }
    }

    fun addQuickMoment(
        recordingId: String,
        timestampMs: Long,
        tag: MomentTag,
        noteText: String = "",
    ) {
        viewModelScope.launch {
            repository.addMoment(
                recordingId = recordingId,
                timestampMs = timestampMs,
                tag = tag,
                noteText = noteText,
            )
        }
    }

    fun updateSettings(settings: VozySettings) {
        viewModelScope.launch {
            repository.updateSettings(settings)
        }
    }

    fun triggerSync() {
        viewModelScope.launch {
            syncMessageFlow.value = when (val result = repository.triggerSync()) {
                is SyncResult.LocalOnlyQueued ->
                    "Cola local lista (${result.pendingCount} pendientes). Conecta teléfono o nube para sincronizar."
                is SyncResult.Synced ->
                    "${result.count} cambios sincronizados."
                is SyncResult.Failed ->
                    "Error de sincronización: ${result.reason}"
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as VozyApplication
                VozyViewModel(app.container.repository)
            }
        }
    }
}
