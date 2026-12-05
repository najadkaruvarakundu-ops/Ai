package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SonuDarkColorScheme = darkColorScheme(
    primary = AuroraCyan,
    onPrimary = DeepOnAccent,
    primaryContainer = AuroraCyanDim,
    onPrimaryContainer = StarlightWhite,
    secondary = IrisViolet,
    onSecondary = StarlightWhite,
    secondaryContainer = IrisVioletDim,
    onSecondaryContainer = StarlightWhite,
    tertiary = KeralaAmber,
    onTertiary = DeepOnAccent,
    background = ObsidianVoid,
    onBackground = StarlightWhite,
    surface = MidnightDepth,
    onSurface = StarlightWhite,
    surfaceVariant = DeepSlateGlass,
    onSurfaceVariant = MistSilver,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = MidnightDepth,
    surfaceContainer = DeepSlateGlass,
    surfaceContainerHigh = ElevatedGlass,
    outline = GlassBorderSubtle,
    outlineVariant = SlateMuted,
    error = CoralAlert,
    onError = DeepOnAccent
)

val SonuShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SonuTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SonuDarkColorScheme,
        typography = SonuTypography,
        shapes = SonuShapes,
        content = content
    )
}
