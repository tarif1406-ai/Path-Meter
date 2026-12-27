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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun coarseOnlyPermissionFlagsPreciseLocationRequired() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        val locationManager = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        shadowOf(locationManager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)

        val repo = LiveGpsTelemetryRepository(app, FakeSettingsRepository())
        try {
            repo.startListening()
            val snapshot = repo.telemetry.value
            assertEquals(GpsConnectionState.PERMISSION_REQUIRED, snapshot.connectionState)
            assertFalse(snapshot.hasLocationPermission)
            assertTrue(snapshot.isCoarseLocationOnly)
            assertFalse(snapshot.isListening)
        } finally {
            repo.release()
        }
    }

    @Test
    fun providerDisableClearsLiveTelemetryAndResetsReconnectionState() {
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
            repo.onGpsFix(
                com.tarif.pathmeter.core.gps.RawGpsFix(
                    wallTimeMs = System.currentTimeMillis(),
                    elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos(),
                    hasSpeed = true,
                    speedMs = 12f,
                    hasAccuracy = true,
                    horizontalAccuracyMeters = 5f,
                    hasSpeedAccuracy = true,
                    speedAccuracyMs = 0.4f,
                    hasAltitude = true,
                    altitudeMeters = 20.0,
                    hasBearing = true,
                    bearingDegrees = 45f,
                ),
            )
            assertEquals(12f, repo.telemetry.value.currentSpeedMs!!, 0.01f)

            repo.onProviderAvailabilityChanged(false)
            val afterDisable = repo.telemetry.value
            assertEquals(GpsConnectionState.GPS_DISABLED, afterDisable.connectionState)
            assertNull(afterDisable.currentSpeedMs)
            assertNull(afterDisable.horizontalAccuracyMeters)
            assertEquals(0, afterDisable.reconnectionAttempts)
            assertFalse(afterDisable.isListening)
        } finally {
            repo.release()
        }
    }

    @Test
    fun allFiveModesCanBeSelectedWithoutErrors() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = LiveGpsTelemetryRepository(app, FakeSettingsRepository())
        try {
            MovementMode.entries.forEach { mode ->
                repo.setActiveMode(mode)
                assertEquals(mode, repo.activeMode.value)
            }
        } finally {
            repo.release()
        }
    }
}
