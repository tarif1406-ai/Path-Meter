package com.tarif.pathmeter.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TripDao {
    @Query("SELECT * FROM trips ORDER BY startTimeMs DESC")
    fun observeAllTrips(): Flow<List<TripEntity>>

    @Query("SELECT * FROM route_points WHERE tripId = :tripId ORDER BY sequenceIndex ASC")
    suspend fun getPointsForTrip(tripId: Long): List<RoutePointEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrip(trip: TripEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPoints(points: List<RoutePointEntity>)

    @Query("UPDATE trips SET title = :title WHERE id = :tripId")
    suspend fun renameTrip(tripId: Long, title: String)

    @Query("DELETE FROM trips WHERE id = :tripId")
    suspend fun deleteTripById(tripId: Long)

    @Transaction
    suspend fun insertTripWithPoints(
        trip: TripEntity,
        points: List<RoutePointEntity>,
    ): Long {
        val tripId = insertTrip(trip)
        if (points.isNotEmpty()) {
            insertPoints(points.map { it.copy(tripId = tripId) })
        }
        return tripId
    }
}
