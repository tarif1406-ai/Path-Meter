package com.tarif.pathmeter.feature.speed

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.tarif.pathmeter.core.model.GpsConnectionState
import com.tarif.pathmeter.core.model.MovementMode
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
    onSelectMode: (MovementMode) -> Unit,
    onSelectUnit: (SpeedUnit) -> Unit,
    onOpenGpsInfo: () -> Unit,
    onRefreshCapabilities: () -> Unit,
    onResetStats: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val tokens = PathMeterThemeTokens.colors
    val modeAccent = uiState.activeMode.accentColor()
    val unit = uiState.settings.speedUnit
    val telemetry = uiState.telemetry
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
        !telemetry.hasLocationPermission -> stringResource(R.string.speed_permission_needed)
        !telemetry.isGpsProviderEnabled -> stringResource(R.string.speed_gps_disabled)
        telemetry.connectionState == GpsConnectionState.SIGNAL_LOST -> stringResource(R.string.speed_signal_lost)
        telemetry.connectionState == GpsConnectionState.STALE -> stringResource(R.string.speed_stale_signal)
        telemetry.connectionState == GpsConnectionState.SEARCHING -> stringResource(R.string.speed_searching_satellites)
        telemetry.isOverSpeedLimit -> stringResource(R.string.speed_over_limit)
        telemetry.isStationary -> stringResource(R.string.speed_stationary_active)
        telemetry.connectionState == GpsConnectionState.SIGNAL_WEAK -> stringResource(R.string.speed_weak_signal)
        telemetry.connectionState == GpsConnectionState.LOCKED && telemetry.currentSpeedMs == null ->
            stringResource(R.string.speed_no_velocity_data)
        telemetry.connectionState == GpsConnectionState.LOCKED -> stringResource(R.string.speed_live_lock)
        else -> stringResource(R.string.speed_waiting_signal)
    }

    val ambientAccent = if (telemetry.isOverSpeedLimit) tokens.danger else modeAccent

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        ambientAccent.copy(alpha = if (telemetry.isOverSpeedLimit) 0.16f else 0.08f),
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                    state = telemetry.connectionState,
                    onClick = onOpenGpsInfo,
                )
            }

            // Five movement modes selector
            MovementModeSelector(
                selectedMode = uiState.activeMode,
                onModeSelected = onSelectMode,
            )

            // Live Over-Limit alert banner
            AnimatedVisibility(visible = telemetry.isOverSpeedLimit) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.dangerContainer,
                    border = BorderStroke(1.dp, tokens.danger),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = tokens.danger,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "${stringResource(R.string.speed_over_limit)} · ${unit.formatLimitFromKmh(limitKmh)} ${stringResource(unit.labelRes)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.danger,
                        )
                    }
                }
            }

            // Centerpiece digital speedometer gauge
            SpeedGauge(
                currentSpeedMs = telemetry.currentSpeedMs,
                mode = uiState.activeMode,
                unit = unit,
                speedLimitKmh = limitKmh,
                statusLabel = statusText,
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .widthIn(max = 320.dp),
            )

            // Unit switcher pills + Reset Max/Avg button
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
                            modifier = Modifier.padding(horizontal = 18.dp),
                        ) {
                            Text(
                                text = stringResource(option.labelRes),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) modeAccent else colors.onSurfaceVariant,
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = colors.surfaceContainer,
                    border = BorderStroke(1.dp, tokens.glassBorder),
                ) {
                    IconButton(
                        onClick = onResetStats,
                        modifier = Modifier.testTag("speed_reset_stats_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = stringResource(R.string.cd_reset_speed_stats),
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Live GNSS satellite & alert limit strip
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
                            imageVector = Icons.Rounded.SatelliteAlt,
                            contentDescription = null,
                            tint = if ((telemetry.satellitesUsed ?: 0) >= 4) tokens.good else colors.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        val satLabel = if (telemetry.satellitesUsed != null && telemetry.satellitesInView != null) {
                            "${telemetry.satellitesUsed}/${telemetry.satellitesInView} sat"
                        } else {
                            "--/-- sat"
                        }
                        Text(
                            text = satLabel,
                            style = TelemetryTextStyles.MetricValueSmall,
                            color = colors.onBackground,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = tokens.danger,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "${unit.formatLimitFromKmh(limitKmh)} ${stringResource(unit.labelRes)}",
                            style = TelemetryTextStyles.MetricValueSmall,
                            color = tokens.danger,
                        )
                    }
                }
            }

            // 2x2 Primary Telemetry Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricTile(
                    label = stringResource(R.string.speed_max_label),
                    value = unit.formatSpeed(telemetry.maxSpeedMs),
                    unitLabel = stringResource(unit.labelRes),
                    icon = Icons.Rounded.TrendingUp,
                    accentColor = modeAccent,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = stringResource(R.string.speed_avg_label),
                    value = unit.formatSpeed(telemetry.avgSpeedMs),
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
                    value = telemetry.horizontalAccuracyMeters?.let { "±%.1f".format(it) } ?: "--",
                    unitLabel = "m",
                    subtitle = "Lat / Lon fix",
                    icon = Icons.Rounded.MyLocation,
                    accentColor = colors.primary,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = stringResource(R.string.speed_s_accuracy_label),
                    value = telemetry.speedAccuracyMs?.let { "±%.2f".format(it) } ?: "--",
                    unitLabel = "m/s",
                    subtitle = "Velocity est.",
                    icon = Icons.Rounded.GpsFixed,
                    accentColor = tokens.good,
                    modifier = Modifier.weight(1f),
                )
            }

            // Actionable hardware/permission cards
            when {
                !telemetry.hasLocationPermission -> {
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
                            text = "Path Meter connects directly to Android LocationManager (GPS_PROVIDER) offline with zero cloud services.",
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
                }

                !telemetry.isGpsProviderEnabled -> {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = tokens.danger.copy(alpha = 0.5f),
                        containerColor = tokens.dangerContainer.copy(alpha = 0.35f),
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOff,
                                contentDescription = null,
                                tint = tokens.danger,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.speed_gps_disabled),
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.danger,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.speed_gps_disabled_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.danger,
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("open_location_settings_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.action_enable_gps),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                telemetry.connectionState == GpsConnectionState.STALE ||
                    telemetry.connectionState == GpsConnectionState.SIGNAL_LOST -> {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = tokens.warning.copy(alpha = 0.5f),
                        containerColor = tokens.warningContainer.copy(alpha = 0.25f),
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = tokens.warning,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(18.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (telemetry.connectionState == GpsConnectionState.SIGNAL_LOST) {
                                        stringResource(R.string.speed_signal_lost)
                                    } else {
                                        stringResource(R.string.speed_stale_signal)
                                    },
                                    style = TelemetryTextStyles.MicroLabel,
                                    color = tokens.warning,
                                )
                                Text(
                                    text = stringResource(R.string.speed_stale_warning_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
