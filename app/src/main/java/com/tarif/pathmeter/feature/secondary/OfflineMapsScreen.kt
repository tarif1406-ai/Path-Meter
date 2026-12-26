package com.tarif.pathmeter.feature.secondary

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens
import com.tarif.pathmeter.core.theme.TelemetryTextStyles
import com.tarif.pathmeter.core.ui.components.EmptyStateCard
import com.tarif.pathmeter.core.ui.components.GlassCard
import com.tarif.pathmeter.core.ui.components.MetricTile

@Composable
fun OfflineMapsScreen(
    uiState: OfflineMapsUiState,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tokens = PathMeterThemeTokens.colors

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
            text = stringResource(R.string.maps_screen_title),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.onBackground,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MetricTile(
                label = "MAP STORAGE",
                value = "${uiState.totalBytesUsed / (1024 * 1024)}",
                unitLabel = "MB",
                subtitle = "${uiState.packs.size} region packs",
                icon = Icons.Rounded.Storage,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = "ROUTE CANVAS",
                value = "READY",
                subtitle = "0 KB · No tiles",
                icon = Icons.Rounded.CheckCircle,
                accentColor = tokens.good,
                modifier = Modifier.weight(1f),
            )
        }

        EmptyStateCard(
            icon = Icons.Rounded.Map,
            badgeLabel = "PHASE 6 · MAPLIBRE NATIVE",
            title = stringResource(R.string.maps_empty_title),
            body = stringResource(R.string.maps_empty_body),
        )

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = colors.primary.copy(alpha = 0.3f),
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Policy,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.maps_attribution_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onBackground,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.maps_attribution_body),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "GPS engine remains 100% decoupled from map rendering.",
                style = TelemetryTextStyles.MicroLabel,
                color = tokens.good,
            )
        }
    }
}
