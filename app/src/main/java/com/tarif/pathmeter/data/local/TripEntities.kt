package com.tarif.pathmeter.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val modeId: String,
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

@Entity(
    tableName = "route_points",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["tripId"])],
)
data class RoutePointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val tripId: Long,
    val sequenceIndex: Int,
    val latitude: Double,
    val longitude: Double,
    val timestampMs: Long,
    val speedMs: Float?,
    val horizontalAccuracyMeters: Float?,
    val speedAccuracyMs: Float?,
    val altitudeMeters: Double?,
    val startsNewSegment: Boolean,
)
