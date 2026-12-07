package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.example.data.model.AppThemePreset

private fun buildStudioDarkColorScheme(palette: StudioColorPalette): ColorScheme = darkColorScheme(
    primary = palette.primary,
    onPrimary = palette.onPrimary,
    primaryContainer = palette.primaryContainer,
    onPrimaryContainer = palette.primaryLight,
    secondary = palette.secondary,
    onSecondary = palette.onSecondary,
    secondaryContainer = palette.secondaryContainer,
    onSecondaryContainer = palette.secondaryLight,
    tertiary = palette.tertiary,
    onTertiary = palette.onTertiary,
    tertiaryContainer = palette.tertiaryContainer,
    onTertiaryContainer = palette.tertiaryLight,
    background = palette.background,
    onBackground = palette.inkPrimary,
    surface = palette.surface,
    onSurface = palette.inkPrimary,
    surfaceVariant = palette.surfaceHigh,
    onSurfaceVariant = palette.inkSecondary,
    surfaceContainerLowest = palette.background,
    surfaceContainerLow = palette.surfaceLow,
    surfaceContainer = palette.surfaceContainer,
    surfaceContainerHigh = palette.surfaceHigh,
    surfaceContainerHighest = palette.surfaceHighest,
    outline = palette.outline,
    outlineVariant = palette.outlineVariant,
    error = StudioError,
    onError = StudioOnError,
    errorContainer = StudioErrorContainer,
    onErrorContainer = StudioOnErrorContainer
)

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SuyogStudioTheme(
    themePreset: AppThemePreset = AppThemePreset.EMERALD_AMOLED,
    content: @Composable () -> Unit
) {
    val palette = paletteForThemePreset(themePreset)
    if (ActiveStudioPaletteState.value != palette) {
        ActiveStudioPaletteState.value = palette
    }
    val colorScheme = remember(palette) { buildStudioDarkColorScheme(palette) }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = StudioShapes,
        content = content
    )
}
