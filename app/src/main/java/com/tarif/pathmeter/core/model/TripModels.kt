package com.tarif.pathmeter.core.model

enum class RecordingState {
    IDLE,
    RECORDING,
    PAUSED,
}

enum class MapLayerMode {
    OFFLINE_CANVAS,
    STREET_MAP,
}

data class RoutePoint(
    val latitude: Double,
    val longitude: Double,
    val timestampMs: Long,
    val speedMs: Float?,
    val horizontalAccuracyMeters: Float?,
    val speedAccuracyMs: Float?,
    val altitudeMeters: Double?,
)

data class TripSummary(
    val id: Long,
    val title: String,
    val mode: MovementMode,
    val startTimeMs: Long,
    val endTimeMs: Long?,
    val totalDistanceMeters: Double,
    val avgSpeedMs: Float,
    val maxSpeedMs: Float,
    val movingTimeMs: Long,
    val stoppedTimeMs: Long,
    val totalDurationMs: Long,
    val elevationGainMeters: Double?,
    val elevationLossMeters: Double?,
    val pointCount: Int,
)

enum class HistoryDateFilter {
    ALL,
    TODAY,
    LAST_7_DAYS,
    LAST_30_DAYS,
}
