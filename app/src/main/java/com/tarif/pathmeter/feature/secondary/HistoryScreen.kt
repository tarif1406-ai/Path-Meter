package com.tarif.pathmeter.feature.secondary

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.tarif.pathmeter.core.model.HistoryDateFilter
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens
import com.tarif.pathmeter.core.ui.components.EmptyStateCard
import com.tarif.pathmeter.core.ui.components.MovementModeSelector

@Composable
fun HistoryScreen(
    uiState: HistoryUiState,
    onSelectDateFilter: (HistoryDateFilter) -> Unit,
    onSelectModeFilter: (MovementMode?) -> Unit,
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
            text = stringResource(R.string.history_screen_title),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.onBackground,
        )

        // Date filter row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HistoryDateFilter.entries.forEach { filter ->
                val selected = filter == uiState.selectedDateFilter
                val labelRes = when (filter) {
                    HistoryDateFilter.ALL -> R.string.history_filter_all
                    HistoryDateFilter.TODAY -> R.string.history_filter_today
                    HistoryDateFilter.LAST_7_DAYS -> R.string.history_filter_week
                    HistoryDateFilter.LAST_30_DAYS -> R.string.history_filter_month
                }
                Surface(
                    onClick = { onSelectDateFilter(filter) },
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) colors.primaryContainer else colors.surfaceContainer,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selected) colors.primary else tokens.glassBorder,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("history_date_${filter.name.lowercase()}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Movement mode filter chips
        MovementModeSelector(
            selectedMode = uiState.selectedModeFilter ?: MovementMode.CAR,
            onModeSelected = { onSelectModeFilter(it) },
            includeAllChip = true,
            allChipSelected = uiState.selectedModeFilter == null,
            onAllSelected = { onSelectModeFilter(null) },
            allLabel = stringResource(R.string.history_filter_all),
        )

        EmptyStateCard(
            icon = Icons.Rounded.History,
            badgeLabel = "PHASE 5 · ROOM + GPX",
            title = stringResource(R.string.history_empty_title),
            body = stringResource(R.string.history_empty_body),
        )
    }
}
