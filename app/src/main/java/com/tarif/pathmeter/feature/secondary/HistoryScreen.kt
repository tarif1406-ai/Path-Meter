package com.tarif.pathmeter.feature.secondary

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.tarif.pathmeter.core.model.HistoryDateFilter
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.model.TripSummary
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens
import com.tarif.pathmeter.core.theme.TelemetryTextStyles
import com.tarif.pathmeter.core.tracking.GeoMath
import com.tarif.pathmeter.core.ui.components.EmptyStateCard
import com.tarif.pathmeter.core.ui.components.GlassCard
import com.tarif.pathmeter.core.ui.components.MetricTile
import com.tarif.pathmeter.core.ui.components.MovementModeSelector
import com.tarif.pathmeter.core.ui.components.OfflineRouteCanvas
import com.tarif.pathmeter.core.ui.components.accentColor
import com.tarif.pathmeter.core.ui.components.iconVector
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    uiState: HistoryUiState,
    onSelectDateFilter: (HistoryDateFilter) -> Unit,
    onSelectModeFilter: (MovementMode?) -> Unit,
    onSelectTrip: (TripSummary) -> Unit,
    onDismissTripDetail: () -> Unit,
    onRenameTrip: (Long, String) -> Unit,
    onDeleteTrip: (Long) -> Unit,
    onBuildGpxForSelected: () -> Pair<String, String>?,
    onExportNotice: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val tokens = PathMeterThemeTokens.colors
    val unit = uiState.settings.speedUnit

    var pendingGpxXml by remember { mutableStateOf<String?>(null) }
    val exportSuccessMsg = stringResource(R.string.history_gpx_export_success)
    val exportFailedMsg = stringResource(R.string.history_gpx_export_failed)

    val createGpxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/gpx+xml"),
    ) { uri ->
        val xml = pendingGpxXml
        pendingGpxXml = null
        if (uri == null || xml == null) return@rememberLauncherForActivityResult
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(xml.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Null output stream")
            true
        }.getOrDefault(false)
        onExportNotice(if (ok) exportSuccessMsg else exportFailedMsg)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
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

        if (uiState.trips.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.History,
                badgeLabel = "LOCAL ROOM DATABASE",
                title = stringResource(R.string.history_empty_title),
                body = stringResource(R.string.history_empty_body),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                items(uiState.trips, key = { it.id }) { trip ->
                    val modeAccent = trip.mode.accentColor()
                    val dateStr = remember(trip.startTimeMs) {
                        SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.US).format(Date(trip.startTimeMs))
                    }
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectTrip(trip) }
                            .testTag("trip_card_${trip.id}"),
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(modeAccent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = trip.mode.iconVector(),
                                    contentDescription = null,
                                    tint = modeAccent,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = trip.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.onBackground,
                                    maxLines = 1,
                                )
                                Text(
                                    text = dateStr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${unit.formatDistance(trip.totalDistanceMeters)} ${unit.distanceUnitLabel}",
                                    style = TelemetryTextStyles.MetricValueSmall,
                                    color = modeAccent,
                                )
                                Text(
                                    text = GeoMath.formatDuration(trip.totalDurationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Interactive Trip Detail Replay + Rename / Export GPX / Delete Dialog
    val selected = uiState.selectedTrip
    if (selected != null) {
        var showRenameDialog by remember(selected.id) { mutableStateOf(false) }
        var showDeleteConfirm by remember(selected.id) { mutableStateOf(false) }

        Dialog(
            onDismissRequest = onDismissTripDetail,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surfaceContainerLow,
                border = BorderStroke(1.dp, tokens.glassBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .widthIn(max = 600.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selected.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.onBackground,
                                maxLines = 1,
                            )
                            Text(
                                text = "${selected.pointCount} GPS points",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = onDismissTripDetail) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = colors.onBackground,
                            )
                        }
                    }

                    // Offline route replay canvas
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceContainerLowest,
                        border = BorderStroke(1.dp, tokens.hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                    ) {
                        OfflineRouteCanvas(
                            track = uiState.selectedTripTrackSnapshot(),
                            bearingDegrees = null,
                            modeAccent = selected.mode.accentColor(),
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile(
                            label = stringResource(R.string.track_distance_label),
                            value = unit.formatDistance(selected.totalDistanceMeters),
                            unitLabel = unit.distanceUnitLabel,
                            accentColor = colors.primary,
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = stringResource(R.string.speed_avg_label),
                            value = unit.formatSpeed(selected.avgSpeedMs),
                            unitLabel = stringResource(unit.labelRes),
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = stringResource(R.string.speed_max_label),
                            value = unit.formatSpeed(selected.maxSpeedMs),
                            unitLabel = stringResource(unit.labelRes),
                            accentColor = selected.mode.accentColor(),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showRenameDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("trip_rename_button"),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.history_action_rename), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showDeleteConfirm = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, tokens.danger.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.danger),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("trip_delete_button"),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.history_action_delete), maxLines = 1)
                        }
                    }

                    Button(
                        onClick = {
                            val pair = onBuildGpxForSelected() ?: return@Button
                            pendingGpxXml = pair.second
                            createGpxLauncher.launch(pair.first)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("trip_export_gpx_button"),
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.history_action_export_gpx))
                    }
                }
            }
        }

        if (showRenameDialog) {
            var draft by remember(selected.title) { mutableStateOf(selected.title) }
            AlertDialog(
                onDismissRequest = { showRenameDialog = false },
                title = { Text(stringResource(R.string.history_action_rename)) },
                text = {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onRenameTrip(selected.id, draft)
                            showRenameDialog = false
                        },
                    ) {
                        Text(stringResource(R.string.history_action_save))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRenameDialog = false }) {
                        Text(stringResource(R.string.history_action_cancel))
                    }
                },
            )
        }

        if (showDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                title = { Text(stringResource(R.string.history_delete_confirm_title)) },
                text = { Text(stringResource(R.string.history_delete_confirm_body)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onDeleteTrip(selected.id)
                            showDeleteConfirm = false
                        },
                    ) {
                        Text(stringResource(R.string.history_action_delete), color = tokens.danger)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) {
                        Text(stringResource(R.string.history_action_cancel))
                    }
                },
            )
        }
    }
}
