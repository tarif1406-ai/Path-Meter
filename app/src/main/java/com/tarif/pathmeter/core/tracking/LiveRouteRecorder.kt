package com.tarif.pathmeter.core.tracking

import com.tarif.pathmeter.core.gps.RawGpsFix
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.model.RecordingState
import com.tarif.pathmeter.core.model.RoutePoint
import kotlin.math.max

data class TrackedPoint(
    val routePoint: RoutePoint,
    val startsNewSegment: Boolean = false,
)

data class LiveTrackSnapshot(
    val recordingState: RecordingState = RecordingState.IDLE,
    val points: List<TrackedPoint> = emptyList(),
    val currentLatitude: Double? = null,
    val currentLongitude: Double? = null,
    val totalDistanceMeters: Double = 0.0,
    val elapsedTimeMs: Long = 0L,
    val movingTimeMs: Long = 0L,
    val stoppedTimeMs: Long = 0L,
    val maxSpeedMs: Float? = null,
    val avgSpeedMs: Float? = null,
    val elevationGainMeters: Double = 0.0,
    val elevationLossMeters: Double = 0.0,
    val pointCount: Int = 0,
    val hasCompletedSession: Boolean = false,
)

/**
 * Pure Kotlin offline route recording engine with Haversine distance accumulation,
 * stationary jitter suppression, pause/resume segment breaks, and monotonic timers.
 */
class LiveRouteRecorder {
    private var state: RecordingState = RecordingState.IDLE
    private val points = mutableListOf<TrackedPoint>()
    private var currentLat: Double? = null
    private var currentLon: Double? = null
    private var totalDistanceMeters: Double = 0.0
    private var maxSpeedMs: Float? = null
    private var elevationGainMeters: Double = 0.0
    private var elevationLossMeters: Double = 0.0
    private var lastAltitudeMeters: Double? = null
    private var lastAcceptedElapsedMs: Long? = null
    private var needsNewSegment: Boolean = false
    private var hasCompletedSession: Boolean = false

    private var lastTickElapsedMs: Long? = null
    private var elapsedTimeMs: Long = 0L
    private var movingTimeMs: Long = 0L
    private var stoppedTimeMs: Long = 0L
    private var lastKnownMoving: Boolean = false

    fun updateLivePosition(latitude: Double?, longitude: Double?): LiveTrackSnapshot {
        if (GeoMath.isValidCoordinate(latitude, longitude)) {
            currentLat = latitude
            currentLon = longitude
        }
        return snapshot()
    }

    fun start(nowElapsedMs: Long): LiveTrackSnapshot {
        points.clear()
        totalDistanceMeters = 0.0
        maxSpeedMs = null
        elevationGainMeters = 0.0
        elevationLossMeters = 0.0
        lastAltitudeMeters = null
        lastAcceptedElapsedMs = null
        needsNewSegment = true
        hasCompletedSession = false
        elapsedTimeMs = 0L
        movingTimeMs = 0L
        stoppedTimeMs = 0L
        lastKnownMoving = false
        lastTickElapsedMs = nowElapsedMs
        state = RecordingState.RECORDING
        return snapshot()
    }

    fun pause(nowElapsedMs: Long): LiveTrackSnapshot {
        if (state != RecordingState.RECORDING) return snapshot()
        advanceTimers(nowElapsedMs)
        state = RecordingState.PAUSED
        needsNewSegment = true
        lastTickElapsedMs = null
        lastKnownMoving = false
        return snapshot()
    }

    fun resume(nowElapsedMs: Long): LiveTrackSnapshot {
        if (state != RecordingState.PAUSED) return snapshot()
        state = RecordingState.RECORDING
        needsNewSegment = true
        lastTickElapsedMs = nowElapsedMs
        return snapshot()
    }

    fun stop(nowElapsedMs: Long): LiveTrackSnapshot {
        if (state == RecordingState.RECORDING) {
            advanceTimers(nowElapsedMs)
        }
        state = RecordingState.IDLE
        lastTickElapsedMs = null
        lastKnownMoving = false
        hasCompletedSession = points.isNotEmpty() || totalDistanceMeters > 0.0 || elapsedTimeMs > 0L
        return snapshot()
    }

    fun clear(): LiveTrackSnapshot {
        state = RecordingState.IDLE
        points.clear()
        totalDistanceMeters = 0.0
        maxSpeedMs = null
        elevationGainMeters = 0.0
        elevationLossMeters = 0.0
        lastAltitudeMeters = null
        lastAcceptedElapsedMs = null
        needsNewSegment = false
        hasCompletedSession = false
        elapsedTimeMs = 0L
        movingTimeMs = 0L
        stoppedTimeMs = 0L
        lastTickElapsedMs = null
        lastKnownMoving = false
        return snapshot()
    }

    fun tick(nowElapsedMs: Long): LiveTrackSnapshot {
        if (state == RecordingState.RECORDING) {
            advanceTimers(nowElapsedMs)
        }
        return snapshot()
    }

    fun onAcceptedFix(
        fix: RawGpsFix,
        mode: MovementMode,
        filteredSpeedMs: Float?,
        isStationary: Boolean,
        horizontalAccuracyMeters: Float?,
        speedAccuracyMs: Float?,
        nowElapsedMs: Long,
    ): LiveTrackSnapshot {
        val lat = fix.latitude
        val lon = fix.longitude
        if (!GeoMath.isValidCoordinate(lat, lon)) {
            return snapshot()
        }
        val validLat = lat!!
        val validLon = lon!!

        // Always update the live cursor position even while IDLE or PAUSED.
        currentLat = validLat
        currentLon = validLon

        if (state != RecordingState.RECORDING) {
            return snapshot()
        }

        // Advance session timers and track whether user is currently moving.
        val movingNow = filteredSpeedMs != null && !isStationary && filteredSpeedMs > 0f
        advanceTimers(nowElapsedMs)
        lastKnownMoving = movingNow

        // Reject wildly inaccurate fixes from corrupting polyline/distance.
        if (horizontalAccuracyMeters != null && horizontalAccuracyMeters > MAX_ROUTE_HORIZONTAL_ACCURACY_M) {
            return snapshot()
        }

        if (filteredSpeedMs != null && filteredSpeedMs > (maxSpeedMs ?: -1f)) {
            maxSpeedMs = filteredSpeedMs
        }

        val fixElapsedMs = fix.elapsedRealtimeNanos / 1_000_000L
        val lastPoint = points.lastOrNull()?.routePoint
        val shouldStartNewSegment = needsNewSegment || lastPoint == null

        if (shouldStartNewSegment) {
            appendPoint(
                point = RoutePoint(
                    latitude = validLat,
                    longitude = validLon,
                    timestampMs = fix.wallTimeMs,
                    speedMs = filteredSpeedMs,
                    horizontalAccuracyMeters = horizontalAccuracyMeters,
                    speedAccuracyMs = speedAccuracyMs,
                    altitudeMeters = fix.altitudeMeters,
                ),
                startsNewSegment = true,
            )
            needsNewSegment = false
            lastAcceptedElapsedMs = fixElapsedMs
            if (fix.altitudeMeters != null && fix.altitudeMeters.isFinite()) {
                lastAltitudeMeters = fix.altitudeMeters
            }
            return snapshot()
        }

        val segmentMeters = GeoMath.haversineDistanceMeters(
            lat1 = lastPoint.latitude,
            lon1 = lastPoint.longitude,
            lat2 = validLat,
            lon2 = validLon,
        )

        // Dynamic jitter suppression: avoid phantom distance drift while standing still.
        val accMeters = horizontalAccuracyMeters ?: 5f
        val minStepMeters = if (isStationary) {
            max(STATIONARY_MIN_STEP_M, accMeters * 0.85f).coerceAtMost(20f).toDouble()
        } else {
            max(MOVING_MIN_STEP_M, accMeters * 0.35f).coerceAtMost(8f).toDouble()
        }

        if (segmentMeters < minStepMeters) {
            return snapshot()
        }

        // Guard against unrealistic teleport jumps on weak signals.
        val prevElapsedMs = lastAcceptedElapsedMs
        if (prevElapsedMs != null && fixElapsedMs > prevElapsedMs) {
            val dtSec = ((fixElapsedMs - prevElapsedMs) / 1000.0).coerceAtLeast(0.25)
            val impliedSpeedMs = segmentMeters / dtSec
            if (impliedSpeedMs > mode.maxReasonableSpeedMs * MAX_IMPLIED_SPEED_FACTOR && accMeters > 15f) {
                return snapshot()
            }
        }

        totalDistanceMeters += segmentMeters

        val alt = fix.altitudeMeters
        val prevAlt = lastAltitudeMeters
        if (alt != null && alt.isFinite()) {
            if (prevAlt != null) {
                val deltaAlt = alt - prevAlt
                if (deltaAlt >= MIN_ELEVATION_DELTA_M) {
                    elevationGainMeters += deltaAlt
                    lastAltitudeMeters = alt
                } else if (deltaAlt <= -MIN_ELEVATION_DELTA_M) {
                    elevationLossMeters += -deltaAlt
                    lastAltitudeMeters = alt
                }
            } else {
                lastAltitudeMeters = alt
            }
        }

        appendPoint(
            point = RoutePoint(
                latitude = validLat,
                longitude = validLon,
                timestampMs = fix.wallTimeMs,
                speedMs = filteredSpeedMs,
                horizontalAccuracyMeters = horizontalAccuracyMeters,
                speedAccuracyMs = speedAccuracyMs,
                altitudeMeters = alt,
            ),
            startsNewSegment = false,
        )
        lastAcceptedElapsedMs = fixElapsedMs
        return snapshot()
    }

    private fun advanceTimers(nowElapsedMs: Long) {
        val prevTick = lastTickElapsedMs
        if (prevTick != null && nowElapsedMs > prevTick) {
            val dt = (nowElapsedMs - prevTick).coerceAtMost(MAX_TICK_DELTA_MS)
            elapsedTimeMs += dt
            if (lastKnownMoving) {
                movingTimeMs += dt
            } else {
                stoppedTimeMs += dt
            }
        }
        lastTickElapsedMs = nowElapsedMs
    }

    private fun appendPoint(point: RoutePoint, startsNewSegment: Boolean) {
        if (points.size >= MAX_STORED_POINTS) {
            // Simple in-memory safety cap for ultra-long sessions without losing origin.
            return
        }
        points.add(TrackedPoint(routePoint = point, startsNewSegment = startsNewSegment))
    }

    fun snapshot(): LiveTrackSnapshot {
        val avgSpeed = if (movingTimeMs >= 1_000L && totalDistanceMeters > 0.0) {
            (totalDistanceMeters / (movingTimeMs / 1000.0)).toFloat()
        } else {
            null
        }
        return LiveTrackSnapshot(
            recordingState = state,
            points = points.toList(),
            currentLatitude = currentLat,
            currentLongitude = currentLon,
            totalDistanceMeters = totalDistanceMeters,
            elapsedTimeMs = elapsedTimeMs,
            movingTimeMs = movingTimeMs,
            stoppedTimeMs = stoppedTimeMs,
            maxSpeedMs = maxSpeedMs,
            avgSpeedMs = avgSpeed,
            elevationGainMeters = elevationGainMeters,
            elevationLossMeters = elevationLossMeters,
            pointCount = points.size,
            hasCompletedSession = hasCompletedSession,
        )
    }

    companion object {
        const val MAX_ROUTE_HORIZONTAL_ACCURACY_M = 50f
        const val MOVING_MIN_STEP_M = 3.0f
        const val STATIONARY_MIN_STEP_M = 6.0f
        const val MIN_ELEVATION_DELTA_M = 2.0
        const val MAX_IMPLIED_SPEED_FACTOR = 1.5
        const val MAX_TICK_DELTA_MS = 10_000L
        const val MAX_STORED_POINTS = 20_000
    }
}
