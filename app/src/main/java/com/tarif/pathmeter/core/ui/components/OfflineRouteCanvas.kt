package com.tarif.pathmeter.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.tarif.pathmeter.core.model.RecordingState
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens
import com.tarif.pathmeter.core.theme.TelemetryTextStyles
import com.tarif.pathmeter.core.tracking.GeoMath
import com.tarif.pathmeter.core.tracking.LiveTrackSnapshot
import java.util.Locale
import kotlin.math.max

/**
 * Fully offline coordinate grid & live polyline canvas rendered using local tangent projection.
 * Supports pinch-to-zoom, pan gestures, auto-fit camera, start/finish markers, and live heading.
 */
@Composable
fun OfflineRouteCanvas(
    track: LiveTrackSnapshot,
    bearingDegrees: Float?,
    modeAccent: Color,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tokens = PathMeterThemeTokens.colors

    var autoFit by remember { mutableStateOf(true) }
    var manualZoom by remember { mutableFloatStateOf(1f) }
    var manualPan by remember { mutableStateOf(Offset.Zero) }

    val origin = remember(track.points.firstOrNull(), track.currentLatitude, track.currentLongitude) {
        val first = track.points.firstOrNull()?.routePoint
        when {
            first != null -> first.latitude to first.longitude
            track.currentLatitude != null && track.currentLongitude != null ->
                track.currentLatitude to track.currentLongitude
            else -> null
        }
    }

    val projectedPoints = remember(track.points, origin) {
        if (origin == null || track.points.isEmpty()) {
            emptyList()
        } else {
            track.points.map { tp ->
                val (east, north) = GeoMath.projectToMeters(
                    originLat = origin.first,
                    originLon = origin.second,
                    lat = tp.routePoint.latitude,
                    lon = tp.routePoint.longitude,
                )
                Triple(east.toFloat(), north.toFloat(), tp.startsNewSegment)
            }
        }
    }

    val projectedCurrent = remember(track.currentLatitude, track.currentLongitude, origin) {
        if (origin != null && track.currentLatitude != null && track.currentLongitude != null) {
            val (east, north) = GeoMath.projectToMeters(
                originLat = origin.first,
                originLon = origin.second,
                lat = track.currentLatitude,
                lon = track.currentLongitude,
            )
            east.toFloat() to north.toFloat()
        } else {
            null
        }
    }

    val majorGridColor = colors.primary.copy(alpha = 0.14f)
    val minorGridColor = colors.onSurfaceVariant.copy(alpha = 0.08f)
    val startColor = tokens.good
    val stopColor = tokens.danger
    val scaleLabelColor = colors.onSurfaceVariant

    // Keep track of displayed scale bar in meters
    var scaleBarMeters by remember { mutableFloatStateOf(50f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    autoFit = false
                    manualZoom = (manualZoom * zoom).coerceIn(0.25f, 8.0f)
                    manualPan = Offset(
                        x = (manualPan.x + pan.x).coerceIn(-2_000f, 2_000f),
                        y = (manualPan.y + pan.y).coerceIn(-2_000f, 2_000f),
                    )
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val center = Offset(w / 2f, h / 2f)

            // Compute auto-fit bounding box in meters (East = +X, North = +Y).
            var minX = 0f
            var maxX = 0f
            var minY = 0f
            var maxY = 0f
            var hasBounds = false

            projectedPoints.forEach { (e, n, _) ->
                if (!hasBounds) {
                    minX = e; maxX = e; minY = n; maxY = n; hasBounds = true
                } else {
                    if (e < minX) minX = e
                    if (e > maxX) maxX = e
                    if (n < minY) minY = n
                    if (n > maxY) maxY = n
                }
            }
            if (projectedCurrent != null) {
                val (ce, cn) = projectedCurrent
                if (!hasBounds) {
                    minX = ce; maxX = ce; minY = cn; maxY = cn; hasBounds = true
                } else {
                    if (ce < minX) minX = ce
                    if (ce > maxX) maxX = ce
                    if (cn < minY) minY = cn
                    if (cn > maxY) maxY = cn
                }
            }

            val spanMeters = max(max(maxX - minX, maxY - minY), 80f)
            val fitPxPerMeter = (minOf(w, h) * 0.70f) / spanMeters
            val pxPerMeter = if (autoFit) {
                fitPxPerMeter.coerceIn(0.05f, 6.0f)
            } else {
                (fitPxPerMeter * manualZoom).coerceIn(0.02f, 20.0f)
            }

            val focusEast = if (autoFit && hasBounds) (minX + maxX) * 0.5f else (minX + maxX) * 0.5f
            val focusNorth = if (autoFit && hasBounds) (minY + maxY) * 0.5f else (minY + maxY) * 0.5f
            val panOffset = if (autoFit) Offset.Zero else manualPan

            fun toScreen(east: Float, north: Float): Offset = Offset(
                x = center.x + (east - focusEast) * pxPerMeter + panOffset.x,
                y = center.y - (north - focusNorth) * pxPerMeter + panOffset.y,
            )

            // Dynamic grid spacing corresponding to clean round meter distances
            val targetGridPx = 56.dp.toPx()
            val rawGridMeters = targetGridPx / pxPerMeter
            val niceMeters = niceRoundMeters(rawGridMeters)
            scaleBarMeters = niceMeters
            val gridStepPx = (niceMeters * pxPerMeter).coerceAtLeast(24.dp.toPx())

            val originScreen = toScreen(0f, 0f)
            val startX = ((originScreen.x % gridStepPx) + gridStepPx) % gridStepPx
            val startY = ((originScreen.y % gridStepPx) + gridStepPx) % gridStepPx

            var gx = startX - gridStepPx
            while (gx <= w + gridStepPx) {
                drawLine(minorGridColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                gx += gridStepPx
            }
            var gy = startY - gridStepPx
            while (gy <= h + gridStepPx) {
                drawLine(minorGridColor, Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                gy += gridStepPx
            }

            // Origin crosshairs
            drawLine(majorGridColor, Offset(originScreen.x, 0f), Offset(originScreen.x, h), strokeWidth = 1.2.dp.toPx())
            drawLine(majorGridColor, Offset(0f, originScreen.y), Offset(w, originScreen.y), strokeWidth = 1.2.dp.toPx())

            // Draw recorded route polyline (respecting pause/resume segment breaks)
            if (projectedPoints.size >= 2) {
                val routePath = Path()
                projectedPoints.forEachIndexed { index, (e, n, startsNew) ->
                    val pt = toScreen(e, n)
                    if (index == 0 || startsNew) {
                        routePath.moveTo(pt.x, pt.y)
                    } else {
                        routePath.lineTo(pt.x, pt.y)
                    }
                }
                // Soft glowing outer halo
                drawPath(
                    path = routePath,
                    color = modeAccent.copy(alpha = 0.28f),
                    style = Stroke(
                        width = 10.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
                // Crisp primary polyline core
                drawPath(
                    path = routePath,
                    color = modeAccent,
                    style = Stroke(
                        width = 3.8.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }

            // Start marker
            if (projectedPoints.isNotEmpty()) {
                val first = toScreen(projectedPoints.first().first, projectedPoints.first().second)
                drawCircle(color = startColor.copy(alpha = 0.28f), radius = 12.dp.toPx(), center = first)
                drawCircle(color = startColor, radius = 6.dp.toPx(), center = first)
                drawCircle(color = Color.Black, radius = 2.2.dp.toPx(), center = first)
            }

            // Finish marker when paused or stopped with recorded points
            if (projectedPoints.size >= 2 && track.recordingState != RecordingState.RECORDING) {
                val last = toScreen(projectedPoints.last().first, projectedPoints.last().second)
                drawCircle(color = stopColor.copy(alpha = 0.28f), radius = 12.dp.toPx(), center = last)
                drawCircle(color = stopColor, radius = 6.dp.toPx(), center = last)
                drawCircle(color = Color.White, radius = 2.2.dp.toPx(), center = last)
            }

            // Live current GPS position marker (+ optional heading chevron)
            if (projectedCurrent != null) {
                val cur = toScreen(projectedCurrent.first, projectedCurrent.second)
                drawCircle(color = colors.primary.copy(alpha = 0.24f), radius = 18.dp.toPx(), center = cur)
                if (bearingDegrees != null && bearingDegrees.isFinite()) {
                    rotate(degrees = bearingDegrees, pivot = cur) {
                        val arrow = Path().apply {
                            moveTo(cur.x, cur.y - 13.dp.toPx())
                            lineTo(cur.x - 6.dp.toPx(), cur.y + 4.dp.toPx())
                            lineTo(cur.x, cur.y)
                            lineTo(cur.x + 6.dp.toPx(), cur.y + 4.dp.toPx())
                            close()
                        }
                        drawPath(arrow, color = Color.White)
                    }
                }
                drawCircle(color = Color.White, radius = 6.5.dp.toPx(), center = cur)
                drawCircle(color = modeAccent, radius = 4.dp.toPx(), center = cur)
            } else if (projectedPoints.isEmpty()) {
                // Idle standby center beacon when no GPS fix has arrived yet
                drawCircle(color = modeAccent.copy(alpha = 0.22f), radius = 18.dp.toPx(), center = originScreen)
                drawCircle(color = modeAccent, radius = 5.dp.toPx(), center = originScreen)
            }

            // Bottom-left scale bar line
            val barY = h - 18.dp.toPx()
            val barStartX = 16.dp.toPx()
            val barLen = (niceMeters * pxPerMeter).coerceIn(32.dp.toPx(), 110.dp.toPx())
            drawLine(scaleLabelColor, Offset(barStartX, barY), Offset(barStartX + barLen, barY), strokeWidth = 2.dp.toPx())
            drawLine(scaleLabelColor, Offset(barStartX, barY - 4.dp.toPx()), Offset(barStartX, barY + 4.dp.toPx()), strokeWidth = 1.5.dp.toPx())
            drawLine(scaleLabelColor, Offset(barStartX + barLen, barY - 4.dp.toPx()), Offset(barStartX + barLen, barY + 4.dp.toPx()), strokeWidth = 1.5.dp.toPx())
        }

        // Top-left status badge (REC / PAUSED / OFFLINE GRID)
        val badgeText: String
        val badgeColor: Color
        when (track.recordingState) {
            RecordingState.RECORDING -> {
                badgeText = stringResource(R.string.track_status_recording)
                badgeColor = tokens.danger
            }
            RecordingState.PAUSED -> {
                badgeText = stringResource(R.string.track_status_paused)
                badgeColor = tokens.warning
            }
            RecordingState.IDLE -> {
                badgeText = if (track.hasCompletedSession) {
                    stringResource(R.string.track_status_stopped)
                } else {
                    "OFFLINE GRID"
                }
                badgeColor = colors.primary
            }
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = tokens.glassSurface,
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = badgeText,
                    style = TelemetryTextStyles.MicroLabel,
                    color = badgeColor,
                )
            }
        }

        // Top-right compass N + Re-center/Auto-Fit controls
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = tokens.glassSurface,
                border = BorderStroke(1.dp, tokens.glassBorder),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Navigation,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "N",
                        style = TelemetryTextStyles.MicroLabel,
                        color = colors.onBackground,
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = if (autoFit) colors.primaryContainer.copy(alpha = 0.85f) else tokens.glassSurface,
                border = BorderStroke(1.dp, if (autoFit) colors.primary else tokens.glassBorder),
            ) {
                IconButton(
                    onClick = {
                        autoFit = true
                        manualZoom = 1f
                        manualPan = Offset.Zero
                    },
                    modifier = Modifier.testTag("reset_canvas_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CenterFocusStrong,
                        contentDescription = stringResource(R.string.cd_reset_view),
                        tint = if (autoFit) colors.primary else colors.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Bottom-left scale readout label
        val scaleText = if (scaleBarMeters >= 1000f) {
            String.format(Locale.US, "%.1f km", scaleBarMeters / 1000f)
        } else {
            String.format(Locale.US, "%.0f m", scaleBarMeters)
        }
        Text(
            text = scaleText,
            style = TelemetryTextStyles.MicroLabel,
            color = colors.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = 26.dp),
        )

        // Show subtle hint card ONLY when there are no recorded points yet
        if (track.points.isEmpty()) {
            GlassCard(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 42.dp),
                contentPadding = PaddingValues(12.dp),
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
                            text = if (track.recordingState == RecordingState.RECORDING) {
                                stringResource(R.string.track_canvas_waiting_fix)
                            } else {
                                stringResource(R.string.track_canvas_empty_title)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.track_canvas_recording_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun niceRoundMeters(raw: Float): Float {
    val steps = floatArrayOf(10f, 20f, 50f, 100f, 200f, 500f, 1000f, 2000f, 5000f, 10000f)
    for (s in steps) {
        if (raw <= s) return s
    }
    return 10000f
}
