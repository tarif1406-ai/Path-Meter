package com.tarif.pathmeter.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.TwoWheeler
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens

fun MovementMode.iconVector(): ImageVector = when (this) {
    MovementMode.WALKING -> Icons.AutoMirrored.Rounded.DirectionsWalk
    MovementMode.RUNNING -> Icons.AutoMirrored.Rounded.DirectionsRun
    MovementMode.CYCLING -> Icons.AutoMirrored.Rounded.DirectionsBike
    MovementMode.MOTORCYCLE -> Icons.Rounded.TwoWheeler
    MovementMode.CAR -> Icons.Rounded.DirectionsCar
}

@Composable
fun MovementMode.accentColor(): Color {
    val tokens = PathMeterThemeTokens.colors
    return when (this) {
        MovementMode.WALKING -> tokens.modeWalking
        MovementMode.RUNNING -> tokens.modeRunning
        MovementMode.CYCLING -> tokens.modeCycling
        MovementMode.MOTORCYCLE -> tokens.modeMotorcycle
        MovementMode.CAR -> tokens.modeCar
    }
}
