package com.vozy.wear.ui.record

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.AmbientMode
import androidx.wear.compose.foundation.AmbientTickEffect
import androidx.wear.compose.foundation.LocalAmbientModeManager
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ButtonGroup
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.CircularProgressIndicatorDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.vozy.wear.audio.LiveRecordingState
import com.vozy.wear.audio.RecordingStatus
import com.vozy.wear.audio.VozyRecordingService
import com.vozy.wear.model.AudioQuality
import com.vozy.wear.model.KeyMoment
import com.vozy.wear.model.MomentTag
import com.vozy.wear.model.formatDuration
import com.vozy.wear.theme.VozyTheme
import java.util.UUID

@Composable
fun RecordScreen(
    noiseReductionEnabled: Boolean,
    audioQuality: AudioQuality,
    onFinishRecording: (filePath: String, durationMs: Long, moments: List<KeyMoment>) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        hasAudioPermission = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
    }

    if (!hasAudioPermission) {
        AudioPermissionPrompt(
            onRequestPermission = { permissionLauncher.launch(requiredPermissions) },
            onCancel = onCancel,
        )
        return
    }

    val liveState by VozyRecordingService.liveState.collectAsStateWithLifecycle()
    var showTagSelector by remember { mutableStateOf(false) }
    val moments = remember { mutableStateListOf<KeyMoment>() }
    var ambientTickCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(hasAudioPermission) {
        if (hasAudioPermission && VozyRecordingService.liveState.value.status == RecordingStatus.IDLE) {
            VozyRecordingService.startRecording(
                context = context,
                noiseReductionEnabled = noiseReductionEnabled,
                quality = audioQuality,
            )
        }
    }

    LaunchedEffect(Unit) {
        VozyRecordingService.completedRecording.collect { completed ->
            onFinishRecording(completed.filePath, completed.durationMs, moments.toList())
        }
    }

    val ambientModeManager = LocalAmbientModeManager.current
    val ambientMode = ambientModeManager?.currentAmbientMode

    ambientModeManager?.AmbientTickEffect {
        ambientTickCount += 1
    }

    if (ambientMode is AmbientMode.Ambient) {
        // Read ambientTickCount so each ambient tick recomposes with the latest service elapsedMs.
        @Suppress("UNUSED_EXPRESSION")
        ambientTickCount
        AmbientRecordingView(
            elapsedMs = liveState.elapsedMs,
            momentsCount = moments.size,
            isPaused = liveState.status == RecordingStatus.PAUSED,
        )
        return
    }

    if (showTagSelector) {
        QuickTagPickerScreen(
            onSelectTag = { tag ->
                if (moments.isNotEmpty()) {
                    val last = moments.last()
                    moments[moments.lastIndex] = last.copy(tag = tag)
                } else {
                    moments.add(
                        KeyMoment(
                            id = "m-${UUID.randomUUID().toString().take(6)}",
                            timestampMs = liveState.elapsedMs,
                            tag = tag,
                        )
                    )
                }
                showTagSelector = false
            },
            onDismiss = { showTagSelector = false },
        )
        return
    }

    RecordScreenContent(
        liveState = liveState,
        momentsCount = moments.size,
        onTogglePause = {
            if (liveState.status == RecordingStatus.PAUSED) {
                VozyRecordingService.resumeRecording(context)
            } else {
                VozyRecordingService.pauseRecording(context)
            }
        },
        onStopOrCancel = {
            if (liveState.status == RecordingStatus.ERROR ||
                (liveState.elapsedMs == 0L && moments.isEmpty())
            ) {
                VozyRecordingService.cancelRecording(context)
                onCancel()
            } else {
                VozyRecordingService.stopRecording(context)
            }
        },
        onMarkMoment = {
            moments.add(
                KeyMoment(
                    id = "m-${UUID.randomUUID().toString().take(6)}",
                    timestampMs = liveState.elapsedMs,
                    tag = MomentTag.KEY,
                )
            )
            showTagSelector = true
        },
    )
}

@Composable
private fun AudioPermissionPrompt(
    onRequestPermission: () -> Unit,
    onCancel: () -> Unit,
) {
    ScreenScaffold { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Permiso de micrófono",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onRequestPermission,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Permitir",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            FilledTonalButton(
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Cancelar",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun RecordScreenContent(
    liveState: LiveRecordingState,
    momentsCount: Int,
    onTogglePause: () -> Unit,
    onStopOrCancel: () -> Unit,
    onMarkMoment: () -> Unit,
) {
    val isPaused = liveState.status == RecordingStatus.PAUSED
    val isError = liveState.status == RecordingStatus.ERROR
    val pauseInteraction = remember { MutableInteractionSource() }
    val stopInteraction = remember { MutableInteractionSource() }

    val targetProgress = when (liveState.status) {
        RecordingStatus.RECORDING -> liveState.amplitude.coerceIn(0.05f, 1f)
        RecordingStatus.PAUSED, RecordingStatus.IDLE, RecordingStatus.ERROR -> 0f
    }
    val animatedAmplitude by animateFloatAsState(
        targetValue = targetProgress,
        label = "recordingAmplitude",
    )

    ScreenScaffold { contentPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            CircularProgressIndicator(
                progress = { animatedAmplitude },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(CircularProgressIndicatorDefaults.FullScreenPadding),
                colors = ProgressIndicatorDefaults.colors(
                    indicatorColor = when {
                        isError -> MaterialTheme.colorScheme.error
                        isPaused -> MaterialTheme.colorScheme.outline
                        else -> MaterialTheme.colorScheme.primary
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = contentPadding.calculateTopPadding()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = when {
                            isError -> "ERROR"
                            isPaused -> "EN PAUSA"
                            else -> "GRABANDO"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isError -> MaterialTheme.colorScheme.error
                            isPaused -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> MaterialTheme.colorScheme.primary
                        },
                    )
                    Text(
                        text = formatDuration(liveState.elapsedMs),
                        style = MaterialTheme.typography.numeralMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (isError && !liveState.errorMessage.isNullOrBlank()) {
                            liveState.errorMessage
                        } else {
                            buildString {
                                append("$momentsCount marcas")
                                if (liveState.noiseReductionActive) append(" · NR")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.secondary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    ButtonGroup(modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(
                            onClick = onTogglePause,
                            enabled = !isError,
                            modifier = Modifier.animateWidth(pauseInteraction),
                            interactionSource = pauseInteraction,
                        ) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = if (isPaused) "Reanudar" else "Pausar",
                                )
                            }
                        }
                        Button(
                            onClick = onStopOrCancel,
                            modifier = Modifier.animateWidth(stopInteraction),
                            interactionSource = stopInteraction,
                        ) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "Detener y guardar",
                                )
                            }
                        }
                    }
                }

                EdgeButton(
                    onClick = onMarkMoment,
                    enabled = !isError,
                    buttonSize = EdgeButtonSize.Small,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = "Marcar momento clave",
                    )
                }
            }
        }
    }
}

@Composable
private fun AmbientRecordingView(
    elapsedMs: Long,
    momentsCount: Int,
    isPaused: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = if (isPaused) "VOZY · PAUSA" else "VOZY · REC",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = formatDuration(elapsedMs),
            style = MaterialTheme.typography.numeralMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "$momentsCount marcas",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun QuickTagPickerScreen(
    onSelectTag: (MomentTag) -> Unit,
    onDismiss: () -> Unit,
) {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    ScreenScaffold(
        scrollState = columnState,
        edgeButton = {
            EdgeButton(
                onClick = onDismiss,
                modifier = Modifier.scrollable(
                    columnState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    overscrollEffect = rememberOverscrollEffect(),
                ),
            ) {
                Text("Listo")
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            state = columnState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text("Etiquetar momento")
                }
            }
            items(MomentTag.entries) { tag ->
                FilledTonalButton(
                    onClick = { onSelectTag(tag) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    label = {
                        Text(
                            text = tag.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
    }
}

@WearPreviewDevices
@Composable
private fun RecordScreenPreview() {
    VozyTheme {
        RecordScreenContent(
            liveState = LiveRecordingState(
                status = RecordingStatus.RECORDING,
                elapsedMs = 42_000L,
                amplitude = 0.62f,
                noiseReductionActive = true,
            ),
            momentsCount = 2,
            onTogglePause = {},
            onStopOrCancel = {},
            onMarkMoment = {},
        )
    }
}
