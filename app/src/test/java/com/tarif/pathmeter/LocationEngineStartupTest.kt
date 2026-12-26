package com.tarif.pathmeter

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.LocationManager
import androidx.test.core.app.ApplicationProvider
import com.tarif.pathmeter.core.model.AppSettings
import com.tarif.pathmeter.core.model.GpsConnectionState
import com.tarif.pathmeter.core.model.GpsUpdateProfile
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.model.SpeedUnit
import com.tarif.pathmeter.data.repository.LiveGpsTelemetryRepository
import com.tarif.pathmeter.data.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocationEngineStartupTest {

    private class FakeSettingsRepository : SettingsRepository {
        override val settings: Flow<AppSettings> = MutableStateFlow(AppSettings())
        override suspend fun setSpeedUnit(unit: SpeedUnit) = Unit
        override suspend fun setDefaultMode(mode: MovementMode) = Unit
        override suspend fun setSpeedLimitKmh(mode: MovementMode, limitKmh: Int) = Unit
        override suspend fun setSoundAlertEnabled(enabled: Boolean) = Unit
        override suspend fun setVibrationAlertEnabled(enabled: Boolean) = Unit
        override suspend fun setVoiceAnnouncementEnabled(enabled: Boolean) = Unit
        override suspend fun setSignalLostAlertEnabled(enabled: Boolean) = Unit
        override suspend fun setPureAmoledDarkTheme(enabled: Boolean) = Unit
        override suspend fun setKeepScreenAlwaysOn(enabled: Boolean) = Unit
        override suspend fun setGpsUpdateProfile(profile: GpsUpdateProfile) = Unit
        override suspend fun setIncludeAccuracyInGpx(enabled: Boolean) = Unit
    }

    @Test
    fun enablingLocationAndOpeningAppDoesNotRecurseOrCrash() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        val locationManager = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        shadowOf(locationManager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)

        val repo = LiveGpsTelemetryRepository(app, FakeSettingsRepository())
        try {
            repo.startListening()
            repo.refreshDeviceCapabilityStatus()
            repo.onProviderAvailabilityChanged(true)
            assertNotEquals(GpsConnectionState.PERMISSION_REQUIRED, repo.telemetry.value.connectionState)
            assertNotEquals(GpsConnectionState.GPS_DISABLED, repo.telemetry.value.connectionState)
        } finally {
            repo.release()
        }
    }
}
