package com.tarif.pathmeter.core.model

enum class GpsConnectionState {
    ENGINE_OFFLINE,
    PERMISSION_REQUIRED,
    GPS_DISABLED,
    SEARCHING,
    SIGNAL_WEAK,
    LOCKED,
    STALE,
    SIGNAL_LOST,
}

enum class GpsSignalQuality {
    UNAVAILABLE,
    POOR,
    FAIR,
    GOOD,
    EXCELLENT,
}

data class GpsTelemetrySnapshot(
    val connectionState: GpsConnectionState = GpsConnectionState.ENGINE_OFFLINE,
    val signalQuality: GpsSignalQuality = GpsSignalQuality.UNAVAILABLE,
    val currentSpeedMs: Float? = null,
    val rawSpeedMs: Float? = null,
    val maxSpeedMs: Float? = null,
    val avgSpeedMs: Float? = null,
    val horizontalAccuracyMeters: Float? = null,
    val speedAccuracyMs: Float? = null,
    val altitudeMeters: Double? = null,
    val bearingDegrees: Float? = null,
    val satellitesInView: Int? = null,
    val satellitesUsed: Int? = null,
    val meanCn0DbHz: Float? = null,
    val lastValidFixTimestampMs: Long? = null,
    val lastFixAgeSeconds: Long? = null,
    val isStationary: Boolean = false,
    val isStale: Boolean = false,
    val isOverSpeedLimit: Boolean = false,
    val hasLocationPermission: Boolean = false,
    val isCoarseLocationOnly: Boolean = false,
    val isGpsProviderEnabled: Boolean = false,
    val isListening: Boolean = false,
    val reconnectionAttempts: Int = 0,
)

enum class GpsUpdateProfile(
    val id: String,
    val minTimeMs: Long,
    val minDistanceMeters: Float,
) {
    HIGH_ACCURACY("high", 1000L, 0f),
    BALANCED("balanced", 2000L, 2f),
    BATTERY_SAVER("battery", 4000L, 5f),
}
