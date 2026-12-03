package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val KathaReelDarkColorScheme = darkColorScheme(
    primary = SaffronPrimary,
    onPrimary = SaffronOnPrimary,
    primaryContainer = SaffronContainer,
    onPrimaryContainer = SaffronOnContainer,
    secondary = PeacockSecondary,
    onSecondary = PeacockOnSecondary,
    secondaryContainer = PeacockContainer,
    onSecondaryContainer = PeacockOnContainer,
    tertiary = MarigoldTertiary,
    onTertiary = MarigoldOnTertiary,
    tertiaryContainer = MarigoldContainer,
    onTertiaryContainer = MarigoldOnContainer,
    background = StudioObsidianBg,
    onBackground = StudioOnSurface,
    surface = StudioSurface,
    onSurface = StudioOnSurface,
    surfaceVariant = StudioSurfaceVariant,
    onSurfaceVariant = StudioOnSurfaceMuted,
    surfaceContainerHigh = StudioSurfaceHigh,
    outline = StudioOutline,
    outlineVariant = StudioSurfaceHigh,
    error = StudioError,
    onError = Color.White,
    errorContainer = StudioErrorContainer,
    onErrorContainer = StudioOnErrorContainer
)

private val KathaReelLightColorScheme = lightColorScheme(
    primary = LightSaffronPrimary,
    onPrimary = Color.White,
    primaryContainer = LightSaffronContainer,
    onPrimaryContainer = LightSaffronOnContainer,
    secondary = LightPeacockSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightPeacockContainer,
    onSecondaryContainer = LightPeacockOnContainer,
    tertiary = LightMarigoldTertiary,
    onTertiary = Color.White,
    tertiaryContainer = LightMarigoldContainer,
    onTertiaryContainer = LightMarigoldOnContainer,
    background = LightCanvasBg,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    outline = LightOutline
)

private val KathaReelShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KathaReelTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) KathaReelDarkColorScheme else KathaReelLightColorScheme,
        typography = KathaReelTypography,
        shapes = KathaReelShapes,
        content = content
    )
}
