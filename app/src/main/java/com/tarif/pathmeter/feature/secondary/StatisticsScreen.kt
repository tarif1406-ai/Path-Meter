package com.tarif.pathmeter.feature.secondary

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens
import com.tarif.pathmeter.core.tracking.GeoMath
import com.tarif.pathmeter.core.ui.components.EmptyStateCard
import com.tarif.pathmeter.core.ui.components.GlassCard
import com.tarif.pathmeter.core.ui.components.MetricTile
import java.util.Locale

@Composable
fun StatisticsScreen(
    uiState: StatisticsUiState,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tokens = PathMeterThemeTokens.colors
    val unit = uiState.settings.speedUnit

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.stats_screen_title),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.onBackground,
        )

        if (uiState.tripCount == 0) {
            EmptyStateCard(
                icon = Icons.Rounded.BarChart,
                badgeLabel = "OFFLINE ANALYTICS",
                title = stringResource(R.string.stats_empty_title),
                body = stringResource(R.string.stats_empty_body),
            )
        } else {
            Text(
                text = "${uiState.tripCount} saved ${if (uiState.tripCount == 1) "trip" else "trips"} on this device",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }

        // All 8 trip statistic cards powered by real Room aggregates
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                label = stringResource(R.string.stats_distance_label).uppercase(),
                value = unit.formatDistance(uiState.totalDistanceMeters),
                unitLabel = unit.distanceUnitLabel,
                icon = Icons.Rounded.Route,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = stringResource(R.string.stats_avg_speed_label).uppercase(),
                value = unit.formatSpeed(uiState.avgSpeedMs),
                unitLabel = stringResource(unit.labelRes),
                icon = Icons.Rounded.Speed,
                modifier = Modifier.weight(1f),
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                label = stringResource(R.string.stats_max_speed_label).uppercase(),
                value = unit.formatSpeed(uiState.maxSpeedMs),
                unitLabel = stringResource(unit.labelRes),
                icon = Icons.Rounded.TrendingUp,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = stringResource(R.string.stats_duration_label).uppercase(),
                value = uiState.totalDurationMs?.let { GeoMath.formatDuration(it) } ?: "--:--",
                icon = Icons.Rounded.Timer,
                modifier = Modifier.weight(1f),
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                label = stringResource(R.string.stats_moving_time_label).uppercase(),
                value = uiState.movingTimeMs?.let { GeoMath.formatDuration(it) } ?: "--:--",
                accentColor = tokens.good,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = stringResource(R.string.stats_stopped_time_label).uppercase(),
                value = uiState.stoppedTimeMs?.let { GeoMath.formatDuration(it) } ?: "--:--",
                accentColor = tokens.warning,
                modifier = Modifier.weight(1f),
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                label = stringResource(R.string.stats_elevation_gain_label).uppercase(),
                value = uiState.elevationGainMeters?.let { String.format(Locale.US, "+%.0f", it) } ?: "--",
                unitLabel = "m",
                icon = Icons.Rounded.Terrain,
                accentColor = tokens.good,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = stringResource(R.string.stats_elevation_loss_label).uppercase(),
                value = uiState.elevationLossMeters?.let { String.format(Locale.US, "-%.0f", it) } ?: "--",
                unitLabel = "m",
                icon = Icons.Rounded.Terrain,
                accentColor = tokens.warning,
                modifier = Modifier.weight(1f),
            )
        }

        // Real Speed Profile Chart for the latest saved trip
        val speedSeries = uiState.speedSeriesMs.map { unit.convertFromMs(it) }
        TelemetryLineChartCard(
            title = stringResource(R.string.stats_speed_chart_title),
            subtitle = uiState.latestTripTitle?.let { "Latest: $it" } ?: "Record a trip to populate speed curve",
            values = speedSeries,
            lineColor = colors.primary,
            unitLabel = stringResource(unit.labelRes),
        )

        // Real Elevation Profile Chart for the latest saved trip
        TelemetryLineChartCard(
            title = stringResource(R.string.stats_elevation_chart_title),
            subtitle = uiState.latestTripTitle?.let { "Latest: $it" } ?: "Record a trip to populate elevation curve",
            values = uiState.elevationSeriesM.map { it.toFloat() },
            lineColor = tokens.good,
            unitLabel = "m",
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun TelemetryLineChartCard(
    title: String,
    subtitle: String,
    values: List<Float>,
    lineColor: Color,
    unitLabel: String,
) {
    val colors = MaterialTheme.colorScheme
    val gridColor = PathMeterThemeTokens.colors.hairline
    val hasData = values.size >= 2
    val minVal = if (hasData) values.minOrNull() ?: 0f else 0f
    val maxVal = if (hasData) values.maxOrNull() ?: 0f else 0f

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground,
            )
            if (hasData) {
                Text(
                    text = String.format(Locale.US, "%.1f – %.1f %s", minVal, maxVal, unitLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = lineColor,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp),
        ) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            val rows = 3
            for (i in 0..rows) {
                val y = (size.height / rows) * i
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (i == rows) null else dash,
                )
            }

            if (hasData) {
                val range = (maxVal - minVal).coerceAtLeast(1f)
                val padY = 6.dp.toPx()
                val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
                val stepX = size.width / (values.size - 1).coerceAtLeast(1)

                val linePath = Path()
                val fillPath = Path()
                values.forEachIndexed { i, v ->
                    val x = i * stepX
                    val y = padY + usableH * (1f - ((v - minVal) / range).coerceIn(0f, 1f))
                    if (i == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, size.height)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(size.width, size.height)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                    ),
                )
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}
