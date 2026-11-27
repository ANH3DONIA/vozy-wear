package com.vozy.wear.ui.player

import android.app.RemoteInput
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TitleCard
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.input.RemoteInputIntentHelper
import com.vozy.wear.model.MomentTag
import com.vozy.wear.model.Recording
import com.vozy.wear.model.SampleVozyData
import com.vozy.wear.model.formatDuration
import com.vozy.wear.theme.VozyTheme

private const val KEY_QUICK_NOTE = "vozy_quick_note"

@Composable
fun MomentsScreen(
    recording: Recording,
    currentPositionMs: Long = 0L,
    onSelectMoment: (Long) -> Unit,
    onAddNoteMoment: (timestampMs: Long, tag: MomentTag, noteText: String) -> Unit,
) {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    val quickNoteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val noteText = result.data
            ?.let { RemoteInput.getResultsFromIntent(it) }
            ?.getCharSequence(KEY_QUICK_NOTE)
            ?.toString()
            .orEmpty()
            .trim()
        if (noteText.isNotBlank()) {
            onAddNoteMoment(currentPositionMs, MomentTag.KEY, noteText)
        }
    }

    val launchQuickNoteInput = {
        val remoteInput = RemoteInput.Builder(KEY_QUICK_NOTE)
            .setLabel("Dicta una nota rápida")
            .build()
        val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(remoteInput))
        quickNoteLauncher.launch(intent)
    }

    ScreenScaffold(
        scrollState = columnState,
        edgeButton = {
            EdgeButton(
                onClick = launchQuickNoteInput,
                modifier = Modifier.scrollable(
                    columnState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    overscrollEffect = rememberOverscrollEffect(),
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Añadir marcador",
                )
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
                    Text("Momentos clave")
                }
            }

            if (recording.moments.isEmpty()) {
                item {
                    TitleCard(
                        onClick = launchQuickNoteInput,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        title = { Text("Sin marcas todavía") },
                    ) {
                        Text("Agrega un momento clave para saltar directo a esa parte.")
                    }
                }
            } else {
                items(items = recording.moments, key = { it.id }) { moment ->
                    TitleCard(
                        onClick = { onSelectMoment(moment.timestampMs) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        title = {
                            Text(
                                text = "${moment.tag.label} · ${formatDuration(moment.timestampMs)}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        },
                    ) {
                        Text(
                            text = moment.noteText.ifBlank { "Sin nota adicional" },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@WearPreviewDevices
@Composable
private fun MomentsScreenPreview() {
    VozyTheme {
        MomentsScreen(
            recording = SampleVozyData.initialRecordings.first(),
            currentPositionMs = 15_000L,
            onSelectMoment = {},
            onAddNoteMoment = { _, _, _ -> },
        )
    }
}
