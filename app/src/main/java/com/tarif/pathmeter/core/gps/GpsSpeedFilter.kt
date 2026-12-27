package com.tarif.pathmeter.core.gps

import com.tarif.pathmeter.core.model.GpsConnectionState
import com.tarif.pathmeter.core.model.GpsSignalQuality
import com.tarif.pathmeter.core.model.MovementMode
import kotlin.math.abs

/**
 * Pure Kotlin representation of a raw GNSS reading extracted from Android Location.
 * Keeps optional values strictly nullable so missing measurements are never fabricated.
 */
data class RawGpsFix(
    val wallTimeMs: Long,
    val elapsedRealtimeNanos: Long,
    val hasSpeed: Boolean,
    val speedMs: Float?,
    val hasAccuracy: Boolean,
    val horizontalAccuracyMeters: Float?,
    val hasSpeedAccuracy: Boolean,
    val speedAccuracyMs: Float?,
    val hasAltitude: Boolean,
    val altitudeMeters: Double?,
    val hasBearing: Boolean,
    val bearingDegrees: Float?,
    val latitude: Double? = null,
    val longitude: Double? = null,
)

data class FilteredTelemetryOutput(
    val connectionState: GpsConnectionState,
    val signalQuality: GpsSignalQuality,
    val currentSpeedMs: Float?,
    val rawSpeedMs: Float?,
    val maxSpeedMs: Float?,
    val avgSpeedMs: Float?,
    val horizontalAccuracyMeters: Float?,
    val speedAccuracyMs: Float?,
    val altitudeMeters: Double?,
    val bearingDegrees: Float?,
    val lastValidFixTimestampMs: Long?,
    val lastFixAgeSeconds: Long?,
    val isStationary: Boolean,
    val isStale: Boolean,
    val accepted: Boolean,
)

/**
 * Adaptive low-latency GPS speed filter with stationary suppression, spike rejection,
 * and strict stale/signal-lost expiration. Designed for pure JVM unit testing.
 */
class GpsSpeedFilter {
    private var smoothedSpeedMs: Float? = null
    private var lastRawSpeedMs: Float? = null
    private var lastAcceptedElapsedNanos: Long? = null
    private var lastAcceptedWallTimeMs: Long? = null
    private var lastHorizontalAccuracyMeters: Float? = null
    private var lastSpeedAccuracyMs: Float? = null
    private var lastAltitudeMeters: Double? = null
    private var lastBearingDegrees: Float? = null

    private var maxSpeedMs: Float? = null
    private var movingDistanceWeightedSum = 0.0
    private var movingDurationMs = 0L

    fun processFix(
        fix: RawGpsFix,
        mode: MovementMode,
    ): FilteredTelemetryOutput {
        val hAcc = if (fix.hasAccuracy && fix.horizontalAccuracyMeters != null &&
            fix.horizontalAccuracyMeters.isFinite() && fix.horizontalAccuracyMeters >= 0f
        ) {
            fix.horizontalAccuracyMeters
        } else {
            null
        }
        val sAcc = if (fix.hasSpeedAccuracy && fix.speedAccuracyMs != null &&
            fix.speedAccuracyMs.isFinite() && fix.speedAccuracyMs >= 0f
        ) {
            fix.speedAccuracyMs
        } else {
            null
        }

        val prevElapsed = lastAcceptedElapsedNanos

        // Reject duplicate or out-of-order cached fixes so they never reset stale timers.
        if (prevElapsed != null && fix.elapsedRealtimeNanos <= prevElapsed) {
            return buildSnapshot(
                nowElapsedNanos = prevElapsed,
                accepted = false,
            )
        }

        // Reject wildly inaccurate position fixes (> 100m horizontal radius).
        if (hAcc != null && hAcc > MAX_ACCEPTABLE_HORIZONTAL_ACCURACY_M) {
            return buildSnapshot(
                nowElapsedNanos = fix.elapsedRealtimeNanos,
                accepted = false,
                forceSignalWeak = true,
            )
        }

        val rawSpeed = if (fix.hasSpeed && fix.speedMs != null && fix.speedMs.isFinite()) {
            fix.speedMs.coerceAtLeast(0f)
        } else {
            null
        }

        // Spike rejection MUST run before mutating timestamps or location metadata so
        // rejected fixes never mask stale/signal-lost conditions or corrupt valid readings.
        if (rawSpeed != null) {
            val isImpossibleSpike = rawSpeed > mode.maxReasonableSpeedMs &&
                ((hAcc != null && hAcc > POOR_HORIZONTAL_ACCURACY_M) ||
                    (sAcc != null && sAcc > POOR_SPEED_ACCURACY_MS))
            if (isImpossibleSpike) {
                return buildSnapshot(
                    nowElapsedNanos = fix.elapsedRealtimeNanos,
                    accepted = false,
                    forceSignalWeak = true,
                )
            }
        }

        // Update location metadata only after the fix passes validation.
        lastAcceptedElapsedNanos = fix.elapsedRealtimeNanos
        lastAcceptedWallTimeMs = fix.wallTimeMs
        lastHorizontalAccuracyMeters = hAcc
        lastSpeedAccuracyMs = sAcc
        if (fix.hasAltitude && fix.altitudeMeters != null && fix.altitudeMeters.isFinite()) {
            lastAltitudeMeters = fix.altitudeMeters
        }
        if (fix.hasBearing && fix.bearingDegrees != null && fix.bearingDegrees.isFinite()) {
            lastBearingDegrees = fix.bearingDegrees
        }

        if (rawSpeed == null) {
            // Do NOT invent speed from coordinates or stale data when Location.hasSpeed() is false.
            lastRawSpeedMs = null
            smoothedSpeedMs = null
            return buildSnapshot(
                nowElapsedNanos = fix.elapsedRealtimeNanos,
                accepted = true,
            )
        }

        // Stationary suppression prevents phantom drift while standing still.
        val stationaryCutoff = stationaryThresholdMs(mode)
        val isLikelyStationary = rawSpeed < stationaryCutoff && (sAcc == null || sAcc < 2.0f)
        val clampedSpeed = if (isLikelyStationary) 0f else rawSpeed

        val previousSmoothed = smoothedSpeedMs
        val filteredSpeed = if (previousSmoothed == null || clampedSpeed == 0f) {
            clampedSpeed
        } else {
            val delta = abs(clampedSpeed - previousSmoothed)
            // Adaptive EMA: responsive during genuine acceleration/braking, steadier during cruise.
            val alpha = when {
                delta >= RAPID_CHANGE_DELTA_MS -> 0.82f
                delta >= MODERATE_CHANGE_DELTA_MS -> 0.60f
                sAcc != null && sAcc > 1.5f -> 0.28f
                else -> 0.38f
            }
            previousSmoothed + alpha * (clampedSpeed - previousSmoothed)
        }

        // Track time-weighted average speed across moving fixes only.
        // Avoid weighting the first fix after a long signal outage (e.g., tunnel) by the entire gap.
        if (filteredSpeed >= stationaryCutoff) {
            val dtMs = if (prevElapsed != null) {
                val rawDtMs = (fix.elapsedRealtimeNanos - prevElapsed) / 1_000_000L
                if (rawDtMs > SIGNAL_LOST_THRESHOLD_MS) 1_000L else rawDtMs.coerceIn(100L, 10_000L)
            } else {
                1_000L
            }
            movingDistanceWeightedSum += filteredSpeed * dtMs
            movingDurationMs += dtMs
        }

        if (filteredSpeed > (maxSpeedMs ?: -1f)) {
            maxSpeedMs = filteredSpeed
        }

        lastRawSpeedMs = rawSpeed
        smoothedSpeedMs = filteredSpeed

        return buildSnapshot(
            nowElapsedNanos = fix.elapsedRealtimeNanos,
            accepted = true,
        )
    }

    /**
     * Evaluates freshness against monotonic clock. Clears current speed when stale or lost
     * so an outdated velocity is never displayed as live speed.
     */
    fun evaluateFreshness(nowElapsedNanos: Long): FilteredTelemetryOutput {
        return buildSnapshot(nowElapsedNanos = nowElapsedNanos, accepted = false)
    }

    fun resetSessionStats() {
        maxSpeedMs = null
        movingDistanceWeightedSum = 0.0
        movingDurationMs = 0L
    }

    fun clearAll() {
        smoothedSpeedMs = null
        lastRawSpeedMs = null
        lastAcceptedElapsedNanos = null
        lastAcceptedWallTimeMs = null
        lastHorizontalAccuracyMeters = null
        lastSpeedAccuracyMs = null
        lastAltitudeMeters = null
        lastBearingDegrees = null
        resetSessionStats()
    }

    private fun buildSnapshot(
        nowElapsedNanos: Long,
        accepted: Boolean,
        forceSignalWeak: Boolean = false,
    ): FilteredTelemetryOutput {
        val lastElapsed = lastAcceptedElapsedNanos
        val ageMs = if (lastElapsed != null) {
            ((nowElapsedNanos - lastElapsed) / 1_000_000L).coerceAtLeast(0L)
        } else {
            null
        }
        val ageSeconds = ageMs?.div(1000L)

        val isSignalLost = ageMs != null && ageMs >= SIGNAL_LOST_THRESHOLD_MS
        val isStale = ageMs != null && ageMs >= STALE_THRESHOLD_MS && !isSignalLost
        val quality = classifyQuality(lastHorizontalAccuracyMeters, isStale || isSignalLost)

        val connectionState = when {
            lastElapsed == null -> GpsConnectionState.SEARCHING
            isSignalLost -> GpsConnectionState.SIGNAL_LOST
            isStale -> GpsConnectionState.STALE
            forceSignalWeak || quality == GpsSignalQuality.POOR -> GpsConnectionState.SIGNAL_WEAK
            else -> GpsConnectionState.LOCKED
        }

        // Never expose stale or lost speed as current speed.
        val exposedCurrentSpeed = if (isStale || isSignalLost) null else smoothedSpeedMs
        val isStationary = exposedCurrentSpeed != null && exposedCurrentSpeed == 0f
        val avgSpeed = if (movingDurationMs > 0L) {
            (movingDistanceWeightedSum / movingDurationMs).toFloat()
        } else {
            null
        }

        return FilteredTelemetryOutput(
            connectionState = connectionState,
            signalQuality = quality,
            currentSpeedMs = exposedCurrentSpeed,
            rawSpeedMs = if (isStale || isSignalLost) null else lastRawSpeedMs,
            maxSpeedMs = maxSpeedMs,
            avgSpeedMs = avgSpeed,
            horizontalAccuracyMeters = lastHorizontalAccuracyMeters,
            speedAccuracyMs = lastSpeedAccuracyMs,
            altitudeMeters = lastAltitudeMeters,
            bearingDegrees = lastBearingDegrees,
            lastValidFixTimestampMs = lastAcceptedWallTimeMs,
            lastFixAgeSeconds = ageSeconds,
            isStationary = isStationary,
            isStale = isStale || isSignalLost,
            accepted = accepted,
        )
    }

    private fun stationaryThresholdMs(mode: MovementMode): Float = when (mode) {
        MovementMode.WALKING -> 0.30f
        MovementMode.RUNNING -> 0.40f
        MovementMode.CYCLING -> 0.55f
        MovementMode.MOTORCYCLE, MovementMode.CAR -> 0.65f
    }

    private fun classifyQuality(hAccMeters: Float?, expired: Boolean): GpsSignalQuality {
        if (expired || hAccMeters == null) return GpsSignalQuality.UNAVAILABLE
        return when {
            hAccMeters <= 5f -> GpsSignalQuality.EXCELLENT
            hAccMeters <= 12f -> GpsSignalQuality.GOOD
            hAccMeters <= 25f -> GpsSignalQuality.FAIR
            else -> GpsSignalQuality.POOR
        }
    }

    companion object {
        const val STALE_THRESHOLD_MS = 4_500L
        const val SIGNAL_LOST_THRESHOLD_MS = 10_000L
        const val MAX_ACCEPTABLE_HORIZONTAL_ACCURACY_M = 100f
        const val POOR_HORIZONTAL_ACCURACY_M = 25f
        const val POOR_SPEED_ACCURACY_MS = 5f
        const val RAPID_CHANGE_DELTA_MS = 2.0f
        const val MODERATE_CHANGE_DELTA_MS = 0.8f
    }
}
