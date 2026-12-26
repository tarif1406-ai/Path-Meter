package com.tarif.pathmeter.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens

@Composable
fun MovementModeSelector(
    selectedMode: MovementMode,
    onModeSelected: (MovementMode) -> Unit,
    modifier: Modifier = Modifier,
    includeAllChip: Boolean = false,
    allChipSelected: Boolean = false,
    onAllSelected: (() -> Unit)? = null,
    allLabel: String = "",
) {
    val scrollState = rememberScrollState()
    val colors = MaterialTheme.colorScheme
    val tokens = PathMeterThemeTokens.colors

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (includeAllChip && onAllSelected != null) {
            val bg by animateColorAsState(
                targetValue = if (allChipSelected) colors.primaryContainer else colors.surfaceContainer,
                label = "all_mode_bg",
            )
            val border by animateColorAsState(
                targetValue = if (allChipSelected) colors.primary else tokens.glassBorder,
                label = "all_mode_border",
            )
            Surface(
                onClick = onAllSelected,
                shape = RoundedCornerShape(14.dp),
                color = bg,
                border = BorderStroke(1.dp, border),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("mode_chip_all")
                    .semantics { selected = allChipSelected },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = allLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (allChipSelected) colors.primary else colors.onSurfaceVariant,
                    )
                }
            }
        }

        MovementMode.entries.forEach { mode ->
            val isSelected = !allChipSelected && mode == selectedMode
            val modeAccent = mode.accentColor()
            val bg by animateColorAsState(
                targetValue = if (isSelected) modeAccent.copy(alpha = 0.16f) else colors.surfaceContainer,
                label = "mode_bg_${mode.id}",
            )
            val border by animateColorAsState(
                targetValue = if (isSelected) modeAccent else tokens.glassBorder,
                label = "mode_border_${mode.id}",
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) modeAccent else colors.onSurfaceVariant,
                label = "mode_fg_${mode.id}",
            )
            Surface(
                onClick = { onModeSelected(mode) },
                shape = RoundedCornerShape(14.dp),
                color = bg,
                border = BorderStroke(1.dp, border),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("mode_chip_${mode.id}")
                    .semantics { selected = isSelected },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = mode.iconVector(),
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(mode.labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) colors.onBackground else colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
