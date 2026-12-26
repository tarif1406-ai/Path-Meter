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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens
import com.tarif.pathmeter.core.ui.components.EmptyStateCard
import com.tarif.pathmeter.core.ui.components.GlassCard
import com.tarif.pathmeter.core.ui.components.MetricTile

@Composable
fun StatisticsScreen(
    uiState: StatisticsUiState,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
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

        EmptyStateCard(
            icon = Icons.Rounded.BarChart,
            badgeLabel = "PHASE 5 · ROOM ANALYTICS",
            title = stringResource(R.string.stats_empty_title),
            body = stringResource(R.string.stats_empty_body),
        )

        // All 8 required trip statistic slots (strictly honest placeholders -- zero fake data)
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
                value = "--:--",
                icon = Icons.Rounded.Timer,
                modifier = Modifier.weight(1f),
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                label = stringResource(R.string.stats_moving_time_label).uppercase(),
                value = "--:--",
                accentColor = PathMeterThemeTokens.colors.good,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = stringResource(R.string.stats_stopped_time_label).uppercase(),
                value = "--:--",
                accentColor = PathMeterThemeTokens.colors.warning,
                modifier = Modifier.weight(1f),
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                label = stringResource(R.string.stats_elevation_gain_label).uppercase(),
                value = "--",
                unitLabel = "m",
                icon = Icons.Rounded.Terrain,
                accentColor = PathMeterThemeTokens.colors.good,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = stringResource(R.string.stats_elevation_loss_label).uppercase(),
                value = "--",
                unitLabel = "m",
                icon = Icons.Rounded.Terrain,
                accentColor = PathMeterThemeTokens.colors.warning,
                modifier = Modifier.weight(1f),
            )
        }

        EmptyChartFrame(
            title = stringResource(R.string.stats_speed_chart_title),
            axisHint = "Speed (${stringResource(unit.labelRes)}) vs Time — connects in Phase 5",
        )

        EmptyChartFrame(
            title = stringResource(R.string.stats_elevation_chart_title),
            axisHint = "Altitude (m) vs Distance — connects in Phase 5",
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun EmptyChartFrame(
    title: String,
    axisHint: String,
) {
    val colors = MaterialTheme.colorScheme
    val gridColor = PathMeterThemeTokens.colors.hairline
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.onBackground,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp),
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
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = axisHint,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}
