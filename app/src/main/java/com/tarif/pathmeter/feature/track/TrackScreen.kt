package com.tarif.pathmeter.feature.track

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.tarif.pathmeter.core.model.MapLayerMode
import com.tarif.pathmeter.core.model.RecordingState
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens
import com.tarif.pathmeter.core.theme.TelemetryTextStyles
import com.tarif.pathmeter.core.tracking.GeoMath
import com.tarif.pathmeter.core.ui.components.GpsStatusBadge
import com.tarif.pathmeter.core.ui.components.MetricTile
import com.tarif.pathmeter.core.ui.components.OfflineRouteCanvas
import com.tarif.pathmeter.core.ui.components.accentColor

@Composable
fun TrackScreen(
    uiState: TrackUiState,
    onSelectMapLayer: (MapLayerMode) -> Unit,
    onOpenGpsInfo: () -> Unit,
    onStartTracking: () -> Unit,
    onPauseTracking: () -> Unit,
    onResumeTracking: () -> Unit,
    onStopTracking: () -> Unit,
    onClearTrack: () -> Unit,
    onControlNotice: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tokens = PathMeterThemeTokens.colors
    val unit = uiState.settings.speedUnit
    val modeAccent = uiState.activeMode.accentColor()
    val track = uiState.liveTrack
    val telemetry = uiState.telemetry
    val permWarning = stringResource(R.string.track_gps_permission_warning)
    val gpsOffWarning = stringResource(R.string.track_need_gps_warning)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.track_screen_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onBackground,
            )
            GpsStatusBadge(
                state = telemetry.connectionState,
                onClick = onOpenGpsInfo,
            )
        }

        // Dual map mode switcher
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surfaceContainer,
            border = BorderStroke(1.dp, tokens.hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MapLayerMode.entries.forEach { layer ->
                    val selected = uiState.mapLayerMode == layer
                    val labelRes = when (layer) {
                        MapLayerMode.OFFLINE_CANVAS -> R.string.track_map_offline_canvas
                        MapLayerMode.STREET_MAP -> R.string.track_map_street
                    }
                    Surface(
                        onClick = { onSelectMapLayer(layer) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) colors.primaryContainer else Color.Transparent,
                        border = if (selected) BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)) else null,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("map_layer_${layer.name.lowercase()}"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) colors.primary else colors.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Interactive dual map viewport
        val canvasCd = stringResource(R.string.cd_offline_canvas)
        Surface(
            shape = MaterialTheme.shapes.large,
            color = colors.surfaceContainerLowest,
            border = BorderStroke(
                width = 1.dp,
                color = when (track.recordingState) {
                    RecordingState.RECORDING -> tokens.danger.copy(alpha = 0.55f)
                    RecordingState.PAUSED -> tokens.warning.copy(alpha = 0.55f)
                    RecordingState.IDLE -> tokens.glassBorder
                },
            ),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .semantics { contentDescription = canvasCd },
        ) {
            if (uiState.mapLayerMode == MapLayerMode.OFFLINE_CANVAS) {
                OfflineRouteCanvas(
                    track = track,
                    bearingDegrees = telemetry.bearingDegrees,
                    modeAccent = modeAccent,
                )
            } else {
                // Street Map staged panel for Phase 6 MapLibre Native Android
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.surface)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(colors.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Layers,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.surfaceContainerHigh,
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f)),
                        ) {
                            Text(
                                text = "MAPLIBRE · PHASE 6",
                                style = TelemetryTextStyles.MicroLabel,
                                color = colors.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                        Text(
                            text = stringResource(R.string.track_street_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onBackground,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(R.string.track_street_empty_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        // Primary live telemetry strip (Distance / Speed / Elapsed)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricTile(
                label = stringResource(R.string.track_distance_label),
                value = unit.formatDistance(
                    if (track.recordingState == RecordingState.IDLE && !track.hasCompletedSession) null
                    else track.totalDistanceMeters,
                ),
                unitLabel = unit.distanceUnitLabel,
                accentColor = colors.primary,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = stringResource(R.string.track_speed_label),
                value = unit.formatSpeed(telemetry.currentSpeedMs),
                unitLabel = stringResource(unit.labelRes),
                accentColor = modeAccent,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = stringResource(R.string.track_elapsed_label),
                value = if (track.recordingState == RecordingState.IDLE && !track.hasCompletedSession) {
                    "--:--"
                } else {
                    GeoMath.formatDuration(track.elapsedTimeMs)
                },
                accentColor = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }

        // Secondary compact summary strip when recording or displaying a completed session
        if (track.recordingState != RecordingState.IDLE || track.hasCompletedSession) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceContainer,
                border = BorderStroke(1.dp, tokens.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompactStat(
                        label = stringResource(R.string.track_moving_label),
                        value = GeoMath.formatDuration(track.movingTimeMs),
                    )
                    CompactStat(
                        label = stringResource(R.string.track_avg_label),
                        value = "${unit.formatSpeed(track.avgSpeedMs)} ${stringResource(unit.labelRes)}",
                    )
                    CompactStat(
                        label = stringResource(R.string.track_points_label),
                        value = track.pointCount.toString(),
                    )
                }
            }
        }

        // State-aware recording controls bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (track.recordingState) {
                RecordingState.IDLE -> {
                    Button(
                        onClick = {
                            if (!telemetry.hasLocationPermission) {
                                onControlNotice(permWarning)
                            } else if (!telemetry.isGpsProviderEnabled) {
                                onControlNotice(gpsOffWarning)
                            } else {
                                onStartTracking()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.good,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.5f)
                            .heightIn(min = 52.dp)
                            .testTag("track_start_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.track_btn_start),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    if (track.hasCompletedSession) {
                        OutlinedButton(
                            onClick = onClearTrack,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, tokens.glassBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurfaceVariant),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .testTag("track_clear_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.track_btn_clear),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                RecordingState.RECORDING -> {
                    OutlinedButton(
                        onClick = onPauseTracking,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, tokens.warning.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.warning),
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 52.dp)
                            .testTag("track_pause_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.track_btn_pause),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Button(
                        onClick = onStopTracking,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.danger,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("track_stop_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.track_btn_stop),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                RecordingState.PAUSED -> {
                    Button(
                        onClick = onResumeTracking,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.good,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 52.dp)
                            .testTag("track_resume_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.track_btn_resume),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Button(
                        onClick = onStopTracking,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.danger,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("track_stop_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.track_btn_stop),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactStat(
    label: String,
    value: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = TelemetryTextStyles.MicroLabel,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = TelemetryTextStyles.MetricValueSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}
