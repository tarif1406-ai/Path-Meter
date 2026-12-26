package com.tarif.pathmeter.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tarif.pathmeter.core.model.AppSettings
import com.tarif.pathmeter.core.model.GpsUpdateProfile
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.model.SpeedUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pathMeterSettingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "path_meter_settings",
)

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setSpeedUnit(unit: SpeedUnit)
    suspend fun setDefaultMode(mode: MovementMode)
    suspend fun setSpeedLimitKmh(mode: MovementMode, limitKmh: Int)
    suspend fun setSoundAlertEnabled(enabled: Boolean)
    suspend fun setVibrationAlertEnabled(enabled: Boolean)
    suspend fun setVoiceAnnouncementEnabled(enabled: Boolean)
    suspend fun setSignalLostAlertEnabled(enabled: Boolean)
    suspend fun setPureAmoledDarkTheme(enabled: Boolean)
    suspend fun setKeepScreenAlwaysOn(enabled: Boolean)
    suspend fun setGpsUpdateProfile(profile: GpsUpdateProfile)
    suspend fun setIncludeAccuracyInGpx(enabled: Boolean)
}

class DataStoreSettingsRepository(
    private val context: Context,
) : SettingsRepository {

    private object Keys {
        val SPEED_UNIT = stringPreferencesKey("speed_unit")
        val DEFAULT_MODE = stringPreferencesKey("default_mode")
        val SOUND_ALERT = booleanPreferencesKey("sound_alert_enabled")
        val VIBRATION_ALERT = booleanPreferencesKey("vibration_alert_enabled")
        val VOICE_ALERT = booleanPreferencesKey("voice_announcement_enabled")
        val SIGNAL_LOST_ALERT = booleanPreferencesKey("signal_lost_alert_enabled")
        val PURE_AMOLED = booleanPreferencesKey("pure_amoled_dark_theme")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_always_on")
        val GPS_PROFILE = stringPreferencesKey("gps_update_profile")
        val GPX_ACCURACY = booleanPreferencesKey("include_accuracy_in_gpx")

        fun speedLimitKey(mode: MovementMode) = intPreferencesKey("speed_limit_kmh_${mode.id}")
    }

    override val settings: Flow<AppSettings> = context.pathMeterSettingsStore.data.map { prefs ->
        val unitId = prefs[Keys.SPEED_UNIT]
        val modeId = prefs[Keys.DEFAULT_MODE]
        val profileId = prefs[Keys.GPS_PROFILE]
        val limits = MovementMode.entries.associateWith { mode ->
            prefs[Keys.speedLimitKey(mode)] ?: mode.defaultSpeedLimitKmh
        }
        AppSettings(
            speedUnit = SpeedUnit.entries.firstOrNull { it.id == unitId } ?: SpeedUnit.KMH,
            defaultMode = MovementMode.entries.firstOrNull { it.id == modeId } ?: MovementMode.CAR,
            speedLimitKmhByMode = limits,
            soundAlertEnabled = prefs[Keys.SOUND_ALERT] ?: true,
            vibrationAlertEnabled = prefs[Keys.VIBRATION_ALERT] ?: true,
            voiceAnnouncementEnabled = prefs[Keys.VOICE_ALERT] ?: false,
            signalLostAlertEnabled = prefs[Keys.SIGNAL_LOST_ALERT] ?: true,
            pureAmoledDarkTheme = prefs[Keys.PURE_AMOLED] ?: true,
            keepScreenAlwaysOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
            gpsUpdateProfile = GpsUpdateProfile.entries.firstOrNull { it.id == profileId }
                ?: GpsUpdateProfile.HIGH_ACCURACY,
            includeAccuracyInGpx = prefs[Keys.GPX_ACCURACY] ?: true,
        )
    }

    override suspend fun setSpeedUnit(unit: SpeedUnit) {
        context.pathMeterSettingsStore.edit { it[Keys.SPEED_UNIT] = unit.id }
    }

    override suspend fun setDefaultMode(mode: MovementMode) {
        context.pathMeterSettingsStore.edit { it[Keys.DEFAULT_MODE] = mode.id }
    }

    override suspend fun setSpeedLimitKmh(mode: MovementMode, limitKmh: Int) {
        val clamped = limitKmh.coerceIn(1, mode.maxScaleKmh.toInt())
        context.pathMeterSettingsStore.edit { it[Keys.speedLimitKey(mode)] = clamped }
    }

    override suspend fun setSoundAlertEnabled(enabled: Boolean) {
        context.pathMeterSettingsStore.edit { it[Keys.SOUND_ALERT] = enabled }
    }

    override suspend fun setVibrationAlertEnabled(enabled: Boolean) {
        context.pathMeterSettingsStore.edit { it[Keys.VIBRATION_ALERT] = enabled }
    }

    override suspend fun setVoiceAnnouncementEnabled(enabled: Boolean) {
        context.pathMeterSettingsStore.edit { it[Keys.VOICE_ALERT] = enabled }
    }

    override suspend fun setSignalLostAlertEnabled(enabled: Boolean) {
        context.pathMeterSettingsStore.edit { it[Keys.SIGNAL_LOST_ALERT] = enabled }
    }

    override suspend fun setPureAmoledDarkTheme(enabled: Boolean) {
        context.pathMeterSettingsStore.edit { it[Keys.PURE_AMOLED] = enabled }
    }

    override suspend fun setKeepScreenAlwaysOn(enabled: Boolean) {
        context.pathMeterSettingsStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    override suspend fun setGpsUpdateProfile(profile: GpsUpdateProfile) {
        context.pathMeterSettingsStore.edit { it[Keys.GPS_PROFILE] = profile.id }
    }

    override suspend fun setIncludeAccuracyInGpx(enabled: Boolean) {
        context.pathMeterSettingsStore.edit { it[Keys.GPX_ACCURACY] = enabled }
    }
}
