package com.vozy.wear.audio

enum class RecordingStatus {
    IDLE,
    RECORDING,
    PAUSED,
    ERROR,
}

data class LiveRecordingState(
    val status: RecordingStatus = RecordingStatus.IDLE,
    val elapsedMs: Long = 0L,
    val amplitude: Float = 0f,
    val filePath: String = "",
    val noiseReductionActive: Boolean = false,
    val errorMessage: String? = null,
)

data class CompletedRecording(
    val filePath: String,
    val durationMs: Long,
    val noiseReductionApplied: Boolean,
)
