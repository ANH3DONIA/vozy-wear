package com.vozy.wear.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute : NavKey

@Serializable
data object RecordRoute : NavKey

@Serializable
data object LibraryRoute : NavKey

@Serializable
data class PlayerRoute(val recordingId: String, val initialPositionMs: Long = 0L) : NavKey

@Serializable
data class MomentsRoute(val recordingId: String, val currentPositionMs: Long = 0L) : NavKey

@Serializable
data object SettingsRoute : NavKey
