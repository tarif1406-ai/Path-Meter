package com.tarif.pathmeter

import com.tarif.pathmeter.core.gps.RawGpsFix
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.model.RecordingState
import com.tarif.pathmeter.core.tracking.GeoMath
import com.tarif.pathmeter.core.tracking.LiveRouteRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveRouteRecorderTest {

    private fun fix(
        elapsedMs: Long,
        lat: Double,
        lon: Double,
        speedMs: Float? = 5f,
        hAcc: Float? = 5f,
        alt: Double? = 10.0,
    ) = RawGpsFix(
        wallTimeMs = 1_700_000_000_000L + elapsedMs,
        elapsedRealtimeNanos = elapsedMs * 1_000_000L,
        hasSpeed = speedMs != null,
        speedMs = speedMs,
        hasAccuracy = hAcc != null,
        horizontalAccuracyMeters = hAcc,
        hasSpeedAccuracy = true,
        speedAccuracyMs = 0.3f,
        hasAltitude = alt != null,
        altitudeMeters = alt,
        hasBearing = true,
        bearingDegrees = 0f,
        latitude = lat,
        longitude = lon,
    )

    @Test
    fun haversineDistanceIsAccurate() {
        assertEquals(0.0, GeoMath.haversineDistanceMeters(23.8103, 90.4125, 23.8103, 90.4125), 0.001)
        // 1 degree of latitude is ~111.19 km.
        val oneDegLat = GeoMath.haversineDistanceMeters(23.0, 90.0, 24.0, 90.0)
        assertEquals(111_194.9, oneDegLat, 200.0)
    }

    @Test
    fun equirectangularProjectionMatchesNorthAndEast() {
        val (east, north) = GeoMath.projectToMeters(23.8103, 90.4125, 23.8113, 90.4135)
        assertTrue("Expected positive east displacement, got $east", east > 95.0 && east < 110.0)
        assertTrue("Expected positive north displacement, got $north", north > 105.0 && north < 118.0)
    }

    @Test
    fun formatDurationHandlesMinutesAndHours() {
        assertEquals("00:00", GeoMath.formatDuration(0L))
        assertEquals("01:05", GeoMath.formatDuration(65_000L))
        assertEquals("1:02:03", GeoMath.formatDuration(3_723_000L))
    }

    @Test
    fun stationaryJitterDoesNotAddFakeDistance() {
        val recorder = LiveRouteRecorder()
        recorder.start(nowElapsedMs = 0L)
        recorder.onAcceptedFix(
            fix = fix(elapsedMs = 1_000, lat = 23.81030, lon = 90.41250, speedMs = 0f, hAcc = 5f),
            mode = MovementMode.WALKING,
            filteredSpeedMs = 0f,
            isStationary = true,
            horizontalAccuracyMeters = 5f,
            speedAccuracyMs = 0.2f,
            nowElapsedMs = 1_000L,
        )
        // ~2.2 m drift while standing still -> must be suppressed.
        val after = recorder.onAcceptedFix(
            fix = fix(elapsedMs = 2_000, lat = 23.81032, lon = 90.41250, speedMs = 0f, hAcc = 5f),
            mode = MovementMode.WALKING,
            filteredSpeedMs = 0f,
            isStationary = true,
            horizontalAccuracyMeters = 5f,
            speedAccuracyMs = 0.2f,
            nowElapsedMs = 2_000L,
        )
        assertEquals(1, after.pointCount)
        assertEquals(0.0, after.totalDistanceMeters, 0.001)
    }

    @Test
    fun movingRouteAccumulatesDistanceAndElevation() {
        val recorder = LiveRouteRecorder()
        recorder.start(nowElapsedMs = 0L)
        recorder.onAcceptedFix(
            fix = fix(elapsedMs = 1_000, lat = 23.8100, lon = 90.4125, speedMs = 10f, alt = 10.0),
            mode = MovementMode.CAR,
            filteredSpeedMs = 10f,
            isStationary = false,
            horizontalAccuracyMeters = 4f,
            speedAccuracyMs = 0.3f,
            nowElapsedMs = 1_000L,
        )
        // ~111 m north, +5 m elevation
        val after = recorder.onAcceptedFix(
            fix = fix(elapsedMs = 11_000, lat = 23.8110, lon = 90.4125, speedMs = 11f, alt = 15.0),
            mode = MovementMode.CAR,
            filteredSpeedMs = 11f,
            isStationary = false,
            horizontalAccuracyMeters = 4f,
            speedAccuracyMs = 0.3f,
            nowElapsedMs = 11_000L,
        )
        assertEquals(2, after.pointCount)
        assertEquals(111.2, after.totalDistanceMeters, 2.0)
        assertEquals(5.0, after.elevationGainMeters, 0.01)
        assertEquals(11f, after.maxSpeedMs!!, 0.01f)
    }

    @Test
    fun inaccurateFixIsRejectedFromRoute() {
        val recorder = LiveRouteRecorder()
        recorder.start(nowElapsedMs = 0L)
        recorder.onAcceptedFix(
            fix = fix(elapsedMs = 1_000, lat = 23.8100, lon = 90.4125, hAcc = 5f),
            mode = MovementMode.CYCLING,
            filteredSpeedMs = 6f,
            isStationary = false,
            horizontalAccuracyMeters = 5f,
            speedAccuracyMs = 0.3f,
            nowElapsedMs = 1_000L,
        )
        val afterBad = recorder.onAcceptedFix(
            fix = fix(elapsedMs = 2_000, lat = 23.8150, lon = 90.4180, hAcc = 80f),
            mode = MovementMode.CYCLING,
            filteredSpeedMs = 6f,
            isStationary = false,
            horizontalAccuracyMeters = 80f,
            speedAccuracyMs = 0.3f,
            nowElapsedMs = 2_000L,
        )
        assertEquals(1, afterBad.pointCount)
        assertEquals(0.0, afterBad.totalDistanceMeters, 0.001)
    }

    @Test
    fun pauseResumeCreatesSegmentBreakWithoutTeleportDistance() {
        val recorder = LiveRouteRecorder()
        recorder.start(nowElapsedMs = 0L)
        recorder.onAcceptedFix(
            fix = fix(elapsedMs = 1_000, lat = 23.8100, lon = 90.4125, speedMs = 10f),
            mode = MovementMode.CAR,
            filteredSpeedMs = 10f,
            isStationary = false,
            horizontalAccuracyMeters = 4f,
            speedAccuracyMs = 0.3f,
            nowElapsedMs = 1_000L,
        )
        val paused = recorder.pause(nowElapsedMs = 3_000L)
        assertEquals(RecordingState.PAUSED, paused.recordingState)
        assertEquals(3_000L, paused.elapsedTimeMs)

        // Move far while paused -> must NOT accumulate distance.
        recorder.resume(nowElapsedMs = 60_000L)
        val resumed = recorder.onAcceptedFix(
            fix = fix(elapsedMs = 61_000, lat = 23.8200, lon = 90.4225, speedMs = 12f),
            mode = MovementMode.CAR,
            filteredSpeedMs = 12f,
            isStationary = false,
            horizontalAccuracyMeters = 4f,
            speedAccuracyMs = 0.3f,
            nowElapsedMs = 61_000L,
        )
        assertEquals(2, resumed.pointCount)
        assertEquals(0.0, resumed.totalDistanceMeters, 0.001)
        assertTrue(resumed.points.last().startsNewSegment)
        // Elapsed timer must NOT count the 57s paused gap.
        assertEquals(4_000L, resumed.elapsedTimeMs)
    }

    @Test
    fun stopPreservesSummaryAndClearOrRestartResetsCleanly() {
        val recorder = LiveRouteRecorder()
        recorder.start(nowElapsedMs = 0L)
        recorder.onAcceptedFix(
            fix = fix(elapsedMs = 1_000, lat = 23.8100, lon = 90.4125, speedMs = 8f),
            mode = MovementMode.CYCLING,
            filteredSpeedMs = 8f,
            isStationary = false,
            horizontalAccuracyMeters = 4f,
            speedAccuracyMs = 0.2f,
            nowElapsedMs = 1_000L,
        )
        recorder.onAcceptedFix(
            fix = fix(elapsedMs = 11_000, lat = 23.8110, lon = 90.4125, speedMs = 8f),
            mode = MovementMode.CYCLING,
            filteredSpeedMs = 8f,
            isStationary = false,
            horizontalAccuracyMeters = 4f,
            speedAccuracyMs = 0.2f,
            nowElapsedMs = 11_000L,
        )
        val stopped = recorder.stop(nowElapsedMs = 12_000L)
        assertEquals(RecordingState.IDLE, stopped.recordingState)
        assertTrue(stopped.hasCompletedSession)
        assertTrue(stopped.totalDistanceMeters > 100.0)
        assertEquals(2, stopped.pointCount)

        val cleared = recorder.clear()
        assertFalse(cleared.hasCompletedSession)
        assertEquals(0, cleared.pointCount)
        assertEquals(0.0, cleared.totalDistanceMeters, 0.001)
        assertEquals(0L, cleared.elapsedTimeMs)
    }

    @Test
    fun elapsedAndMovingTimeTrackIndependently() {
        val recorder = LiveRouteRecorder()
        recorder.start(nowElapsedMs = 0L)
        recorder.onAcceptedFix(
            fix = fix(elapsedMs = 1_000, lat = 23.8100, lon = 90.4125, speedMs = 5f),
            mode = MovementMode.RUNNING,
            filteredSpeedMs = 5f,
            isStationary = false,
            horizontalAccuracyMeters = 4f,
            speedAccuracyMs = 0.2f,
            nowElapsedMs = 1_000L,
        )
        // Moving for 5s (1s -> 6s)
        recorder.onAcceptedFix(
            fix = fix(elapsedMs = 6_000, lat = 23.8102, lon = 90.4125, speedMs = 0f),
            mode = MovementMode.RUNNING,
            filteredSpeedMs = 0f,
            isStationary = true,
            horizontalAccuracyMeters = 4f,
            speedAccuracyMs = 0.2f,
            nowElapsedMs = 6_000L,
        )
        // Stopped for 4s (6s -> 10s)
        val snap = recorder.tick(nowElapsedMs = 10_000L)
        assertEquals(10_000L, snap.elapsedTimeMs)
        assertEquals(5_000L, snap.movingTimeMs)
        assertEquals(5_000L, snap.stoppedTimeMs)
    }
}
