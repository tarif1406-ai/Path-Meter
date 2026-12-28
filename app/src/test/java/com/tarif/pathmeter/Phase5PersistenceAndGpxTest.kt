package com.tarif.pathmeter

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.tarif.pathmeter.core.export.GpxExporter
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.model.RecordingState
import com.tarif.pathmeter.core.model.RoutePoint
import com.tarif.pathmeter.core.model.TripSummary
import com.tarif.pathmeter.core.tracking.LiveTrackSnapshot
import com.tarif.pathmeter.core.tracking.TrackedPoint
import com.tarif.pathmeter.data.local.PathMeterDatabase
import com.tarif.pathmeter.data.local.RoutePointEntity
import com.tarif.pathmeter.data.local.TripDao
import com.tarif.pathmeter.data.local.TripEntity
import com.tarif.pathmeter.data.repository.RoomTripRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase5PersistenceAndGpxTest {

    private lateinit var database: PathMeterDatabase
    private lateinit var tripDao: TripDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, PathMeterDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tripDao = database.tripDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun gpxExporter_includesHeaderMetadataEscapedTitleAndUtcTime() {
        val trip = sampleTrip(
            id = 1L,
            title = """Morning & "Fast" <Ride> '1'""",
            startTimeMs = 1_700_000_000_000L, // 2023-11-14T22:13:20Z
        )
        val gpx = GpxExporter.buildGpx(
            trip = trip,
            points = listOf(
                TrackedPoint(
                    routePoint = RoutePoint(
                        latitude = 23.8103,
                        longitude = 90.4125,
                        timestampMs = 1_700_000_000_000L,
                        speedMs = 5.5f,
                        horizontalAccuracyMeters = 4.2f,
                        speedAccuracyMs = 0.4f,
                        altitudeMeters = 12.34,
                    ),
                    startsNewSegment = true,
                ),
            ),
            includeAccuracyExtensions = true,
        )

        assertTrue(gpx.startsWith("""<?xml version="1.0" encoding="UTF-8"?>"""))
        assertTrue(gpx.contains("""<gpx version="1.1""""))
        assertTrue(gpx.contains("<metadata>"))
        assertTrue(gpx.contains("<trk>"))
        assertTrue(gpx.contains("<name>Morning &amp; &quot;Fast&quot; &lt;Ride&gt; &apos;1&apos;</name>"))
        assertTrue(gpx.contains("<time>2023-11-14T22:13:20Z</time>"))
        assertTrue(gpx.contains("<ele>12.34</ele>"))
        assertTrue(gpx.contains("""lat="23.8103000" lon="90.4125000""""))
    }

    @Test
    fun gpxExporter_splitsTrackSegmentsOnStartsNewSegment() {
        val trip = sampleTrip(id = 2L, title = "Paused Ride", startTimeMs = 1_700_000_000_000L)
        val points = listOf(
            TrackedPoint(
                routePoint = RoutePoint(23.8100, 90.4100, 1_700_000_000_000L, 4.0f, 3.0f, 0.3f, 10.0),
                startsNewSegment = false,
            ),
            TrackedPoint(
                routePoint = RoutePoint(23.8110, 90.4110, 1_700_000_005_000L, 4.2f, 3.0f, 0.3f, 10.5),
                startsNewSegment = false,
            ),
            TrackedPoint(
                routePoint = RoutePoint(23.8200, 90.4200, 1_700_000_060_000L, 5.0f, 4.0f, 0.5f, 11.0),
                startsNewSegment = true,
            ),
        )

        val gpx = GpxExporter.buildGpx(trip, points, includeAccuracyExtensions = false)
        val openSegCount = Regex("<trkseg>").findAll(gpx).count()
        val closeSegCount = Regex("</trkseg>").findAll(gpx).count()
        assertEquals(2, openSegCount)
        assertEquals(2, closeSegCount)
    }

    @Test
    fun gpxExporter_respectsIncludeAccuracyExtensionsFlag() {
        val trip = sampleTrip(id = 3L, title = "Ext Check", startTimeMs = 1_700_000_000_000L)
        val points = listOf(
            TrackedPoint(
                routePoint = RoutePoint(23.8103, 90.4125, 1_700_000_000_000L, 6.25f, 3.5f, 0.25f, 15.0),
                startsNewSegment = true,
            ),
        )

        val withExt = GpxExporter.buildGpx(trip, points, includeAccuracyExtensions = true)
        assertTrue(withExt.contains("<extensions>"))
        assertTrue(withExt.contains("<pm:speed_ms>6.250</pm:speed_ms>"))
        assertTrue(withExt.contains("<pm:hacc_m>3.50</pm:hacc_m>"))
        assertTrue(withExt.contains("<pm:sacc_ms>0.250</pm:sacc_ms>"))

        val withoutExt = GpxExporter.buildGpx(trip, points, includeAccuracyExtensions = false)
        assertFalse(withoutExt.contains("<extensions>"))
        assertFalse(withoutExt.contains("<pm:speed_ms>"))
        assertFalse(withoutExt.contains("<pm:hacc_m>"))
        assertFalse(withoutExt.contains("<pm:sacc_ms>"))
    }

    @Test
    fun gpxExporter_suggestedFileNameSanitizesUnsafeCharacters() {
        val trip = sampleTrip(id = 4L, title = "Car · Dhaka/Airport: #1*?", startTimeMs = 1_700_000_000_000L)
        val fileName = GpxExporter.suggestedFileName(trip)
        assertTrue(fileName.endsWith(".gpx"))
        assertFalse(fileName.contains('/'))
        assertFalse(fileName.contains(':'))
        assertFalse(fileName.contains('*'))
        assertFalse(fileName.contains('?'))
        assertFalse(fileName.contains(' '))

        val blankTitleTrip = sampleTrip(id = 5L, title = "///", startTimeMs = 1_700_000_000_000L)
        assertEquals("path_meter_trip.gpx", GpxExporter.suggestedFileName(blankTitleTrip))
    }

    @Test
    fun tripDao_insertObserveNewestFirstAndPreservePointOrder() = runBlocking {
        val olderId = tripDao.insertTripWithPoints(
            trip = sampleTripEntity("Older Walk", "walking", 1_700_000_000_000L),
            points = listOf(samplePointEntity(seq = 0, lat = 23.8000), samplePointEntity(seq = 1, lat = 23.8010)),
        )
        val newerId = tripDao.insertTripWithPoints(
            trip = sampleTripEntity("Newer Drive", "car", 1_700_010_000_000L),
            points = listOf(
                samplePointEntity(seq = 0, lat = 23.9000),
                samplePointEntity(seq = 1, lat = 23.9050),
                samplePointEntity(seq = 2, lat = 23.9100),
            ),
        )

        val trips = tripDao.observeAllTrips().first()
        assertEquals(listOf(newerId, olderId), trips.map { it.id })

        val orderedPoints = tripDao.getPointsForTrip(newerId)
        assertEquals(3, orderedPoints.size)
        assertEquals(listOf(0, 1, 2), orderedPoints.map { it.sequenceIndex })
        assertEquals(23.9050, orderedPoints[1].latitude, 0.00001)
    }

    @Test
    fun tripDao_renameAndDeleteCascadesRoutePoints() = runBlocking {
        val tripId = tripDao.insertTripWithPoints(
            trip = sampleTripEntity("Initial Title", "cycling", 1_700_000_000_000L),
            points = listOf(samplePointEntity(seq = 0, lat = 23.8100), samplePointEntity(seq = 1, lat = 23.8120)),
        )

        tripDao.renameTrip(tripId, "Morning Lake Loop")
        assertEquals("Morning Lake Loop", tripDao.observeAllTrips().first().single().title)

        tripDao.deleteTripById(tripId)
        assertTrue(tripDao.observeAllTrips().first().isEmpty())
        assertTrue(tripDao.getPointsForTrip(tripId).isEmpty())
    }

    @Test
    fun roomTripRepository_saveCompletedTrackSkipsEmptyAndPersistsValidTrack() = runBlocking {
        val repo = RoomTripRepository(tripDao)

        val emptySnapshot = LiveTrackSnapshot(
            recordingState = RecordingState.IDLE,
            points = emptyList(),
            totalDistanceMeters = 0.0,
        )
        assertNull(repo.saveCompletedTrack(emptySnapshot, MovementMode.WALKING, 1_700_000_010_000L))

        val validPoints = listOf(
            TrackedPoint(
                routePoint = RoutePoint(23.8100, 90.4120, 1_700_000_000_000L, 12.0f, 3.0f, 0.4f, 10.0),
                startsNewSegment = true,
            ),
            TrackedPoint(
                routePoint = RoutePoint(23.8150, 90.4150, 1_700_000_045_000L, 14.5f, 3.5f, 0.5f, 14.0),
                startsNewSegment = false,
            ),
        )
        val validSnapshot = LiveTrackSnapshot(
            recordingState = RecordingState.IDLE,
            points = validPoints,
            totalDistanceMeters = 635.0,
            elapsedTimeMs = 45_000L,
            movingTimeMs = 40_000L,
            stoppedTimeMs = 5_000L,
            maxSpeedMs = 14.5f,
            avgSpeedMs = 13.2f,
            elevationGainMeters = 4.0,
            elevationLossMeters = 1.5,
            pointCount = 2,
            hasCompletedSession = true,
        )

        val savedId = repo.saveCompletedTrack(validSnapshot, MovementMode.MOTORCYCLE, 1_700_000_045_000L)
        assertNotNull(savedId)

        val storedTrips = tripDao.observeAllTrips().first()
        assertEquals(1, storedTrips.size)
        val saved = storedTrips.single()
        assertTrue(saved.title.startsWith("Motorcycle · "))
        assertEquals("motorcycle", saved.modeId)
        assertEquals(635.0, saved.totalDistanceMeters, 0.01)
        assertEquals(14.5f, saved.maxSpeedMs, 0.01f)
        assertEquals(13.2f, saved.avgSpeedMs, 0.01f)
        assertEquals(2, saved.pointCount)

        val reloadedPoints = repo.getPointsForTrip(savedId!!)
        assertEquals(2, reloadedPoints.size)
        assertTrue(reloadedPoints[0].startsNewSegment)
        assertFalse(reloadedPoints[1].startsNewSegment)
        assertEquals(14.5f, reloadedPoints[1].routePoint.speedMs!!, 0.01f)
    }

    private fun sampleTrip(id: Long, title: String, startTimeMs: Long): TripSummary = TripSummary(
        id = id,
        title = title,
        mode = MovementMode.CYCLING,
        startTimeMs = startTimeMs,
        endTimeMs = startTimeMs + 60_000L,
        totalDistanceMeters = 500.0,
        avgSpeedMs = 8.0f,
        maxSpeedMs = 11.0f,
        movingTimeMs = 55_000L,
        stoppedTimeMs = 5_000L,
        totalDurationMs = 60_000L,
        elevationGainMeters = 5.0,
        elevationLossMeters = 2.0,
        pointCount = 2,
    )

    private fun sampleTripEntity(title: String, modeId: String, startTimeMs: Long): TripEntity = TripEntity(
        title = title,
        modeId = modeId,
        startTimeMs = startTimeMs,
        endTimeMs = startTimeMs + 60_000L,
        totalDistanceMeters = 1000.0,
        avgSpeedMs = 10.0f,
        maxSpeedMs = 15.0f,
        movingTimeMs = 55_000L,
        stoppedTimeMs = 5_000L,
        totalDurationMs = 60_000L,
        elevationGainMeters = 6.0,
        elevationLossMeters = 3.0,
        pointCount = 2,
    )

    private fun samplePointEntity(seq: Int, lat: Double): RoutePointEntity = RoutePointEntity(
        tripId = 0L,
        sequenceIndex = seq,
        latitude = lat,
        longitude = 90.4125,
        timestampMs = 1_700_000_000_000L + (seq * 1_000L),
        speedMs = 5.0f,
        horizontalAccuracyMeters = 4.0f,
        speedAccuracyMs = 0.5f,
        altitudeMeters = 12.0,
        startsNewSegment = seq == 0,
    )
}
