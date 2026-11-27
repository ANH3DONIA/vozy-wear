package com.vozy.wear.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.wear.compose.navigation3.rememberSwipeDismissableSceneStrategy
import com.vozy.wear.MainActivity
import com.vozy.wear.ui.VozyViewModel
import com.vozy.wear.ui.home.HomeScreen
import com.vozy.wear.ui.library.LibraryScreen
import com.vozy.wear.ui.player.MomentsScreen
import com.vozy.wear.ui.player.PlayerScreen
import com.vozy.wear.ui.record.RecordScreen
import com.vozy.wear.ui.settings.SettingsScreen

@Composable
fun VozyNavApp(
    launchTarget: String? = null,
    onLaunchTargetConsumed: () -> Unit = {},
    viewModel: VozyViewModel = viewModel(factory = VozyViewModel.Factory),
) {
    val backStack = rememberNavBackStack(HomeRoute)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(launchTarget) {
        when (launchTarget) {
            MainActivity.TARGET_RECORD -> {
                if (backStack.lastOrNull() != RecordRoute) {
                    backStack.add(RecordRoute)
                }
                onLaunchTargetConsumed()
            }
            MainActivity.TARGET_LIBRARY -> {
                if (backStack.lastOrNull() != LibraryRoute) {
                    backStack.add(LibraryRoute)
                }
                onLaunchTargetConsumed()
            }
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        sceneStrategies = listOf(rememberSwipeDismissableSceneStrategy()),
        entryProvider = entryProvider {
            entry<HomeRoute> {
                HomeScreen(
                    recordingsCount = uiState.recordings.size,
                    latestRecording = uiState.recordings.firstOrNull(),
                    noiseReductionEnabled = uiState.settings.noiseReductionEnabled,
                    onStartRecording = { backStack.add(RecordRoute) },
                    onOpenLibrary = { backStack.add(LibraryRoute) },
                    onOpenRecording = { id -> backStack.add(PlayerRoute(id)) },
                    onOpenSettings = { backStack.add(SettingsRoute) },
                )
            }

            entry<RecordRoute> {
                RecordScreen(
                    noiseReductionEnabled = uiState.settings.noiseReductionEnabled,
                    audioQuality = uiState.settings.audioQuality,
                    onFinishRecording = { filePath, durationMs, capturedMoments ->
                        viewModel.saveRecording(
                            durationMs = durationMs,
                            moments = capturedMoments,
                            filePath = filePath,
                        ) { savedId ->
                            backStack.removeLastOrNull()
                            backStack.add(PlayerRoute(savedId))
                        }
                    },
                    onCancel = { backStack.removeLastOrNull() },
                )
            }

            entry<LibraryRoute> {
                LibraryScreen(
                    recordings = uiState.recordings,
                    onOpenRecording = { id -> backStack.add(PlayerRoute(id)) },
                    onDeleteRecording = { id -> viewModel.deleteRecording(id) },
                    onStartRecording = { backStack.add(RecordRoute) },
                )
            }

            entry<PlayerRoute> { key ->
                val recording = uiState.recordings.find { it.id == key.recordingId }
                if (recording != null) {
                    PlayerScreen(
                        recording = recording,
                        initialPositionMs = key.initialPositionMs,
                        skipSilenceDefault = uiState.settings.skipSilenceDefault,
                        onOpenMoments = { currentPositionMs ->
                            backStack.add(MomentsRoute(recording.id, currentPositionMs))
                        },
                    )
                }
            }

            entry<MomentsRoute> { key ->
                val recording = uiState.recordings.find { it.id == key.recordingId }
                if (recording != null) {
                    MomentsScreen(
                        recording = recording,
                        currentPositionMs = key.currentPositionMs,
                        onSelectMoment = { timestampMs ->
                            backStack.removeLastOrNull()
                            if (backStack.lastOrNull() is PlayerRoute) {
                                backStack[backStack.lastIndex] = PlayerRoute(
                                    recordingId = recording.id,
                                    initialPositionMs = timestampMs,
                                )
                            }
                        },
                        onAddNoteMoment = { timestampMs, tag, noteText ->
                            viewModel.addQuickMoment(
                                recordingId = recording.id,
                                timestampMs = timestampMs,
                                tag = tag,
                                noteText = noteText,
                            )
                        },
                    )
                }
            }

            entry<SettingsRoute> {
                SettingsScreen(
                    settings = uiState.settings,
                    pendingSyncCount = uiState.pendingSyncCount,
                    syncMessage = uiState.syncMessage,
                    onUpdateSettings = { viewModel.updateSettings(it) },
                    onTriggerSync = { viewModel.triggerSync() },
                )
            }
        },
    )
}
