package com.tarif.pathmeter

import com.tarif.pathmeter.core.gps.GpsSpeedFilter
import com.tarif.pathmeter.core.gps.RawGpsFix
import com.tarif.pathmeter.core.model.GpsConnectionState
import com.tarif.pathmeter.core.model.MovementMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsSpeedFilterTest {

    private fun fix(
        elapsedMs: Long,
        hasSpeed: Boolean = true,
        speedMs: Float? = 0f,
        hAcc: Float? = 4f,
        hasSpeedAcc: Boolean = true,
        sAcc: Float? = 0.3f,
    ) = RawGpsFix(
        wallTimeMs = 1_700_000_000_000L + elapsedMs,
        elapsedRealtimeNanos = elapsedMs * 1_000_000L,
        hasSpeed = hasSpeed,
        speedMs = speedMs,
        hasAccuracy = hAcc != null,
        horizontalAccuracyMeters = hAcc,
        hasSpeedAccuracy = hasSpeedAcc,
        speedAccuracyMs = sAcc,
        hasAltitude = true,
        altitudeMeters = 15.0,
        hasBearing = true,
        bearingDegrees = 90f,
    )

    @Test
    fun missingSpeedNeverInventsVelocity() {
        val filter = GpsSpeedFilter()
        val out = filter.processFix(fix(elapsedMs = 1000, hasSpeed = false, speedMs = null), MovementMode.CAR)
        assertNull(out.currentSpeedMs)
        assertEquals(GpsConnectionState.LOCKED, out.connectionState)
        assertEquals(4f, out.horizontalAccuracyMeters!!, 0.01f)
    }

    @Test
    fun stationaryThresholdSuppressesLowDrift() {
        val filter = GpsSpeedFilter()
        val out = filter.processFix(fix(elapsedMs = 1000, speedMs = 0.35f), MovementMode.CAR)
        assertEquals(0f, out.currentSpeedMs!!, 0.001f)
        assertTrue(out.isStationary)
    }

    @Test
    fun horizontalAndSpeedAccuracyStaySeparate() {
        val filter = GpsSpeedFilter()
        val out = filter.processFix(
            fix(elapsedMs = 1000, speedMs = 10f, hAcc = 6.5f, sAcc = 0.45f),
            MovementMode.CYCLING,
        )
        assertEquals(6.5f, out.horizontalAccuracyMeters!!, 0.001f)
        assertEquals(0.45f, out.speedAccuracyMs!!, 0.001f)
    }

    @Test
    fun adaptiveFilterReactsQuicklyToAcceleration() {
        val filter = GpsSpeedFilter()
        filter.processFix(fix(elapsedMs = 1000, speedMs = 5f), MovementMode.CAR)
        val accelerated = filter.processFix(fix(elapsedMs = 2000, speedMs = 15f), MovementMode.CAR)
        // Rapid delta (10 m/s) uses high alpha (0.82), so jump should be > 13.0 m/s immediately.
        assertTrue("Expected fast response > 13.0 m/s, got ${accelerated.currentSpeedMs}", accelerated.currentSpeedMs!! > 13f)
    }

    @Test
    fun impossibleSpikeWithPoorAccuracyIsRejected() {
        val filter = GpsSpeedFilter()
        filter.processFix(fix(elapsedMs = 1000, speedMs = 1.5f), MovementMode.WALKING)
        val spiked = filter.processFix(
            fix(elapsedMs = 2000, speedMs = 25f, hAcc = 45f, sAcc = 7f),
            MovementMode.WALKING,
        )
        assertFalse(spiked.accepted)
        assertEquals(1.5f, spiked.currentSpeedMs!!, 0.01f)
    }

    @Test
    fun staleAndSignalLostClearCurrentSpeed() {
        val filter = GpsSpeedFilter()
        filter.processFix(fix(elapsedMs = 1000, speedMs = 12f), MovementMode.CAR)

        val stale = filter.evaluateFreshness(nowElapsedNanos = 6_000L * 1_000_000L)
        assertEquals(GpsConnectionState.STALE, stale.connectionState)
        assertNull(stale.currentSpeedMs)
        assertTrue(stale.isStale)

        val lost = filter.evaluateFreshness(nowElapsedNanos = 12_000L * 1_000_000L)
        assertEquals(GpsConnectionState.SIGNAL_LOST, lost.connectionState)
        assertNull(lost.currentSpeedMs)
        assertEquals(12f, lost.maxSpeedMs!!, 0.01f)
    }

    @Test
    fun resetSessionStatsClearsMaxAndAvgOnly() {
        val filter = GpsSpeedFilter()
        filter.processFix(fix(elapsedMs = 1000, speedMs = 10f), MovementMode.CAR)
        filter.resetSessionStats()
        val after = filter.evaluateFreshness(nowElapsedNanos = 2_000L * 1_000_000L)
        assertNull(after.maxSpeedMs)
        assertNull(after.avgSpeedMs)
        assertEquals(10f, after.currentSpeedMs!!, 0.01f)
    }
}
