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

    @Test
    fun rejectedSpikeDoesNotCorruptMetadataOrMaskStaleTimer() {
        val filter = GpsSpeedFilter()
        val initial = filter.processFix(
            fix(elapsedMs = 1_000, speedMs = 1.5f, hAcc = 4f, sAcc = 0.25f),
            MovementMode.WALKING,
        )
        val spike = filter.processFix(
            RawGpsFix(
                wallTimeMs = 1_700_000_005_000L,
                elapsedRealtimeNanos = 6_000L * 1_000_000L,
                hasSpeed = true,
                speedMs = 28f,
                hasAccuracy = true,
                horizontalAccuracyMeters = 45f,
                hasSpeedAccuracy = true,
                speedAccuracyMs = 8f,
                hasAltitude = true,
                altitudeMeters = 999.0,
                hasBearing = true,
                bearingDegrees = 270f,
            ),
            MovementMode.WALKING,
        )
        assertFalse(spike.accepted)
        assertEquals(initial.lastValidFixTimestampMs, spike.lastValidFixTimestampMs)
        assertEquals(4f, spike.horizontalAccuracyMeters!!, 0.001f)
        assertEquals(0.25f, spike.speedAccuracyMs!!, 0.001f)
        assertEquals(15.0, spike.altitudeMeters!!, 0.001)
        assertEquals(90f, spike.bearingDegrees!!, 0.001f)
        // Because the spike did NOT advance lastAcceptedElapsedNanos, elapsed age is 5s -> STALE.
        assertEquals(GpsConnectionState.STALE, spike.connectionState)
        assertNull(spike.currentSpeedMs)
    }

    @Test
    fun duplicateAndOutOfOrderFixesAreRejected() {
        val filter = GpsSpeedFilter()
        filter.processFix(fix(elapsedMs = 5_000, speedMs = 10f), MovementMode.CAR)
        val duplicate = filter.processFix(fix(elapsedMs = 5_000, speedMs = 20f), MovementMode.CAR)
        val outOfOrder = filter.processFix(fix(elapsedMs = 3_000, speedMs = 25f), MovementMode.CAR)
        assertFalse(duplicate.accepted)
        assertFalse(outOfOrder.accepted)
        assertEquals(10f, duplicate.currentSpeedMs!!, 0.001f)
        assertEquals(10f, outOfOrder.currentSpeedMs!!, 0.001f)
    }

    @Test
    fun negativeAccuracyAndSpeedAccuracyAreTreatedAsUnavailable() {
        val filter = GpsSpeedFilter()
        val out = filter.processFix(
            fix(elapsedMs = 1_000, speedMs = 8f, hAcc = -5f, sAcc = -1f),
            MovementMode.CYCLING,
        )
        assertTrue(out.accepted)
        assertNull(out.horizontalAccuracyMeters)
        assertNull(out.speedAccuracyMs)
        assertEquals(8f, out.currentSpeedMs!!, 0.001f)
    }

    @Test
    fun timeWeightedAverageAndMaxSpeedCalculateAccuratelyAndIgnoreTunnelGap() {
        val filter = GpsSpeedFilter()
        // Fix 1: 10 m/s (nominal dt = 1s)
        filter.processFix(fix(elapsedMs = 1_000, speedMs = 10f), MovementMode.CAR)
        // Fix 2: 10 m/s after 3s (dt = 3s) -> steady 10 m/s
        val f2 = filter.processFix(fix(elapsedMs = 4_000, speedMs = 10f), MovementMode.CAR)
        assertEquals(10f, f2.avgSpeedMs!!, 0.01f)
        assertEquals(10f, f2.maxSpeedMs!!, 0.01f)

        // Fix 3: after 30s tunnel gap, speed is 20 m/s (dt should clamp to 1s nominal, NOT 10s).
        // Filtered speed = 10 + 0.82 * (20 - 10) = 18.2 m/s
        // Expected avg = (10*4000 + 18.2*1000) / 5000 = 11.64 m/s
        val f3 = filter.processFix(fix(elapsedMs = 34_000, speedMs = 20f), MovementMode.CAR)
        assertEquals(18.2f, f3.maxSpeedMs!!, 0.02f)
        assertEquals(11.64f, f3.avgSpeedMs!!, 0.05f)
    }

    @Test
    fun speedUnitConversionsAreExact() {
        val speedMs = 10f
        assertEquals(36f, com.tarif.pathmeter.core.model.SpeedUnit.KMH.convertFromMs(speedMs), 0.001f)
        assertEquals(22.369364f, com.tarif.pathmeter.core.model.SpeedUnit.MPH.convertFromMs(speedMs), 0.001f)
        assertEquals(10f, com.tarif.pathmeter.core.model.SpeedUnit.MS.convertFromMs(speedMs), 0.001f)
        assertEquals("36", com.tarif.pathmeter.core.model.SpeedUnit.KMH.formatSpeed(speedMs))
        assertEquals("10.0", com.tarif.pathmeter.core.model.SpeedUnit.MS.formatSpeed(speedMs))
        assertEquals("--", com.tarif.pathmeter.core.model.SpeedUnit.KMH.formatSpeed(null))
    }

    @Test
    fun allFiveMovementModesReportIdenticalValidGpsSpeed() {
        val outputs = MovementMode.entries.map { mode ->
            val filter = GpsSpeedFilter()
            filter.processFix(fix(elapsedMs = 1_000, speedMs = 2.5f), mode).currentSpeedMs
        }
        assertEquals(5, outputs.size)
        outputs.forEach { speed ->
            assertEquals(2.5f, speed!!, 0.001f)
        }
    }
}
