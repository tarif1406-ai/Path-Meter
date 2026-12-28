package com.tarif.pathmeter.feature.secondary

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.tarif.pathmeter.core.model.OfflineMapRegionPack
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens
import com.tarif.pathmeter.core.theme.TelemetryTextStyles
import com.tarif.pathmeter.core.ui.components.EmptyStateCard
import com.tarif.pathmeter.core.ui.components.GlassCard
import com.tarif.pathmeter.core.ui.components.MetricTile
import java.util.Locale

@Composable
fun OfflineMapsScreen(
    uiState: OfflineMapsUiState,
    onImportPack: (Uri, String, (Result<OfflineMapRegionPack>) -> Unit) -> Unit,
    onSelectPack: (String) -> Unit,
    onDeletePack: (String) -> Unit,
    onOpenTrackMap: () -> Unit,
    onNotice: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tokens = PathMeterThemeTokens.colors
    var pendingDeletePack by remember { mutableStateOf<OfflineMapRegionPack?>(null) }

    val importSuccessFmt = stringResource(R.string.maps_import_success)
    val importFailedMsg = stringResource(R.string.maps_import_failed)

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val hint = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
            onImportPack(uri, hint) { result ->
                result.onSuccess { pack ->
                    onNotice(String.format(Locale.US, importSuccessFmt, pack.name))
                }.onFailure { err ->
                    onNotice(err.message?.takeIf { it.isNotBlank() } ?: importFailedMsg)
                }
            }
        }
    }

    val (storageValue, storageUnit) = remember(uiState.totalBytesUsed) {
        formatStorageParts(uiState.totalBytesUsed)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.maps_screen_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.onBackground,
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = colors.primaryContainer,
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = stringResource(R.string.maps_engine_badge),
                        style = TelemetryTextStyles.MicroLabel,
                        color = colors.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        item(key = "metrics") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricTile(
                    label = stringResource(R.string.maps_metric_storage),
                    value = storageValue,
                    unitLabel = storageUnit,
                    subtitle = "${uiState.packs.size} region packs",
                    icon = Icons.Rounded.Storage,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = stringResource(R.string.maps_metric_canvas),
                    value = "READY",
                    subtitle = "0 KB · No tiles",
                    icon = Icons.Rounded.CheckCircle,
                    accentColor = tokens.good,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item(key = "import_cta") {
            Button(
                onClick = { importLauncher.launch(arrayOf("*/*")) },
                enabled = !uiState.isImporting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = Color.Black,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("maps_import_pack_button"),
            ) {
                if (uiState.isImporting) {
                    CircularProgressIndicator(
                        color = Color.Black,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.maps_importing),
                        style = MaterialTheme.typography.labelLarge,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.maps_action_import),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        if (uiState.packs.isEmpty()) {
            item(key = "empty") {
                EmptyStateCard(
                    icon = Icons.Rounded.Map,
                    badgeLabel = "MBTILES · PMTILES",
                    title = stringResource(R.string.maps_empty_title),
                    body = stringResource(R.string.maps_empty_body),
                )
            }
        } else {
            items(uiState.packs, key = { it.id }) { pack ->
                val isActive = pack.id == uiState.selectedPackId
                OfflineMapPackCard(
                    pack = pack,
                    isActive = isActive,
                    onSelect = { onSelectPack(pack.id) },
                    onOpenMap = {
                        onSelectPack(pack.id)
                        onOpenTrackMap()
                    },
                    onDelete = { pendingDeletePack = pack },
                )
            }
        }

        item(key = "attribution") {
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
                    text = stringResource(R.string.maps_decoupled_notice),
                    style = TelemetryTextStyles.MicroLabel,
                    color = tokens.good,
                )
            }
        }
    }

    pendingDeletePack?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeletePack = null },
            title = { Text(stringResource(R.string.maps_delete_confirm_title)) },
            text = {
                Text(stringResource(R.string.maps_delete_confirm_body, target.name))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePack(target.id)
                        pendingDeletePack = null
                    },
                    modifier = Modifier.testTag("maps_confirm_delete_button"),
                ) {
                    Text(
                        text = stringResource(R.string.history_action_delete),
                        color = tokens.danger,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePack = null }) {
                    Text(stringResource(R.string.history_action_cancel))
                }
            },
        )
    }
}

@Composable
private fun OfflineMapPackCard(
    pack: OfflineMapRegionPack,
    isActive: Boolean,
    onSelect: () -> Unit,
    onOpenMap: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tokens = PathMeterThemeTokens.colors
    val (sizeVal, sizeUnit) = formatStorageParts(pack.sizeBytes)

    Surface(
        onClick = onSelect,
        shape = MaterialTheme.shapes.large,
        color = if (isActive) colors.surfaceContainerHigh else colors.surfaceContainer,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) tokens.good.copy(alpha = 0.65f) else tokens.hairline,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("map_pack_card_${pack.id}"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(
                                color = if (isActive) tokens.good.copy(alpha = 0.16f) else colors.primaryContainer,
                                shape = RoundedCornerShape(10.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = null,
                            tint = if (isActive) tokens.good else colors.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pack.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = pack.format.badgeLabel,
                                style = TelemetryTextStyles.MicroLabel,
                                color = colors.primary,
                            )
                            Text(
                                text = "·",
                                style = TelemetryTextStyles.MicroLabel,
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                text = "$sizeVal $sizeUnit · Z${pack.minZoom}–${pack.maxZoom}",
                                style = TelemetryTextStyles.MicroLabel,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("map_pack_delete_${pack.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete_map_pack),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isActive) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = tokens.good.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, tokens.good.copy(alpha = 0.5f)),
                    ) {
                        Text(
                            text = stringResource(R.string.maps_active_badge),
                            style = TelemetryTextStyles.MicroLabel,
                            color = tokens.good,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onSelect,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, tokens.glassBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("map_pack_select_${pack.id}"),
                    ) {
                        Text(
                            text = stringResource(R.string.maps_action_use_pack),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                OutlinedButton(
                    onClick = onOpenMap,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("map_pack_open_${pack.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Map,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.maps_action_open_track),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

private fun formatStorageParts(bytes: Long): Pair<String, String> = when {
    bytes >= 1024L * 1024L * 1024L ->
        String.format(Locale.US, "%.2f", bytes / (1024.0 * 1024.0 * 1024.0)) to "GB"
    bytes >= 1024L * 1024L ->
        String.format(Locale.US, "%.1f", bytes / (1024.0 * 1024.0)) to "MB"
    bytes >= 1024L ->
        String.format(Locale.US, "%.0f", bytes / 1024.0) to "KB"
    else ->
        bytes.coerceAtLeast(0L).toString() to "B"
}
