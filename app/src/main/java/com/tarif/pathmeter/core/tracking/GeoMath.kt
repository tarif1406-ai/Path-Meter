package com.tarif.pathmeter.core.tracking

import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin geographic math utilities for offline route tracking and canvas projection.
 */
object GeoMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val DEG_TO_RAD = Math.PI / 180.0

    /**
     * Computes great-circle distance in meters between two WGS84 coordinates using Haversine.
     */
    fun haversineDistanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double {
        if (!lat1.isFinite() || !lon1.isFinite() || !lat2.isFinite() || !lon2.isFinite()) {
            return 0.0
        }
        val dLat = (lat2 - lat1) * DEG_TO_RAD
        val dLon = (lon2 - lon1) * DEG_TO_RAD
        val radLat1 = lat1 * DEG_TO_RAD
        val radLat2 = lat2 * DEG_TO_RAD

        val sinDLat = sin(dLat / 2.0)
        val sinDLon = sin(dLon / 2.0)
        val a = sinDLat * sinDLat + cos(radLat1) * cos(radLat2) * sinDLon * sinDLon
        val clampedA = a.coerceIn(0.0, 1.0)
        val c = 2.0 * atan2(sqrt(clampedA), sqrt(1.0 - clampedA))
        return EARTH_RADIUS_METERS * c
    }

    /**
     * Projects (lat, lon) onto a local flat meter grid centered at (originLat, originLon).
     * Returns Pair(eastMeters, northMeters).
     */
    fun projectToMeters(
        originLat: Double,
        originLon: Double,
        lat: Double,
        lon: Double,
    ): Pair<Double, Double> {
        val dLatRad = (lat - originLat) * DEG_TO_RAD
        val dLonRad = (lon - originLon) * DEG_TO_RAD
        val meanLatRad = ((originLat + lat) * 0.5) * DEG_TO_RAD
        val east = dLonRad * EARTH_RADIUS_METERS * cos(meanLatRad)
        val north = dLatRad * EARTH_RADIUS_METERS
        return east to north
    }

    fun isValidCoordinate(lat: Double?, lon: Double?): Boolean =
        lat != null && lon != null &&
            lat.isFinite() && lon.isFinite() &&
            lat in -90.0..90.0 && lon in -180.0..180.0

    /**
     * Formats duration strictly in US numerals: MM:SS under 1 hour, H:MM:SS for 1 hour or longer.
     */
    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs.coerceAtLeast(0L)) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
