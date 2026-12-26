package com.tarif.pathmeter.feature.track

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.tarif.pathmeter.core.model.MapLayerMode
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens
import com.tarif.pathmeter.core.theme.TelemetryTextStyles
import com.tarif.pathmeter.core.ui.components.GlassCard
import com.tarif.pathmeter.core.ui.components.GpsStatusBadge
import com.tarif.pathmeter.core.ui.components.MetricTile
import com.tarif.pathmeter.core.ui.components.accentColor

@Composable
fun TrackScreen(
    uiState: TrackUiState,
    onSelectMapLayer: (MapLayerMode) -> Unit,
    onOpenGpsInfo: () -> Unit,
    onControlNotice: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tokens = PathMeterThemeTokens.colors
    val unit = uiState.settings.speedUnit
    val modeAccent = uiState.activeMode.accentColor()

    var canvasScale by remember { mutableFloatStateOf(1f) }
    var canvasOffset by remember { mutableStateOf(Offset.Zero) }
    val phase3Message = stringResource(R.string.label_phase_3_pending)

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
                state = uiState.telemetry.connectionState,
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
            border = BorderStroke(1.dp, tokens.glassBorder),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .semantics { contentDescription = canvasCd },
        ) {
            if (uiState.mapLayerMode == MapLayerMode.OFFLINE_CANVAS) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                canvasScale = (canvasScale * zoom).coerceIn(0.6f, 4.0f)
                                canvasOffset = Offset(
                                    x = (canvasOffset.x + pan.x).coerceIn(-600f, 600f),
                                    y = (canvasOffset.y + pan.y).coerceIn(-600f, 600f),
                                )
                            }
                        },
                ) {
                    val majorGrid = colors.primary.copy(alpha = 0.14f)
                    val minorGrid = colors.onSurfaceVariant.copy(alpha = 0.08f)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val step = 36.dp.toPx() * canvasScale
                        val startX = ((size.width / 2f + canvasOffset.x) % step)
                        val startY = ((size.height / 2f + canvasOffset.y) % step)

                        var x = startX - step
                        while (x <= size.width + step) {
                            drawLine(minorGrid, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                            x += step
                        }
                        var y = startY - step
                        while (y <= size.height + step) {
                            drawLine(minorGrid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                            y += step
                        }

                        // Origin crosshairs
                        val ox = size.width / 2f + canvasOffset.x
                        val oy = size.height / 2f + canvasOffset.y
                        drawLine(majorGrid, Offset(ox, 0f), Offset(ox, size.height), strokeWidth = 1.5.dp.toPx())
                        drawLine(majorGrid, Offset(0f, oy), Offset(size.width, oy), strokeWidth = 1.5.dp.toPx())
                        drawCircle(
                            color = modeAccent.copy(alpha = 0.25f),
                            radius = 18.dp.toPx(),
                            center = Offset(ox, oy),
                        )
                        drawCircle(
                            color = modeAccent,
                            radius = 5.dp.toPx(),
                            center = Offset(ox, oy),
                        )
                    }

                    // Top-left zoom readout pill
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = tokens.glassSurface,
                        border = BorderStroke(1.dp, tokens.glassBorder),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp),
                    ) {
                        Text(
                            text = "OFFLINE GRID · %.1fx".format(canvasScale),
                            style = TelemetryTextStyles.MicroLabel,
                            color = colors.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }

                    // Reset pan/zoom button
                    Surface(
                        shape = CircleShape,
                        color = tokens.glassSurface,
                        border = BorderStroke(1.dp, tokens.glassBorder),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp),
                    ) {
                        IconButton(
                            onClick = {
                                canvasScale = 1f
                                canvasOffset = Offset.Zero
                            },
                            modifier = Modifier.testTag("reset_canvas_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = stringResource(R.string.cd_reset_view),
                                tint = colors.onBackground,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    // Honest bottom overlay card inside canvas
                    GlassCard(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(12.dp),
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timeline,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.track_canvas_empty_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.onBackground,
                                )
                                Text(
                                    text = stringResource(R.string.track_canvas_empty_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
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

        // Compact live telemetry readout strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricTile(
                label = stringResource(R.string.track_distance_label),
                value = unit.formatDistance(uiState.recordedDistanceMeters),
                unitLabel = unit.distanceUnitLabel,
                accentColor = colors.primary,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = stringResource(R.string.track_speed_label),
                value = unit.formatSpeed(uiState.telemetry.currentSpeedMs),
                unitLabel = stringResource(unit.labelRes),
                accentColor = modeAccent,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = stringResource(R.string.track_elapsed_label),
                value = "--:--",
                accentColor = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }

        // Recording controls bar (START / PAUSE / STOP)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { onControlNotice(phase3Message) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.good,
                    contentColor = Color.Black,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.4f)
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
            OutlinedButton(
                onClick = { onControlNotice(phase3Message) },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, tokens.warning.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.warning),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .testTag("track_pause_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Pause,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.track_btn_pause),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            OutlinedButton(
                onClick = { onControlNotice(phase3Message) },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, tokens.danger.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.danger),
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
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.track_btn_stop),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
