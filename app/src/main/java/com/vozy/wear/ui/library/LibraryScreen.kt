package com.vozy.wear.ui.library

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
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
import androidx.wear.compose.material3.RevealValue
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwipeToReveal
import androidx.wear.compose.material3.SwipeToRevealDefaults
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TitleCard
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.material3.rememberRevealState
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.vozy.wear.model.Recording
import com.vozy.wear.model.SampleVozyData
import com.vozy.wear.model.formatDuration
import com.vozy.wear.theme.VozyTheme
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    recordings: List<Recording>,
    onOpenRecording: (String) -> Unit,
    onDeleteRecording: (String) -> Unit,
    onStartRecording: () -> Unit,
) {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val coroutineScope = rememberCoroutineScope()

    ScreenScaffold(
        scrollState = columnState,
        edgeButton = {
            EdgeButton(
                onClick = onStartRecording,
                modifier = Modifier.scrollable(
                    columnState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    overscrollEffect = rememberOverscrollEffect(),
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = "Nueva grabación",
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
                    Text("Grabaciones")
                }
            }

            if (recordings.isEmpty()) {
                item {
                    TitleCard(
                        onClick = onStartRecording,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        title = { Text("Sin grabaciones") },
                    ) {
                        Text("Toca el micrófono para capturar tu primera idea.")
                    }
                }
            } else {
                items(items = recordings, key = { it.id }) { recording ->
                    val revealState = rememberRevealState()

                    LaunchedEffect(columnState.isScrollInProgress) {
                        if (
                            columnState.isScrollInProgress &&
                            revealState.currentValue != RevealValue.Covered
                        ) {
                            coroutineScope.launch {
                                revealState.animateTo(targetValue = RevealValue.Covered)
                            }
                        }
                    }

                    SwipeToReveal(
                        revealState = revealState,
                        primaryAction = {
                            PrimaryActionButton(
                                onClick = { onDeleteRecording(recording.id) },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "Eliminar",
                                    )
                                },
                                text = { Text("Eliminar") },
                                modifier = Modifier.height(SwipeToRevealDefaults.LargeActionButtonHeight),
                            )
                        },
                        onSwipePrimaryAction = { onDeleteRecording(recording.id) },
                        modifier = Modifier
                            .transformedHeight(this@items, transformationSpec)
                            .animateItem()
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                    ) {
                        TitleCard(
                            onClick = { onOpenRecording(recording.id) },
                            transformation = SurfaceTransformation(transformationSpec),
                            title = {
                                Text(
                                    text = recording.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            subtitle = {
                                Text(
                                    text = "${recording.createdAtLabel} · ${formatDuration(recording.durationMs)}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            modifier = Modifier.semantics {
                                customActions = listOf(
                                    CustomAccessibilityAction("Eliminar") {
                                        onDeleteRecording(recording.id)
                                        true
                                    }
                                )
                            },
                        ) {
                            Text(
                                text = "${recording.moments.size} marcas · ${recording.syncStatus.label}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@WearPreviewDevices
@Composable
private fun LibraryScreenPreview() {
    VozyTheme {
        LibraryScreen(
            recordings = SampleVozyData.initialRecordings,
            onOpenRecording = {},
            onDeleteRecording = {},
            onStartRecording = {},
        )
    }
}
