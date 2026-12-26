package com.tarif.pathmeter.feature.secondary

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.tarif.pathmeter.core.model.AppSettings
import com.tarif.pathmeter.core.model.GpsUpdateProfile
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.model.SpeedUnit
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens
import com.tarif.pathmeter.core.theme.TelemetryTextStyles
import com.tarif.pathmeter.core.ui.components.GlassCard
import com.tarif.pathmeter.core.ui.components.MovementModeSelector
import com.tarif.pathmeter.core.ui.components.accentColor
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSetSpeedUnit: (SpeedUnit) -> Unit,
    onSetDefaultMode: (MovementMode) -> Unit,
    onSetSpeedLimitKmh: (MovementMode, Int) -> Unit,
    onSetSoundAlert: (Boolean) -> Unit,
    onSetVibrationAlert: (Boolean) -> Unit,
    onSetVoiceAlert: (Boolean) -> Unit,
    onSetSignalLostAlert: (Boolean) -> Unit,
    onSetPureAmoled: (Boolean) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onSetGpsProfile: (GpsUpdateProfile) -> Unit,
    onSetGpxAccuracy: (Boolean) -> Unit,
    onOpenOfflineMaps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tokens = PathMeterThemeTokens.colors
    var editingLimitMode by remember { mutableStateOf(settings.defaultMode) }
    val currentLimitKmh = settings.speedLimitKmhFor(editingLimitMode)
    val unit = settings.speedUnit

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
            text = stringResource(R.string.settings_screen_title),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.onBackground,
        )

        // Units & Default Mode
        SettingsSectionCard(title = stringResource(R.string.settings_section_units)) {
            Text(
                text = stringResource(R.string.settings_speed_unit),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpeedUnit.entries.forEach { option ->
                    val selected = option == settings.speedUnit
                    Surface(
                        onClick = { onSetSpeedUnit(option) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (selected) colors.primary else tokens.hairline,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_unit_${option.id}"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(option.labelRes),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) colors.primary else colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = tokens.hairline, modifier = Modifier.padding(vertical = 14.dp))

            Text(
                text = stringResource(R.string.settings_default_mode),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            MovementModeSelector(
                selectedMode = settings.defaultMode,
                onModeSelected = {
                    onSetDefaultMode(it)
                    editingLimitMode = it
                },
            )
        }

        // Smart Alerts with per-mode speed threshold
        SettingsSectionCard(title = stringResource(R.string.settings_section_alerts)) {
            Text(
                text = stringResource(R.string.settings_alert_limit),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            MovementModeSelector(
                selectedMode = editingLimitMode,
                onModeSelected = { editingLimitMode = it },
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(editingLimitMode.labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    color = editingLimitMode.accentColor(),
                )
                Text(
                    text = "${unit.formatLimitFromKmh(currentLimitKmh)} ${stringResource(unit.labelRes)}",
                    style = TelemetryTextStyles.MetricValueSmall,
                    color = tokens.danger,
                )
            }
            Slider(
                value = currentLimitKmh.toFloat(),
                onValueChange = { onSetSpeedLimitKmh(editingLimitMode, it.roundToInt()) },
                valueRange = 2f..editingLimitMode.maxScaleKmh,
                colors = SliderDefaults.colors(
                    thumbColor = tokens.danger,
                    activeTrackColor = tokens.danger,
                    inactiveTrackColor = colors.surfaceContainerHigh,
                ),
                modifier = Modifier.testTag("settings_speed_limit_slider"),
            )

            HorizontalDivider(color = tokens.hairline, modifier = Modifier.padding(vertical = 8.dp))

            SettingsSwitchRow(
                label = stringResource(R.string.settings_sound_alert),
                checked = settings.soundAlertEnabled,
                onCheckedChange = onSetSoundAlert,
                tag = "settings_sound_switch",
            )
            SettingsSwitchRow(
                label = stringResource(R.string.settings_vibration_alert),
                checked = settings.vibrationAlertEnabled,
                onCheckedChange = onSetVibrationAlert,
                tag = "settings_vibration_switch",
            )
            SettingsSwitchRow(
                label = stringResource(R.string.settings_voice_alert),
                checked = settings.voiceAnnouncementEnabled,
                onCheckedChange = onSetVoiceAlert,
                tag = "settings_voice_switch",
            )
            SettingsSwitchRow(
                label = stringResource(R.string.settings_signal_lost_alert),
                checked = settings.signalLostAlertEnabled,
                onCheckedChange = onSetSignalLostAlert,
                tag = "settings_signal_lost_switch",
            )
        }

        // Display & Theme
        SettingsSectionCard(title = stringResource(R.string.settings_section_display)) {
            SettingsSwitchRow(
                label = stringResource(R.string.settings_amoled_theme),
                checked = settings.pureAmoledDarkTheme,
                onCheckedChange = onSetPureAmoled,
                tag = "settings_amoled_switch",
            )
            SettingsSwitchRow(
                label = stringResource(R.string.settings_keep_screen_on),
                checked = settings.keepScreenAlwaysOn,
                onCheckedChange = onSetKeepScreenOn,
                tag = "settings_keep_screen_on_switch",
            )
        }

        // GPS Profile
        SettingsSectionCard(title = stringResource(R.string.settings_section_gps)) {
            Text(
                text = stringResource(R.string.settings_gps_interval),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GpsUpdateProfile.entries.forEach { profile ->
                    val selected = profile == settings.gpsUpdateProfile
                    val labelRes = when (profile) {
                        GpsUpdateProfile.HIGH_ACCURACY -> R.string.gps_profile_high
                        GpsUpdateProfile.BALANCED -> R.string.gps_profile_balanced
                        GpsUpdateProfile.BATTERY_SAVER -> R.string.gps_profile_battery
                    }
                    Surface(
                        onClick = { onSetGpsProfile(profile) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (selected) colors.primary else tokens.hairline,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_gps_profile_${profile.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) colors.primary else colors.onSurface,
                            )
                            Text(
                                text = if (selected) "ACTIVE" else "",
                                style = TelemetryTextStyles.MicroLabel,
                                color = colors.primary,
                            )
                        }
                    }
                }
            }
        }

        // Storage & Export
        SettingsSectionCard(title = stringResource(R.string.settings_section_storage)) {
            Surface(
                onClick = onOpenOfflineMaps,
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_open_offline_maps"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings_offline_maps),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurface,
                    )
                    Text(
                        text = "0 MB",
                        style = TelemetryTextStyles.MetricValueSmall,
                        color = colors.primary,
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            SettingsSwitchRow(
                label = stringResource(R.string.settings_gpx_export),
                checked = settings.includeAccuracyInGpx,
                onCheckedChange = onSetGpxAccuracy,
                tag = "settings_gpx_accuracy_switch",
            )
        }

        // About
        SettingsSectionCard(title = stringResource(R.string.settings_section_about)) {
            Text(
                text = "PATH METER — ${stringResource(R.string.app_tagline)}",
                style = MaterialTheme.typography.titleSmall,
                color = colors.onBackground,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.settings_app_version),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.settings_privacy_note),
                style = TelemetryTextStyles.MicroLabel,
                color = tokens.good,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Package: com.tarif.pathmeter",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.inkTertiary,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Text(
            text = title.uppercase(),
            style = TelemetryTextStyles.MicroLabel,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = colors.primary,
            ),
            modifier = Modifier.testTag(tag),
        )
    }
}
