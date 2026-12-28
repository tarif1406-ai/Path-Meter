package com.tarif.pathmeter

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import androidx.test.core.app.ApplicationProvider
import com.tarif.pathmeter.core.di.AppContainerProvider
import com.tarif.pathmeter.core.model.RecordingState
import com.tarif.pathmeter.core.service.LocationTrackingService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackgroundTrackingTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        val locationManager = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        shadowOf(locationManager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)

        val repo = AppContainerProvider.get(app).telemetryRepository
        repo.clearTrack()
        repo.onForegroundChanged(true)
    }

    @Test
    fun appContainerProviderReturnsSharedSingleton() {
        val first = AppContainerProvider.get(app)
        val second = AppContainerProvider.get(app)
        assertSame(first, second)
    }

    @Test
    fun backgroundingWhileIdleStopsListening() {
        val repo = AppContainerProvider.get(app).telemetryRepository
        repo.onForegroundChanged(true)
        assertTrue(repo.telemetry.value.isListening)

        repo.onForegroundChanged(false)
        assertFalse(repo.telemetry.value.isListening)
    }

    @Test
    fun backgroundingWhileRecordingOrPausedKeepsListeningUntilStopped() {
        val repo = AppContainerProvider.get(app).telemetryRepository
        repo.startTracking()
        assertEquals(RecordingState.RECORDING, repo.liveTrack.value.recordingState)
        assertTrue(repo.telemetry.value.isListening)

        repo.onForegroundChanged(false)
        assertTrue("GPS must stay active when screen turns off during RECORDING", repo.telemetry.value.isListening)

        repo.pauseTracking()
        repo.onForegroundChanged(false)
        assertTrue("GPS must stay active while PAUSED in background", repo.telemetry.value.isListening)

        repo.stopTracking()
        assertEquals(RecordingState.IDLE, repo.liveTrack.value.recordingState)
        assertFalse("Stopping in background must release GPS", repo.telemetry.value.isListening)
    }

    @Test
    fun locationTrackingServiceHandlesStartPauseResumeStopActions() {
        val container = AppContainerProvider.get(app)
        val repo = container.telemetryRepository
        repo.startTracking()

        val controller = Robolectric.buildService(LocationTrackingService::class.java).create()
        val service = controller.get()

        service.onStartCommand(Intent(app, LocationTrackingService::class.java).apply {
            action = LocationTrackingService.ACTION_START
        }, 0, 1)
        assertTrue(repo.telemetry.value.isListening)

        service.onStartCommand(Intent(app, LocationTrackingService::class.java).apply {
            action = LocationTrackingService.ACTION_PAUSE
        }, 0, 2)
        assertEquals(RecordingState.PAUSED, repo.liveTrack.value.recordingState)

        service.onStartCommand(Intent(app, LocationTrackingService::class.java).apply {
            action = LocationTrackingService.ACTION_RESUME
        }, 0, 3)
        assertEquals(RecordingState.RECORDING, repo.liveTrack.value.recordingState)

        service.onStartCommand(Intent(app, LocationTrackingService::class.java).apply {
            action = LocationTrackingService.ACTION_STOP
        }, 0, 4)
        assertEquals(RecordingState.IDLE, repo.liveTrack.value.recordingState)

        controller.destroy()
        assertFalse(LocationTrackingService.isRunning)
    }
}
