package com.vozy.wear.tile

import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material3.button
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.material3.textEdgeButton
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.vozy.wear.MainActivity
import com.vozy.wear.VozyApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class VozyTileService : TileService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onTileRequest(
        requestParams: RequestBuilders.TileRequest
    ): ListenableFuture<TileBuilders.Tile> = CallbackToFutureAdapter.getFuture { completer ->
        val job = serviceScope.launch {
            val count = try {
                (applicationContext as VozyApplication)
                    .container
                    .database
                    .recordingDao()
                    .countRecordings()
            } catch (_: Exception) {
                0
            }

            val rootLayout = buildTileLayout(requestParams, count)
            val tile = TileBuilders.Tile.Builder()
                .setResourcesVersion(RESOURCES_VERSION)
                .setTileTimeline(
                    TimelineBuilders.Timeline.fromLayoutElement(rootLayout)
                )
                .build()

            completer.set(tile)
        }

        completer.addCancellationListener({ job.cancel() }, Runnable::run)
        "VozyTileService.onTileRequest"
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest
    ): ListenableFuture<ResourceBuilders.Resources> = CallbackToFutureAdapter.getFuture { completer ->
        completer.set(
            ResourceBuilders.Resources.Builder()
                .setVersion(RESOURCES_VERSION)
                .build()
        )
        "VozyTileService.onTileResourcesRequest"
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private fun buildTileLayout(
        requestParams: RequestBuilders.TileRequest,
        recordingCount: Int
    ): LayoutElementBuilders.LayoutElement {
        val countLabel = if (recordingCount == 1) {
            "1 grabación"
        } else {
            "$recordingCount grabaciones"
        }

        return materialScope(
            context = this,
            deviceConfiguration = requestParams.deviceConfiguration
        ) {
            primaryLayout(
                titleSlot = {
                    text(text = "Vozy".layoutString)
                },
                mainSlot = {
                    button(
                        onClick = launchMainActivityClickable(
                            id = "vozy_tile_record",
                            target = TARGET_RECORD
                        ),
                        labelContent = {
                            text(text = "Grabar ahora".layoutString)
                        }
                    )
                },
                bottomSlot = {
                    textEdgeButton(
                        onClick = launchMainActivityClickable(
                            id = "vozy_tile_library",
                            target = TARGET_LIBRARY
                        ),
                        labelContent = {
                            text(text = countLabel.layoutString)
                        }
                    )
                }
            )
        }
    }

    private fun launchMainActivityClickable(
        id: String,
        target: String
    ): ModifiersBuilders.Clickable {
        val launchAction = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(MainActivity::class.java.name)
                    .addKeyToExtraMapping(
                        EXTRA_LAUNCH_TARGET,
                        ActionBuilders.AndroidStringExtra.Builder()
                            .setValue(target)
                            .build()
                    )
                    .build()
            )
            .build()

        return ModifiersBuilders.Clickable.Builder()
            .setId(id)
            .setOnClick(launchAction)
            .build()
    }

    companion object {
        private const val RESOURCES_VERSION = "1"
        const val EXTRA_LAUNCH_TARGET = "vozy_launch_target"
        const val TARGET_RECORD = "record"
        const val TARGET_LIBRARY = "library"
    }
}
