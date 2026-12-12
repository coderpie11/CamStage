package com.camstage.core.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class CamStageSemanticColors(
    val recordingActive: Color = RecordingActiveRed,
)

val LocalCamStageColors = staticCompositionLocalOf { CamStageSemanticColors() }

private val LightColorScheme = lightColorScheme(
    primary = LightAccentIndigo,
    onPrimary = LightBackground,
    primaryContainer = LightAccentIndigo.copy(alpha = 0.12f),
    onPrimaryContainer = LightAccentIndigo,
    secondary = LightAccentIndigo,
    onSecondary = LightBackground,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightBackground,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurface.copy(alpha = 0.72f),
    outline = LightOutline,
    outlineVariant = LightOutline.copy(alpha = 0.6f),
    error = RecordingActiveRed,
    onError = LightBackground,
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkAccentIndigo,
    onPrimary = DarkBackground,
    primaryContainer = DarkAccentIndigo.copy(alpha = 0.18f),
    onPrimaryContainer = DarkAccentIndigo,
    secondary = DarkAccentIndigo,
    onSecondary = DarkBackground,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkBackground,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurface.copy(alpha = 0.72f),
    outline = DarkOutline,
    outlineVariant = DarkOutline.copy(alpha = 0.6f),
    error = RecordingActiveRed,
    onError = DarkOnSurface,
)

@Composable
fun CamStageTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(
        LocalCamStageColors provides CamStageSemanticColors(recordingActive = RecordingActiveRed),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CamStageTypography,
            content = content,
        )
    }
}
