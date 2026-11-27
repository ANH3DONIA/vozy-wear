package com.vozy.wear.audio

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlaybackState(
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f,
    val skipSilenceEnabled: Boolean = true,
    val hasAudioFile: Boolean = false,
    val errorMessage: String? = null,
)

class SmartAudioPlayer(context: Context) {

    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var exoPlayer: ExoPlayer? = null
    private var playbackJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!_state.value.hasAudioFile) return
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startExoPolling()
            } else {
                stopPlaybackJob()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (!_state.value.hasAudioFile) return
            val player = exoPlayer ?: return
            when (playbackState) {
                Player.STATE_READY -> {
                    val dur = player.duration
                    if (dur != C.TIME_UNSET && dur > 0L) {
                        _state.update { it.copy(durationMs = dur) }
                    }
                }
                Player.STATE_ENDED -> {
                    stopPlaybackJob()
                    player.seekTo(0L)
                    player.pause()
                    _state.update { it.copy(isPlaying = false, positionMs = 0L) }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            stopPlaybackJob()
            _state.update {
                it.copy(
                    isPlaying = false,
                    errorMessage = error.localizedMessage ?: "Playback error",
                )
            }
        }
    }

    @OptIn(UnstableApi::class)
    fun load(
        filePath: String,
        fallbackDurationMs: Long,
        initialSkipSilence: Boolean,
        initialPositionMs: Long = 0L,
    ) {
        stopPlaybackJob()
        val safeFallbackDuration = fallbackDurationMs.coerceAtLeast(0L)
        val file = if (filePath.isNotBlank()) File(filePath) else null

        if (file != null && file.exists()) {
            val player = getOrCreateExoPlayer()
            val safeInitialPos = initialPositionMs.coerceAtLeast(0L)
            val currentSpeed = _state.value.speed

            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            player.skipSilenceEnabled = initialSkipSilence
            player.playbackParameters = PlaybackParameters(currentSpeed)
            player.seekTo(safeInitialPos)
            player.playWhenReady = false
            player.prepare()

            _state.update {
                it.copy(
                    isPlaying = false,
                    positionMs = safeInitialPos,
                    durationMs = safeFallbackDuration,
                    skipSilenceEnabled = initialSkipSilence,
                    hasAudioFile = true,
                    errorMessage = null,
                )
            }
        } else {
            exoPlayer?.let { player ->
                player.stop()
                player.clearMediaItems()
            }
            val safeInitialPos = initialPositionMs.coerceIn(0L, safeFallbackDuration)
            _state.update {
                it.copy(
                    isPlaying = false,
                    positionMs = safeInitialPos,
                    durationMs = safeFallbackDuration,
                    skipSilenceEnabled = initialSkipSilence,
                    hasAudioFile = false,
                    errorMessage = null,
                )
            }
        }
    }

    fun togglePlayPause() {
        if (_state.value.isPlaying) {
            pause()
        } else {
            play()
        }
    }

    fun play() {
        val current = _state.value
        if (current.hasAudioFile) {
            val player = exoPlayer ?: return
            _state.update { it.copy(errorMessage = null) }
            player.play()
        } else {
            if (current.isPlaying) return
            if (current.durationMs <= 0L) return
            _state.update { it.copy(isPlaying = true, errorMessage = null) }
            startSimulatedPlayback()
        }
    }

    fun pause() {
        if (_state.value.hasAudioFile) {
            exoPlayer?.pause()
            stopPlaybackJob()
            _state.update { it.copy(isPlaying = false) }
        } else {
            stopPlaybackJob()
            _state.update { it.copy(isPlaying = false) }
        }
    }

    fun seekTo(positionMs: Long) {
        val current = _state.value
        if (current.hasAudioFile) {
            val player = exoPlayer ?: return
            val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
                ?: current.durationMs.coerceAtLeast(0L)
            val target = if (duration > 0L) {
                positionMs.coerceIn(0L, duration)
            } else {
                positionMs.coerceAtLeast(0L)
            }
            player.seekTo(target)
            _state.update { it.copy(positionMs = target) }
        } else {
            val target = positionMs.coerceIn(0L, current.durationMs.coerceAtLeast(0L))
            _state.update { it.copy(positionMs = target) }
        }
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        _state.update { it.copy(speed = clamped) }
        exoPlayer?.playbackParameters = PlaybackParameters(clamped)
    }

    @OptIn(UnstableApi::class)
    fun setSkipSilence(enabled: Boolean) {
        _state.update { it.copy(skipSilenceEnabled = enabled) }
        exoPlayer?.skipSilenceEnabled = enabled
    }

    fun release() {
        stopPlaybackJob()
        scope.cancel()
        exoPlayer?.let { player ->
            player.removeListener(playerListener)
            player.release()
        }
        exoPlayer = null
    }

    private fun getOrCreateExoPlayer(): ExoPlayer {
        return exoPlayer ?: ExoPlayer.Builder(appContext)
            .setLooper(Looper.getMainLooper())
            .build()
            .also { player ->
                player.addListener(playerListener)
                exoPlayer = player
            }
    }

    private fun startExoPolling() {
        stopPlaybackJob()
        playbackJob = scope.launch {
            while (isActive) {
                val player = exoPlayer ?: break
                val pos = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration
                _state.update { state ->
                    state.copy(
                        positionMs = pos,
                        durationMs = if (dur != C.TIME_UNSET && dur > 0L) dur else state.durationMs,
                    )
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun startSimulatedPlayback() {
        stopPlaybackJob()
        playbackJob = scope.launch {
            while (isActive) {
                delay(POLL_INTERVAL_MS)
                val current = _state.value
                if (!current.isPlaying || current.hasAudioFile) break
                val step = (POLL_INTERVAL_MS * current.speed).toLong().coerceAtLeast(1L)
                val nextPos = current.positionMs + step
                if (nextPos >= current.durationMs) {
                    _state.update { it.copy(positionMs = 0L, isPlaying = false) }
                    break
                } else {
                    _state.update { it.copy(positionMs = nextPos) }
                }
            }
        }
    }

    private fun stopPlaybackJob() {
        playbackJob?.cancel()
        playbackJob = null
    }

    private companion object {
        const val POLL_INTERVAL_MS = 250L
    }
}
