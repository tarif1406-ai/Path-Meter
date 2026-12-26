package com.tarif.pathmeter.core.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class PathMeterExtendedColors(
    val glassSurface: Color,
    val glassBorder: Color,
    val hairline: Color,
    val good: Color,
    val goodContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val inkTertiary: Color,
    val modeWalking: Color,
    val modeRunning: Color,
    val modeCycling: Color,
    val modeMotorcycle: Color,
    val modeCar: Color,
)

private val DefaultExtendedColors = PathMeterExtendedColors(
    glassSurface = GlassSurface,
    glassBorder = GlassBorder,
    hairline = HairlineDivider,
    good = PulseEmerald,
    goodContainer = PulseEmeraldDim,
    warning = SignalAmber,
    warningContainer = SignalAmberDim,
    danger = AlertCrimson,
    dangerContainer = AlertCrimsonDim,
    inkTertiary = InkTertiary,
    modeWalking = ModeWalkingAccent,
    modeRunning = ModeRunningAccent,
    modeCycling = ModeCyclingAccent,
    modeMotorcycle = ModeMotorcycleAccent,
    modeCar = ModeCarAccent,
)

val LocalPathMeterColors = staticCompositionLocalOf { DefaultExtendedColors }

private val PureAmoledColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = InkInverse,
    primaryContainer = ElectricCyanDim,
    onPrimaryContainer = ElectricCyan,
    secondary = PulseEmerald,
    onSecondary = InkInverse,
    secondaryContainer = PulseEmeraldDim,
    onSecondaryContainer = PulseEmerald,
    tertiary = SignalAmber,
    onTertiary = InkInverse,
    tertiaryContainer = SignalAmberDim,
    onTertiaryContainer = SignalAmber,
    error = AlertCrimson,
    onError = InkPrimary,
    errorContainer = AlertCrimsonDim,
    onErrorContainer = AlertCrimson,
    background = AmoledBlack,
    onBackground = InkPrimary,
    surface = ObsidianSurface,
    onSurface = InkPrimary,
    surfaceVariant = CarbonSurface,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = AmoledBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = CarbonSurface,
    surfaceContainerHigh = GraphiteContainer,
    surfaceContainerHighest = SlateContainerHigh,
    outline = GlassBorder,
    outlineVariant = HairlineDivider,
)

private val CharcoalDarkColorScheme = PureAmoledColorScheme.copy(
    background = CharcoalNightBackground,
    surface = CarbonSurface,
    surfaceContainerLowest = CharcoalNightBackground,
)

@Composable
fun PathMeterTheme(
    pureAmoled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val scheme = if (pureAmoled) PureAmoledColorScheme else CharcoalDarkColorScheme
    CompositionLocalProvider(LocalPathMeterColors provides DefaultExtendedColors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = PathMeterTypography,
            shapes = PathMeterShapes,
            content = content,
        )
    }
}

object PathMeterThemeTokens {
    val colors: PathMeterExtendedColors
        @Composable get() = LocalPathMeterColors.current
}
