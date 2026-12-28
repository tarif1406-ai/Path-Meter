package com.tarif.pathmeter.data.repository

import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.model.OfflineMapRegionPack
import com.tarif.pathmeter.core.model.RoutePoint
import com.tarif.pathmeter.core.model.TripSummary
import com.tarif.pathmeter.core.tracking.LiveTrackSnapshot
import com.tarif.pathmeter.core.tracking.TrackedPoint
import com.tarif.pathmeter.data.local.RoutePointEntity
import com.tarif.pathmeter.data.local.TripDao
import com.tarif.pathmeter.data.local.TripEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

interface TripRepository {
    val trips: StateFlow<List<TripSummary>>
    suspend fun saveCompletedTrack(
        track: LiveTrackSnapshot,
        mode: MovementMode,
        endTimeMs: Long,
    ): Long?
    suspend fun getPointsForTrip(tripId: Long): List<TrackedPoint>
    suspend fun renameTrip(tripId: Long, newTitle: String)
    suspend fun deleteTrip(tripId: Long)
}

class RoomTripRepository(
    private val tripDao: TripDao,
) : TripRepository {

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val trips: StateFlow<List<TripSummary>> = tripDao.observeAllTrips()
        .map { entities -> entities.map { it.toSummary() } }
        .stateIn(
            scope = repoScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList(),
        )

    override suspend fun saveCompletedTrack(
        track: LiveTrackSnapshot,
        mode: MovementMode,
        endTimeMs: Long,
    ): Long? = withContext(Dispatchers.IO) {
        if (track.points.isEmpty() && track.totalDistanceMeters <= 0.0) {
            return@withContext null
        }
        val startTimeMs = track.points.firstOrNull()?.routePoint?.timestampMs
            ?: (endTimeMs - track.elapsedTimeMs).coerceAtLeast(0L)
        val defaultTitle = buildDefaultTitle(mode, startTimeMs)

        val avgSpeed = track.avgSpeedMs ?: if (track.movingTimeMs >= 1_000L && track.totalDistanceMeters > 0.0) {
            (track.totalDistanceMeters / (track.movingTimeMs / 1000.0)).toFloat()
        } else {
            0f
        }
        val tripEntity = TripEntity(
            title = defaultTitle,
            modeId = mode.id,
            startTimeMs = startTimeMs,
            endTimeMs = endTimeMs,
            totalDistanceMeters = track.totalDistanceMeters,
            avgSpeedMs = avgSpeed,
            maxSpeedMs = track.maxSpeedMs ?: 0f,
            movingTimeMs = track.movingTimeMs,
            stoppedTimeMs = track.stoppedTimeMs,
            totalDurationMs = track.elapsedTimeMs,
            elevationGainMeters = track.elevationGainMeters.takeIf { it > 0.0 },
            elevationLossMeters = track.elevationLossMeters.takeIf { it > 0.0 },
            pointCount = track.points.size,
        )
        val pointEntities = track.points.mapIndexed { idx, tracked ->
            val p = tracked.routePoint
            RoutePointEntity(
                tripId = 0L,
                sequenceIndex = idx,
                latitude = p.latitude,
                longitude = p.longitude,
                timestampMs = p.timestampMs,
                speedMs = p.speedMs,
                horizontalAccuracyMeters = p.horizontalAccuracyMeters,
                speedAccuracyMs = p.speedAccuracyMs,
                altitudeMeters = p.altitudeMeters,
                startsNewSegment = tracked.startsNewSegment,
            )
        }
        tripDao.insertTripWithPoints(tripEntity, pointEntities)
    }

    override suspend fun getPointsForTrip(tripId: Long): List<TrackedPoint> =
        withContext(Dispatchers.IO) {
            tripDao.getPointsForTrip(tripId).map { it.toTrackedPoint() }
        }

    override suspend fun renameTrip(tripId: Long, newTitle: String) =
        withContext(Dispatchers.IO) {
            val cleaned = newTitle.trim().take(60)
            if (cleaned.isNotEmpty()) {
                tripDao.renameTrip(tripId, cleaned)
            }
        }

    override suspend fun deleteTrip(tripId: Long) =
        withContext(Dispatchers.IO) {
            tripDao.deleteTripById(tripId)
        }

    private fun buildDefaultTitle(mode: MovementMode, startTimeMs: Long): String {
        val modeLabel = mode.name.lowercase(Locale.US)
            .replaceFirstChar { it.titlecase(Locale.US) }
        val dateLabel = SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(startTimeMs))
        return "$modeLabel · $dateLabel"
    }

    private fun TripEntity.toSummary(): TripSummary {
        val mode = MovementMode.entries.firstOrNull { it.id == modeId } ?: MovementMode.CAR
        return TripSummary(
            id = id,
            title = title,
            mode = mode,
            startTimeMs = startTimeMs,
            endTimeMs = endTimeMs,
            totalDistanceMeters = totalDistanceMeters,
            avgSpeedMs = avgSpeedMs,
            maxSpeedMs = maxSpeedMs,
            movingTimeMs = movingTimeMs,
            stoppedTimeMs = stoppedTimeMs,
            totalDurationMs = totalDurationMs,
            elevationGainMeters = elevationGainMeters,
            elevationLossMeters = elevationLossMeters,
            pointCount = pointCount,
        )
    }

    private fun RoutePointEntity.toTrackedPoint(): TrackedPoint = TrackedPoint(
        routePoint = RoutePoint(
            latitude = latitude,
            longitude = longitude,
            timestampMs = timestampMs,
            speedMs = speedMs,
            horizontalAccuracyMeters = horizontalAccuracyMeters,
            speedAccuracyMs = speedAccuracyMs,
            altitudeMeters = altitudeMeters,
        ),
        startsNewSegment = startsNewSegment,
    )
}

interface OfflineMapRepository {
    val regionPacks: StateFlow<List<OfflineMapRegionPack>>
    val selectedPackId: StateFlow<String?>
    suspend fun importPackFromUri(uri: android.net.Uri, displayNameHint: String): Result<OfflineMapRegionPack>
    fun selectPack(packId: String?)
    suspend fun deletePack(packId: String)
}
