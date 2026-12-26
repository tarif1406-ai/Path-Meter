package com.tarif.pathmeter.feature.speed

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.tarif.pathmeter.core.model.GpsConnectionState
import com.tarif.pathmeter.core.model.SpeedUnit
import com.tarif.pathmeter.core.permission.PermissionRequirements
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens
import com.tarif.pathmeter.core.theme.TelemetryTextStyles
import com.tarif.pathmeter.core.ui.components.GlassCard
import com.tarif.pathmeter.core.ui.components.GpsStatusBadge
import com.tarif.pathmeter.core.ui.components.MetricTile
import com.tarif.pathmeter.core.ui.components.MovementModeSelector
import com.tarif.pathmeter.core.ui.components.SpeedGauge
import com.tarif.pathmeter.core.ui.components.accentColor

@Composable
fun SpeedScreen(
    uiState: SpeedUiState,
    onSelectMode: (com.tarif.pathmeter.core.model.MovementMode) -> Unit,
    onSelectUnit: (SpeedUnit) -> Unit,
    onOpenGpsInfo: () -> Unit,
    onRefreshCapabilities: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tokens = PathMeterThemeTokens.colors
    val modeAccent = uiState.activeMode.accentColor()
    val unit = uiState.settings.speedUnit
    val limitKmh = uiState.settings.speedLimitKmhFor(uiState.activeMode)
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshCapabilities()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        onRefreshCapabilities()
    }

    val statusText = when {
        !uiState.telemetry.hasLocationPermission -> stringResource(R.string.speed_permission_needed)
        uiState.telemetry.connectionState == GpsConnectionState.ENGINE_OFFLINE ->
            stringResource(R.string.speed_stationary_ready)
        else -> stringResource(R.string.speed_waiting_signal)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        modeAccent.copy(alpha = 0.08f),
                        colors.background,
                        colors.background,
                    ),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Cockpit header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.speed_screen_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.app_tagline),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                GpsStatusBadge(
                    state = uiState.telemetry.connectionState,
                    onClick = onOpenGpsInfo,
                )
            }

            // Five movement modes selector
            MovementModeSelector(
                selectedMode = uiState.activeMode,
                onModeSelected = onSelectMode,
            )

            // Centerpiece digital speedometer gauge
            SpeedGauge(
                currentSpeedMs = uiState.telemetry.currentSpeedMs,
                mode = uiState.activeMode,
                unit = unit,
                speedLimitKmh = limitKmh,
                statusLabel = statusText,
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .widthIn(max = 330.dp),
            )

            // Live unit switcher pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpeedUnit.entries.forEach { option ->
                    val selected = option == unit
                    Surface(
                        onClick = { onSelectUnit(option) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) modeAccent.copy(alpha = 0.18f) else colors.surfaceContainer,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) modeAccent else tokens.glassBorder,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("speed_unit_${option.id}"),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        ) {
                            Text(
                                text = stringResource(option.labelRes),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) modeAccent else colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Alert limit chip row
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceContainer,
                border = BorderStroke(1.dp, tokens.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = tokens.danger,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.speed_limit_label),
                            style = TelemetryTextStyles.MicroLabel,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "${unit.formatLimitFromKmh(limitKmh)} ${stringResource(unit.labelRes)}",
                        style = TelemetryTextStyles.MetricValueSmall,
                        color = tokens.danger,
                    )
                }
            }

            // 2x2 Primary Telemetry Grid (strictly honest -- no fake readings)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricTile(
                    label = stringResource(R.string.speed_max_label),
                    value = unit.formatSpeed(uiState.telemetry.maxSpeedMs),
                    unitLabel = stringResource(unit.labelRes),
                    icon = Icons.Rounded.TrendingUp,
                    accentColor = modeAccent,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = stringResource(R.string.speed_avg_label),
                    value = unit.formatSpeed(uiState.telemetry.avgSpeedMs),
                    unitLabel = stringResource(unit.labelRes),
                    icon = Icons.Rounded.Speed,
                    accentColor = modeAccent,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricTile(
                    label = stringResource(R.string.speed_h_accuracy_label),
                    value = uiState.telemetry.horizontalAccuracyMeters?.let { "±${it.toInt()}" } ?: "--",
                    unitLabel = "m",
                    subtitle = "Lat / Lon fix",
                    icon = Icons.Rounded.MyLocation,
                    accentColor = colors.primary,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = stringResource(R.string.speed_s_accuracy_label),
                    value = uiState.telemetry.speedAccuracyMs?.let { "±%.1f".format(it) } ?: "--",
                    unitLabel = "m/s",
                    subtitle = "Velocity est.",
                    icon = Icons.Rounded.GpsFixed,
                    accentColor = tokens.good,
                    modifier = Modifier.weight(1f),
                )
            }

            // Real location permission card or honest Phase 2 status card
            if (!uiState.telemetry.hasLocationPermission) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = tokens.warning.copy(alpha = 0.45f),
                    containerColor = tokens.warningContainer.copy(alpha = 0.35f),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.speed_permission_needed),
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.warning,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Path Meter uses Android LocationManager (GPS_PROVIDER) directly on-device with zero cloud dependency.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            permissionLauncher.launch(PermissionRequirements.foregroundLocationPermissions)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.warning,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("grant_location_permission_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_grant_location),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            } else {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(18.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.label_phase_1_badge),
                                style = TelemetryTextStyles.MicroLabel,
                                color = colors.primary,
                            )
                            Text(
                                text = stringResource(R.string.speed_no_readings_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
