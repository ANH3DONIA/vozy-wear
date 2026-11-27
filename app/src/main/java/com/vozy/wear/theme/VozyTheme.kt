package com.vozy.wear.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

private val VozyColorScheme = ColorScheme(
    primary = Color(0xFFFF6B6B),
    primaryDim = Color(0xFFE05252),
    primaryContainer = Color(0xFF4D1518),
    onPrimary = Color(0xFF280003),
    onPrimaryContainer = Color(0xFFFFDAD9),
    secondary = Color(0xFF7AD7F0),
    secondaryDim = Color(0xFF56B8D4),
    secondaryContainer = Color(0xFF0E3542),
    onSecondary = Color(0xFF002430),
    onSecondaryContainer = Color(0xFFC2EEFF),
    tertiary = Color(0xFFB7F0A5),
    tertiaryDim = Color(0xFF8FD47A),
    tertiaryContainer = Color(0xFF1F3B17),
    onTertiary = Color(0xFF0A2404),
    onTertiaryContainer = Color(0xFFD6FFCA),
    surfaceContainerLow = Color(0xFF14161A),
    surfaceContainer = Color(0xFF1C1F25),
    surfaceContainerHigh = Color(0xFF262A32),
    onSurface = Color(0xFFF2F4F8),
    onSurfaceVariant = Color(0xFFB4BCC8),
    outline = Color(0xFF5D6573),
    outlineVariant = Color(0xFF333944),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF2F4F8),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

@Composable
fun VozyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VozyColorScheme,
        content = content,
    )
}
