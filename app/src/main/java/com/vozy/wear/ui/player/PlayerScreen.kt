package com.vozy.wear.ui.player

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonGroup
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.CircularProgressIndicatorDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.vozy.wear.audio.PlaybackState
import com.vozy.wear.audio.SmartAudioPlayer
import com.vozy.wear.model.Recording
import com.vozy.wear.model.SampleVozyData
import com.vozy.wear.model.formatDuration
import com.vozy.wear.theme.VozyTheme

private val PLAYBACK_SPEEDS = listOf(1.0f, 1.25f, 1.5f, 2.0f)

@Composable
fun PlayerScreen(
    recording: Recording,
    initialPositionMs: Long = 0L,
    skipSilenceDefault: Boolean,
    onOpenMoments: (currentPositionMs: Long) -> Unit,
) {
    val context = LocalContext.current
    val player = remember(context) { SmartAudioPlayer(context.applicationContext) }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    LaunchedEffect(recording.id, recording.filePath, initialPositionMs) {
        player.load(
            filePath = recording.filePath,
            fallbackDurationMs = recording.durationMs,
            initialSkipSilence = skipSilenceDefault,
            initialPositionMs = initialPositionMs,
        )
    }

    val playbackState by player.state.collectAsStateWithLifecycle()

    PlayerScreenContent(
        recording = recording,
        playbackState = playbackState,
        onTogglePlayPause = { player.togglePlayPause() },
        onSeekTo = { positionMs -> player.seekTo(positionMs) },
        onCycleSpeed = {
            val idx = PLAYBACK_SPEEDS.indexOf(playbackState.speed)
            val nextSpeed = PLAYBACK_SPEEDS[(idx + 1) % PLAYBACK_SPEEDS.size]
            player.setSpeed(nextSpeed)
        },
        onToggleSkipSilence = {
            player.setSkipSilence(!playbackState.skipSilenceEnabled)
        },
        onOpenMoments = { onOpenMoments(playbackState.positionMs) },
    )
}

@Composable
private fun PlayerScreenContent(
    recording: Recording,
    playbackState: PlaybackState,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleSkipSilence: () -> Unit,
    onOpenMoments: () -> Unit,
) {
    val sortedMoments = remember(recording.moments) {
        recording.moments.sortedBy { it.timestampMs }
    }

    val prevInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val nextInteraction = remember { MutableInteractionSource() }

    val effectiveDurationMs = if (playbackState.durationMs > 0L) {
        playbackState.durationMs
    } else {
        recording.durationMs
    }

    val progress = if (effectiveDurationMs > 0L) {
        (playbackState.positionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    ScreenScaffold { contentPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(CircularProgressIndicatorDefaults.FullScreenPadding),
                colors = ProgressIndicatorDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.secondary,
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
                        text = recording.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "${formatDuration(playbackState.positionMs)} / ${formatDuration(effectiveDurationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    ButtonGroup(modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(
                            onClick = {
                                val previous = sortedMoments.lastOrNull {
                                    it.timestampMs < playbackState.positionMs - 2_000L
                                }
                                onSeekTo(previous?.timestampMs ?: 0L)
                            },
                            modifier = Modifier.animateWidth(prevInteraction),
                            interactionSource = prevInteraction,
                        ) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = "Momento anterior",
                                )
                            }
                        }
                        Button(
                            onClick = onTogglePlayPause,
                            modifier = Modifier.weight(1.3f).animateWidth(playInteraction),
                            interactionSource = playInteraction,
                        ) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) {
                                        Icons.Rounded.Pause
                                    } else {
                                        Icons.Rounded.PlayArrow
                                    },
                                    contentDescription = if (playbackState.isPlaying) {
                                        "Pausar"
                                    } else {
                                        "Reproducir"
                                    },
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = {
                                val next = sortedMoments.firstOrNull {
                                    it.timestampMs > playbackState.positionMs + 500L
                                }
                                onSeekTo(next?.timestampMs ?: effectiveDurationMs)
                            },
                            modifier = Modifier.animateWidth(nextInteraction),
                            interactionSource = nextInteraction,
                        ) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Siguiente momento",
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CompactButton(onClick = onCycleSpeed) {
                            Text("${playbackState.speed}x")
                        }
                        CompactButton(onClick = onToggleSkipSilence) {
                            Text(if (playbackState.skipSilenceEnabled) "Silencio OFF" else "Normal")
                        }
                    }
                }

                EdgeButton(
                    onClick = onOpenMoments,
                    buttonSize = EdgeButtonSize.Small,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmark,
                        contentDescription = "Ver momentos clave",
                    )
                }
            }
        }
    }
}

@WearPreviewDevices
@Composable
private fun PlayerScreenPreview() {
    val sample = SampleVozyData.initialRecordings.first()
    VozyTheme {
        PlayerScreenContent(
            recording = sample,
            playbackState = PlaybackState(
                isPlaying = false,
                positionMs = 42_000L,
                durationMs = sample.durationMs,
                speed = 1.0f,
                skipSilenceEnabled = true,
                hasAudioFile = true,
            ),
            onTogglePlayPause = {},
            onSeekTo = {},
            onCycleSpeed = {},
            onToggleSkipSilence = {},
            onOpenMoments = {},
        )
    }
}
