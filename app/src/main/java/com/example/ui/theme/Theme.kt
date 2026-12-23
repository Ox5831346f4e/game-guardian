package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val X140NDarkColorScheme = darkColorScheme(
    primary = NeonGreen,
    onPrimary = OnNeonDark,
    primaryContainer = NeonGreenContainer,
    onPrimaryContainer = NeonGreenBright,
    secondary = CyberTeal,
    onSecondary = OnNeonDark,
    secondaryContainer = CyberTealContainer,
    onSecondaryContainer = CyberTeal,
    tertiary = SignalAmber,
    onTertiary = OnNeonDark,
    tertiaryContainer = SignalAmberContainer,
    onTertiaryContainer = SignalAmber,
    background = ObsidianVoid,
    onBackground = MintWhite,
    surface = CarbonBase,
    onSurface = MintWhite,
    surfaceVariant = CarbonElevated,
    onSurfaceVariant = SageMuted,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = CarbonBase,
    surfaceContainer = CarbonPanel,
    surfaceContainerHigh = CarbonElevated,
    surfaceContainerHighest = CarbonHighest,
    outline = TacticalBorder,
    outlineVariant = CarbonHighest,
    error = AlertCrimson,
    onError = MintWhite,
    errorContainer = AlertCrimsonContainer,
    onErrorContainer = AlertCrimson
)

val X140NShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun X140NTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = X140NDarkColorScheme,
        typography = Typography,
        shapes = X140NShapes,
        content = content
    )
}
