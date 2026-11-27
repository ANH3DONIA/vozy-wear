package com.vozy.wear.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import com.vozy.wear.model.AudioQuality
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
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

class VozyRecorderEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(LiveRecordingState())
    val state: StateFlow<LiveRecordingState> = _state.asStateFlow()

    private val isRecording = AtomicBoolean(false)
    private val isPaused = AtomicBoolean(false)

    private var recordingJob: Job? = null
    private var currentOutputFile: File? = null
    private var lastElapsedMs: Long = 0L
    private var lastNoiseReductionActive: Boolean = false

    @SuppressLint("MissingPermission")
    fun start(
        outputFile: File,
        noiseReductionEnabled: Boolean,
        quality: AudioQuality,
    ) {
        if (isRecording.get()) {
            return
        }

        outputFile.parentFile?.mkdirs()
        currentOutputFile = outputFile
        lastElapsedMs = 0L
        lastNoiseReductionActive = false
        isPaused.set(false)
        isRecording.set(true)

        recordingJob = scope.launch {
            runRecordingLoop(
                outputFile = outputFile,
                noiseReductionEnabled = noiseReductionEnabled,
                bitrate = quality.toBitrate(),
            )
        }
    }

    fun pause() {
        if (!isRecording.get() || isPaused.get()) return
        isPaused.set(true)
        _state.update { current ->
            if (current.status == RecordingStatus.RECORDING) {
                current.copy(status = RecordingStatus.PAUSED, amplitude = 0f)
            } else {
                current
            }
        }
    }

    fun resume() {
        if (!isRecording.get() || !isPaused.get()) return
        isPaused.set(false)
        _state.update { current ->
            if (current.status == RecordingStatus.PAUSED) {
                current.copy(status = RecordingStatus.RECORDING)
            } else {
                current
            }
        }
    }

    suspend fun stop(): CompletedRecording? {
        if (!isRecording.getAndSet(false)) {
            return null
        }
        isPaused.set(false)
        recordingJob?.join()
        recordingJob = null

        val outputPath = currentOutputFile?.absolutePath.orEmpty()
        val durationMs = lastElapsedMs
        val nrApplied = lastNoiseReductionActive
        currentOutputFile = null

        _state.value = LiveRecordingState()

        return if (outputPath.isNotEmpty() && File(outputPath).exists()) {
            CompletedRecording(
                filePath = outputPath,
                durationMs = durationMs,
                noiseReductionApplied = nrApplied,
            )
        } else {
            null
        }
    }

    fun release() {
        isRecording.set(false)
        isPaused.set(false)
        recordingJob?.cancel()
        recordingJob = null
        currentOutputFile = null
        _state.value = LiveRecordingState()
        scope.cancel()
    }

    @SuppressLint("MissingPermission")
    private suspend fun runRecordingLoop(
        outputFile: File,
        noiseReductionEnabled: Boolean,
        bitrate: Int,
    ) {
        var audioRecord: AudioRecord? = null
        var noiseSuppressor: NoiseSuppressor? = null
        var agc: AutomaticGainControl? = null
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var audioTrackIndex = -1

        try {
            val minBufferSize = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT,
            )
            if (minBufferSize == AudioRecord.ERROR || minBufferSize == AudioRecord.ERROR_BAD_VALUE) {
                throw IllegalStateException("AudioRecord buffer size unavailable: $minBufferSize")
            }
            val bufferSize = maxOf(minBufferSize * 2, DEFAULT_BUFFER_SIZE)

            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT,
                bufferSize,
            )
            if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                throw IllegalStateException("AudioRecord failed to initialize")
            }

            var nrActive = false
            if (noiseReductionEnabled) {
                if (NoiseSuppressor.isAvailable()) {
                    noiseSuppressor = runCatching {
                        NoiseSuppressor.create(audioRecord.audioSessionId)?.apply {
                            enabled = true
                        }
                    }.getOrNull()
                }
                if (AutomaticGainControl.isAvailable()) {
                    agc = runCatching {
                        AutomaticGainControl.create(audioRecord.audioSessionId)?.apply {
                            enabled = true
                        }
                    }.getOrNull()
                }
                nrActive = (noiseSuppressor?.enabled == true) || (agc?.enabled == true)
            }
            lastNoiseReductionActive = nrActive

            val format = MediaFormat.createAudioFormat(
                MIME_TYPE_AAC,
                SAMPLE_RATE,
                CHANNEL_COUNT,
            ).apply {
                setInteger(
                    MediaFormat.KEY_AAC_PROFILE,
                    MediaCodecInfo.CodecProfileLevel.AACObjectLC,
                )
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, bufferSize)
            }

            codec = MediaCodec.createEncoderByType(MIME_TYPE_AAC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            audioRecord.startRecording()
            var recordHardwareActive = true

            _state.value = LiveRecordingState(
                status = RecordingStatus.RECORDING,
                elapsedMs = 0L,
                amplitude = 0f,
                filePath = outputFile.absolutePath,
                noiseReductionActive = nrActive,
                errorMessage = null,
            )

            val pcmBuffer = ByteArray(bufferSize)
            val bufferInfo = MediaCodec.BufferInfo()
            var totalSamples = 0L

            while (isRecording.get()) {
                if (isPaused.get()) {
                    if (recordHardwareActive) {
                        runCatching { audioRecord.stop() }
                        recordHardwareActive = false
                    }
                    delay(PAUSE_POLL_INTERVAL_MS)
                    continue
                } else if (!recordHardwareActive) {
                    audioRecord.startRecording()
                    recordHardwareActive = true
                }

                val bytesRead = audioRecord.read(pcmBuffer, 0, pcmBuffer.size)
                if (bytesRead <= 0) {
                    continue
                }

                val samplesRead = bytesRead / BYTES_PER_SAMPLE
                val amplitude = computeNormalizedRms(pcmBuffer, bytesRead)

                var offset = 0
                while (offset < bytesRead && isRecording.get()) {
                    val inputIndex = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex) ?: break
                        inputBuffer.clear()
                        val chunkSize = minOf(bytesRead - offset, inputBuffer.remaining())
                        inputBuffer.put(pcmBuffer, offset, chunkSize)
                        val ptsUs = (totalSamples * 1_000_000L) / SAMPLE_RATE
                        codec.queueInputBuffer(inputIndex, 0, chunkSize, ptsUs, 0)
                        totalSamples += chunkSize / BYTES_PER_SAMPLE
                        offset += chunkSize
                    } else {
                        val muxState = drainEncoder(
                            codec = codec,
                            muxer = muxer,
                            bufferInfo = bufferInfo,
                            muxerStarted = muxerStarted,
                            audioTrackIndex = audioTrackIndex,
                            endOfStream = false,
                        )
                        muxerStarted = muxState.muxerStarted
                        audioTrackIndex = muxState.audioTrackIndex
                    }
                }

                val muxState = drainEncoder(
                    codec = codec,
                    muxer = muxer,
                    bufferInfo = bufferInfo,
                    muxerStarted = muxerStarted,
                    audioTrackIndex = audioTrackIndex,
                    endOfStream = false,
                )
                muxerStarted = muxState.muxerStarted
                audioTrackIndex = muxState.audioTrackIndex

                val elapsedMs = (totalSamples * 1000L) / SAMPLE_RATE
                lastElapsedMs = elapsedMs

                if (!isPaused.get() && isRecording.get()) {
                    _state.value = LiveRecordingState(
                        status = RecordingStatus.RECORDING,
                        elapsedMs = elapsedMs,
                        amplitude = amplitude,
                        filePath = outputFile.absolutePath,
                        noiseReductionActive = nrActive,
                        errorMessage = null,
                    )
                }
            }

            // Signal EOS and drain remaining encoded frames
            val eosIndex = codec.dequeueInputBuffer(CODEC_EOS_TIMEOUT_US)
            if (eosIndex >= 0) {
                val ptsUs = (totalSamples * 1_000_000L) / SAMPLE_RATE
                codec.queueInputBuffer(
                    eosIndex,
                    0,
                    0,
                    ptsUs,
                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                )
            }
            val finalMuxState = drainEncoder(
                codec = codec,
                muxer = muxer,
                bufferInfo = bufferInfo,
                muxerStarted = muxerStarted,
                audioTrackIndex = audioTrackIndex,
                endOfStream = true,
            )
            muxerStarted = finalMuxState.muxerStarted
        } catch (t: Throwable) {
            isRecording.set(false)
            isPaused.set(false)
            _state.value = LiveRecordingState(
                status = RecordingStatus.ERROR,
                elapsedMs = lastElapsedMs,
                amplitude = 0f,
                filePath = outputFile.absolutePath,
                noiseReductionActive = lastNoiseReductionActive,
                errorMessage = t.message ?: "Error al grabar audio",
            )
        } finally {
            runCatching { noiseSuppressor?.release() }
            runCatching { agc?.release() }
            runCatching {
                if (audioRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    audioRecord.stop()
                }
            }
            runCatching { audioRecord?.release() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private data class MuxerState(
        val muxerStarted: Boolean,
        val audioTrackIndex: Int,
    )

    private fun drainEncoder(
        codec: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        muxerStarted: Boolean,
        audioTrackIndex: Int,
        endOfStream: Boolean,
    ): MuxerState {
        var started = muxerStarted
        var trackIdx = audioTrackIndex
        val timeoutUs = if (endOfStream) CODEC_EOS_TIMEOUT_US else 0L

        while (true) {
            val outputIndex = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
            when {
                outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                    break
                }

                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!started) {
                        trackIdx = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        started = true
                    }
                }

                outputIndex >= 0 -> {
                    val encodedData = codec.getOutputBuffer(outputIndex)
                    val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                    if (encodedData != null && !isConfig && bufferInfo.size > 0 && started) {
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(trackIdx, encodedData, bufferInfo)
                    }
                    codec.releaseOutputBuffer(outputIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
        return MuxerState(muxerStarted = started, audioTrackIndex = trackIdx)
    }

    private fun computeNormalizedRms(pcmBuffer: ByteArray, bytesRead: Int): Float {
        val sampleCount = bytesRead / BYTES_PER_SAMPLE
        if (sampleCount <= 0) return 0f

        var sumSquares = 0.0
        var i = 0
        while (i + 1 < bytesRead) {
            val low = pcmBuffer[i].toInt() and 0xFF
            val high = pcmBuffer[i + 1].toInt()
            val sample = ((high shl 8) or low).toShort().toDouble()
            sumSquares += sample * sample
            i += 2
        }

        val rms = sqrt(sumSquares / sampleCount)
        return (rms / RMS_NORMALIZATION_CEILING).toFloat().coerceIn(0f, 1f)
    }

    private fun AudioQuality.toBitrate(): Int = when (this) {
        AudioQuality.SAVER -> 32_000
        AudioQuality.STANDARD -> 64_000
        AudioQuality.HIGH -> 128_000
    }

    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val CHANNEL_COUNT = 1
        private const val BYTES_PER_SAMPLE = 2
        private const val DEFAULT_BUFFER_SIZE = 4096
        private const val MIME_TYPE_AAC = MediaFormat.MIMETYPE_AUDIO_AAC
        private const val CODEC_TIMEOUT_US = 10_000L
        private const val CODEC_EOS_TIMEOUT_US = 50_000L
        private const val PAUSE_POLL_INTERVAL_MS = 25L
        private const val RMS_NORMALIZATION_CEILING = 16_384.0
    }
}
