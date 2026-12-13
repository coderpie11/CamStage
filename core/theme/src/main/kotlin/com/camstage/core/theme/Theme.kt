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
    primary = LightCrimson, onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE1E3), onPrimaryContainer = Color(0xFF82152B),
    secondary = LightCrimson, onSecondary = Color.White,
    secondaryContainer = Color(0xFFEAE6E4), onSecondaryContainer = LightOnSurface,
    background = LightBackground, onBackground = LightOnSurface,
    surface = LightBackground, onSurface = LightOnSurface,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFFDFC),
    surfaceContainer = Color(0xFFF2EFEC), surfaceContainerHigh = Color(0xFFEDEAE7),
    surfaceContainerHighest = Color(0xFFE6E3E0),
    surfaceVariant = Color(0xFFEDEAE7), onSurfaceVariant = Color(0xFF5F606A),
    outline = Color(0xFF83818A), outlineVariant = Color(0xFFE0DCD9),
    surfaceTint = LightCrimson, inversePrimary = DarkCoral,
    error = Color(0xFFB3132E), onError = Color.White,
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkCoral, onPrimary = Color(0xFF340912),
    primaryContainer = Color(0xFF48222C), onPrimaryContainer = Color(0xFFFFDDE0),
    secondary = DarkCoral, onSecondary = DarkBackground,
    secondaryContainer = Color(0xFF32343D), onSecondaryContainer = DarkOnSurface,
    background = DarkBackground, onBackground = DarkOnSurface,
    surface = DarkBackground, onSurface = DarkOnSurface,
    surfaceContainerLowest = Color(0xFF0A0B0E), surfaceContainerLow = Color(0xFF1A1C22),
    surfaceContainer = Color(0xFF202229), surfaceContainerHigh = Color(0xFF282A33),
    surfaceContainerHighest = Color(0xFF333640),
    surfaceVariant = Color(0xFF23252D), onSurfaceVariant = Color(0xFFC0BEC6),
    outline = Color(0xFF95949F), outlineVariant = Color(0xFF373943),
    surfaceTint = DarkCoral, inversePrimary = LightCrimson,
    error = Color(0xFFFF9397), onError = Color(0xFF420010),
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
