package com.tarif.pathmeter.feature.secondary

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.tarif.pathmeter.core.model.GpsTelemetrySnapshot
import com.tarif.pathmeter.core.permission.PermissionRequirements
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens
import com.tarif.pathmeter.core.theme.TelemetryTextStyles
import com.tarif.pathmeter.core.ui.components.GlassCard
import com.tarif.pathmeter.core.ui.components.MetricTile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GpsInfoScreen(
    telemetry: GpsTelemetrySnapshot,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val tokens = PathMeterThemeTokens.colors

    val hasFine = PermissionRequirements.hasFineLocation(context)
    val hasCoarse = PermissionRequirements.hasCoarseLocation(context)
    val hasNotif = PermissionRequirements.hasNotificationPermission(context)
    val providerEnabled = PermissionRequirements.isGpsProviderEnabled(context)

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { onRefresh() }

    val formattedLastFix = telemetry.lastValidFixTimestampMs?.let { ts ->
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ts))
        val age = telemetry.lastFixAgeSeconds
        if (age != null) "$time (${age}s ago)" else time
    } ?: stringResource(R.string.value_unavailable)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .widthIn(max = 640.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("gps_info_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = colors.onBackground,
                    )
                }
                Text(
                    text = stringResource(R.string.gps_screen_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.onBackground,
                )
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("gps_info_refresh_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh GPS diagnostics",
                    tint = colors.primary,
                )
            }
        }

        // Distinct accuracy disclaimer
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = colors.primary.copy(alpha = 0.35f),
            containerColor = colors.primaryContainer.copy(alpha = 0.25f),
            contentPadding = PaddingValues(14.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp),
                )
                Text(
                    text = stringResource(R.string.gps_accuracy_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurface,
                )
            }
        }

        // Separate Accuracy Cards (Horizontal vs Speed)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MetricTile(
                label = "HORIZ. ACCURACY",
                value = telemetry.horizontalAccuracyMeters?.let { String.format(Locale.US, "±%.1f", it) } ?: "--",
                unitLabel = "m",
                subtitle = "Position radius",
                icon = Icons.Rounded.MyLocation,
                accentColor = colors.primary,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = "SPEED ACCURACY",
                value = telemetry.speedAccuracyMs?.let { String.format(Locale.US, "±%.2f", it) } ?: "--",
                unitLabel = "m/s",
                subtitle = "Velocity error",
                icon = Icons.Rounded.GpsFixed,
                accentColor = tokens.good,
                modifier = Modifier.weight(1f),
            )
        }

        // Live Detailed Diagnostics Card
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(
                text = stringResource(R.string.gps_status_header),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground,
            )
            Spacer(modifier = Modifier.height(10.dp))
            DiagnosticRow(
                icon = Icons.Rounded.GpsFixed,
                title = "Connection State",
                value = telemetry.connectionState.name.replace('_', ' '),
            )
            HorizontalDivider(color = tokens.hairline, modifier = Modifier.padding(vertical = 10.dp))
            DiagnosticRow(
                icon = Icons.Rounded.SatelliteAlt,
                title = stringResource(R.string.gps_satellites_title),
                value = if (telemetry.satellitesUsed != null && telemetry.satellitesInView != null) {
                    "${telemetry.satellitesUsed} / ${telemetry.satellitesInView}"
                } else {
                    "-- / --"
                },
            )
            HorizontalDivider(color = tokens.hairline, modifier = Modifier.padding(vertical = 10.dp))
            DiagnosticRow(
                icon = Icons.Rounded.SignalCellularAlt,
                title = "Mean C/N₀ Signal",
                value = telemetry.meanCn0DbHz?.let { String.format(Locale.US, "%.1f dB-Hz", it) } ?: "--",
            )
            HorizontalDivider(color = tokens.hairline, modifier = Modifier.padding(vertical = 10.dp))
            DiagnosticRow(
                icon = Icons.Rounded.Schedule,
                title = stringResource(R.string.gps_last_fix_title),
                value = formattedLastFix,
            )
            HorizontalDivider(color = tokens.hairline, modifier = Modifier.padding(vertical = 10.dp))
            DiagnosticRow(
                icon = Icons.Rounded.Terrain,
                title = "Altitude (WGS84)",
                value = telemetry.altitudeMeters?.let { String.format(Locale.US, "%.1f m", it) } ?: "--",
            )
            HorizontalDivider(color = tokens.hairline, modifier = Modifier.padding(vertical = 10.dp))
            DiagnosticRow(
                icon = Icons.Rounded.Explore,
                title = "Bearing",
                value = telemetry.bearingDegrees?.let { String.format(Locale.US, "%.0f°", it) } ?: "--",
            )
            HorizontalDivider(color = tokens.hairline, modifier = Modifier.padding(vertical = 10.dp))
            DiagnosticRow(
                icon = Icons.Rounded.Sync,
                title = stringResource(R.string.gps_signal_quality_title),
                value = telemetry.signalQuality.name,
            )
            HorizontalDivider(color = tokens.hairline, modifier = Modifier.padding(vertical = 10.dp))
            DiagnosticRow(
                icon = Icons.Rounded.Sync,
                title = stringResource(R.string.gps_reconnection_title),
                value = when {
                    telemetry.isListening && telemetry.reconnectionAttempts > 0 ->
                        "Retrying (${telemetry.reconnectionAttempts})"
                    telemetry.isListening -> "Active"
                    else -> "Standby"
                },
            )
        }

        // Real runtime device capabilities & permissions
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(
                text = stringResource(R.string.gps_permissions_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground,
            )
            Spacer(modifier = Modifier.height(10.dp))
            PermissionStatusRow("ACCESS_FINE_LOCATION", hasFine)
            Spacer(modifier = Modifier.height(8.dp))
            PermissionStatusRow("ACCESS_COARSE_LOCATION", hasCoarse)
            Spacer(modifier = Modifier.height(8.dp))
            PermissionStatusRow("POST_NOTIFICATIONS", hasNotif)
            Spacer(modifier = Modifier.height(8.dp))
            PermissionStatusRow("GPS_PROVIDER Enabled", providerEnabled)

            if (!hasFine && hasCoarse) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.speed_precise_location_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.warning,
                )
            }

            if (!hasFine || !hasCoarse) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = {
                        permissionLauncher.launch(PermissionRequirements.foregroundLocationPermissions)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = Color.Black,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("gps_info_grant_permission_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_grant_location),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            if (!providerEnabled) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("gps_info_open_settings_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_enable_gps),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(
    icon: ImageVector,
    title: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = value,
            style = TelemetryTextStyles.MetricValueSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun PermissionStatusRow(label: String, granted: Boolean) {
    val tokens = PathMeterThemeTokens.colors
    val tint = if (granted) tokens.good else tokens.warning
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = if (granted) "YES" else "NO",
                style = TelemetryTextStyles.MicroLabel,
                color = tint,
            )
        }
    }
}
