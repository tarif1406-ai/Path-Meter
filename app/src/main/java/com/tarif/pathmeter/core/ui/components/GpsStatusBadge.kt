package com.tarif.pathmeter.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.tarif.pathmeter.core.model.GpsConnectionState
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens

@Composable
fun GpsStatusBadge(
    state: GpsConnectionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = PathMeterThemeTokens.colors
    val colors = MaterialTheme.colorScheme
    val cd = stringResource(R.string.cd_gps_info)

    val (label, tint, bgTint, icon) = when (state) {
        GpsConnectionState.LOCKED -> Quad("GPS LOCK", tokens.good, tokens.goodContainer, Icons.Rounded.GpsFixed)
        GpsConnectionState.SIGNAL_WEAK -> Quad("WEAK FIX", tokens.warning, tokens.warningContainer, Icons.Rounded.GpsNotFixed)
        GpsConnectionState.SEARCHING -> Quad("SEARCHING", colors.primary, colors.primaryContainer, Icons.Rounded.GpsNotFixed)
        GpsConnectionState.STALE -> Quad("STALE FIX", tokens.warning, tokens.warningContainer, Icons.Rounded.GpsNotFixed)
        GpsConnectionState.SIGNAL_LOST -> Quad("NO SIGNAL", tokens.danger, tokens.dangerContainer, Icons.Rounded.GpsOff)
        GpsConnectionState.GPS_DISABLED -> Quad("GPS OFF", tokens.danger, tokens.dangerContainer, Icons.Rounded.GpsOff)
        GpsConnectionState.PERMISSION_REQUIRED -> Quad("PERM NEEDED", tokens.warning, tokens.warningContainer, Icons.Rounded.GpsOff)
        GpsConnectionState.ENGINE_OFFLINE -> Quad("GPS STANDBY", colors.onSurfaceVariant, colors.surfaceContainerHigh, Icons.Rounded.GpsNotFixed)
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = bgTint,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("gps_status_badge")
            .semantics { contentDescription = cd },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(tint),
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                maxLines = 1,
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
