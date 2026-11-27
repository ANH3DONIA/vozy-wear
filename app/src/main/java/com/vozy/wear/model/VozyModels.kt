package com.vozy.wear.model

import java.util.Locale

enum class MomentTag(val label: String) {
    KEY("Clave"),
    IDEA("Idea"),
    TASK("Tarea"),
    QUESTION("Pregunta"),
}

enum class SyncStatus(val label: String) {
    LOCAL_ONLY("Local"),
    PENDING("Pendiente"),
    SYNCING("Sincronizando"),
    SYNCED("Sincronizado"),
    FAILED("Error"),
}

enum class AudioQuality(val label: String, val subtitle: String) {
    SAVER("Ahorro", "32 kbps · Clases largas"),
    STANDARD("Estándar", "64 kbps · Recomendado"),
    HIGH("Alta", "128 kbps · Entrevistas"),
}

data class KeyMoment(
    val id: String,
    val timestampMs: Long,
    val tag: MomentTag,
    val noteText: String = "",
)

enum class SyncOperation {
    UPSERT,
    DELETE,
}

data class Recording(
    val id: String,
    val title: String,
    val filePath: String = "",
    val createdAtMs: Long = 0L,
    val createdAtLabel: String,
    val durationMs: Long,
    val noiseReductionApplied: Boolean,
    val syncStatus: SyncStatus,
    val moments: List<KeyMoment>,
)

data class VozySettings(
    val noiseReductionEnabled: Boolean = true,
    val skipSilenceDefault: Boolean = true,
    val audioQuality: AudioQuality = AudioQuality.STANDARD,
)

fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}

object SampleVozyData {
    val initialRecordings: List<Recording> = listOf(
        Recording(
            id = "rec-1",
            title = "Clase: Sistemas Distribuidos",
            createdAtLabel = "Hoy · 10:15",
            durationMs = 2_540_000L,
            noiseReductionApplied = true,
            syncStatus = SyncStatus.LOCAL_ONLY,
            moments = listOf(
                KeyMoment(
                    id = "m-1",
                    timestampMs = 195_000L,
                    tag = MomentTag.KEY,
                    noteText = "Teorema CAP y consistencia eventual",
                ),
                KeyMoment(
                    id = "m-2",
                    timestampMs = 840_000L,
                    tag = MomentTag.QUESTION,
                    noteText = "Preguntar sobre Raft vs Paxos",
                ),
                KeyMoment(
                    id = "m-3",
                    timestampMs = 1_920_000L,
                    tag = MomentTag.TASK,
                    noteText = "Entregar práctica el viernes",
                ),
            ),
        ),
        Recording(
            id = "rec-2",
            title = "Junta de producto Q4",
            createdAtLabel = "Ayer · 16:30",
            durationMs = 1_680_000L,
            noiseReductionApplied = true,
            syncStatus = SyncStatus.PENDING,
            moments = listOf(
                KeyMoment(
                    id = "m-4",
                    timestampMs = 260_000L,
                    tag = MomentTag.IDEA,
                    noteText = "Atajo de Tile para grabar en 1 toque",
                ),
                KeyMoment(
                    id = "m-5",
                    timestampMs = 1_110_000L,
                    tag = MomentTag.TASK,
                    noteText = "Validar pruebas de audio en ruido",
                ),
            ),
        ),
        Recording(
            id = "rec-3",
            title = "Entrevista usuario #4",
            createdAtLabel = "Lun · 11:00",
            durationMs = 925_000L,
            noiseReductionApplied = true,
            syncStatus = SyncStatus.SYNCED,
            moments = listOf(
                KeyMoment(
                    id = "m-6",
                    timestampMs = 412_000L,
                    tag = MomentTag.KEY,
                    noteText = "Usa salto de silencios al repasar",
                ),
            ),
        ),
    )
}
