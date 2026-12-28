package com.tarif.pathmeter

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.tarif.pathmeter.core.maps.OfflineMapPackInspector
import com.tarif.pathmeter.core.maps.OfflineMapStyleBuilder
import com.tarif.pathmeter.core.model.OfflineMapFormat
import com.tarif.pathmeter.core.model.OfflineMapRegionPack
import com.tarif.pathmeter.core.model.RoutePoint
import com.tarif.pathmeter.core.tracking.TrackedPoint
import com.tarif.pathmeter.data.repository.FileOfflineMapRepository
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase6OfflineMapsTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = kotlin.io.path.createTempDirectory(prefix = "pathmeter_phase6_").toFile()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun styleBuilder_defaultAmoledStyleIsValidOfflineJson() {
        val json = OfflineMapStyleBuilder.buildOfflineStyleJson(null)
        assertFalse(json.contains("http://"))
        assertFalse(json.contains("https://"))
        val obj = JSONObject(json)
        assertEquals(8, obj.getInt("version"))
        assertTrue(obj.getJSONArray("layers").length() >= 1)
    }

    @Test
    fun styleBuilder_buildsRasterVectorAndPmtilesLocalStyles() {
        val rasterFile = File(tempDir, "dhaka.mbtiles").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val vectorFile = File(tempDir, "bd_vec.mbtiles").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val pmtilesFile = File(tempDir, "bd.pmtiles").apply { writeBytes("PMTiles0".toByteArray()) }

        val rasterStyle = OfflineMapStyleBuilder.buildOfflineStyleJson(
            samplePack("r1", rasterFile.absolutePath, OfflineMapFormat.MBTILES_RASTER),
        )
        assertFalse(rasterStyle.contains("http://"))
        assertFalse(rasterStyle.contains("https://"))
        val rasterJson = JSONObject(rasterStyle)
        assertEquals(
            "mbtiles://${rasterFile.absolutePath}",
            rasterJson.getJSONObject("sources")
                .getJSONObject(OfflineMapStyleBuilder.SOURCE_BASE_TILES)
                .getString("url"),
        )

        val vectorStyle = OfflineMapStyleBuilder.buildOfflineStyleJson(
            samplePack("v1", vectorFile.absolutePath, OfflineMapFormat.MBTILES_VECTOR),
        )
        val vectorJson = JSONObject(vectorStyle)
        assertEquals(
            "vector",
            vectorJson.getJSONObject("sources")
                .getJSONObject(OfflineMapStyleBuilder.SOURCE_BASE_TILES)
                .getString("type"),
        )
        assertTrue(vectorStyle.contains("transportation"))
        assertTrue(vectorStyle.contains("water"))

        val pmStyle = OfflineMapStyleBuilder.buildOfflineStyleJson(
            samplePack("p1", pmtilesFile.absolutePath, OfflineMapFormat.PMTILES),
        )
        val pmJson = JSONObject(pmStyle)
        assertEquals(
            "pmtiles://file://${pmtilesFile.absolutePath}",
            pmJson.getJSONObject("sources")
                .getJSONObject(OfflineMapStyleBuilder.SOURCE_BASE_TILES)
                .getString("url"),
        )
    }

    @Test
    fun styleBuilder_missingPackFileFallsBackToAmoledBase() {
        val missingPack = samplePack(
            id = "missing",
            filePath = File(tempDir, "does_not_exist.mbtiles").absolutePath,
            format = OfflineMapFormat.MBTILES_RASTER,
        )
        val json = OfflineMapStyleBuilder.buildOfflineStyleJson(missingPack)
        val obj = JSONObject(json)
        assertEquals(0, obj.getJSONObject("sources").length())
    }

    @Test
    fun styleBuilder_routeGeoJsonSplitsSegmentsAndSkipsInvalidPoints() {
        val points = listOf(
            TrackedPoint(routePoint(23.8100, 90.4100), startsNewSegment = true),
            TrackedPoint(routePoint(23.8110, 90.4110), startsNewSegment = false),
            TrackedPoint(routePoint(Double.NaN, 90.4120), startsNewSegment = false),
            // Single-point segment should be dropped from MultiLineString
            TrackedPoint(routePoint(23.8150, 90.4150), startsNewSegment = true),
            TrackedPoint(routePoint(23.8200, 90.4200), startsNewSegment = true),
            TrackedPoint(routePoint(23.8220, 90.4220), startsNewSegment = false),
        )

        val geoJson = JSONObject(OfflineMapStyleBuilder.buildRouteGeoJson(points))
        val features = geoJson.getJSONArray("features")
        assertEquals(1, features.length())
        val geometry = features.getJSONObject(0).getJSONObject("geometry")
        assertEquals("MultiLineString", geometry.getString("type"))
        val segments = geometry.getJSONArray("coordinates")
        assertEquals(2, segments.length())
        assertEquals(2, segments.getJSONArray(0).length())
        assertEquals(2, segments.getJSONArray(1).length())
    }

    @Test
    fun styleBuilder_endpointsAndLivePuckGeoJson() {
        val points = listOf(
            TrackedPoint(routePoint(23.8100, 90.4100), startsNewSegment = true),
            TrackedPoint(routePoint(23.8200, 90.4200), startsNewSegment = false),
        )
        val completed = JSONObject(OfflineMapStyleBuilder.buildEndpointsGeoJson(points, isCompleted = true))
        assertEquals(2, completed.getJSONArray("features").length())

        val live = JSONObject(OfflineMapStyleBuilder.buildEndpointsGeoJson(points, isCompleted = false))
        assertEquals(1, live.getJSONArray("features").length())

        val puck = JSONObject(OfflineMapStyleBuilder.buildLivePuckGeoJson(23.8103, 90.4125))
        assertEquals(1, puck.getJSONArray("features").length())

        val emptyPuck = JSONObject(OfflineMapStyleBuilder.buildLivePuckGeoJson(Double.NaN, 90.0))
        assertEquals(0, emptyPuck.getJSONArray("features").length())
    }

    @Test
    fun inspector_parseBoundsValidatesRangesAndOrdering() {
        val valid = OfflineMapPackInspector.parseBounds("90.30, 23.70, 90.50, 23.90")
        assertNotNull(valid)
        assertEquals(90.30, valid!!.minLon, 0.0001)
        assertEquals(23.90, valid.maxLat, 0.0001)

        assertNull(OfflineMapPackInspector.parseBounds("90.50,23.70,90.30,23.90")) // inverted lon
        assertNull(OfflineMapPackInspector.parseBounds("90.30,95.0,90.50,96.0")) // out-of-range lat
        assertNull(OfflineMapPackInspector.parseBounds("bad,data,here"))
        assertNull(OfflineMapPackInspector.parseBounds(null))
    }

    @Test
    fun inspector_validatesPmtilesHeader() {
        val valid = File(tempDir, "sample.pmtiles").apply {
            writeBytes("PMTiles\u0003\u0000\u0000".toByteArray(Charsets.US_ASCII))
        }
        val invalid = File(tempDir, "fake.pmtiles").apply {
            writeBytes("NOT_PMTILES_DATA".toByteArray(Charsets.US_ASCII))
        }
        assertTrue(OfflineMapPackInspector.isValidPmtilesHeader(valid))
        assertFalse(OfflineMapPackInspector.isValidPmtilesHeader(invalid))
    }

    @Test
    fun inspector_readsRealSqliteMbtilesMetadataAndRejectsInvalidSqlite() {
        val validRaster = createTestMbtiles(
            name = "dhaka_raster.mbtiles",
            title = "Dhaka Metro",
            format = "png",
            bounds = "90.30,23.68,90.52,23.90",
            minZoom = "8",
            maxZoom = "15",
            includeTilesTable = true,
        )
        val rasterInfo = OfflineMapPackInspector.inspectFile(validRaster, validRaster.name).getOrThrow()
        assertEquals("Dhaka Metro", rasterInfo.name)
        assertEquals(OfflineMapFormat.MBTILES_RASTER, rasterInfo.format)
        assertEquals(8, rasterInfo.minZoom)
        assertEquals(15, rasterInfo.maxZoom)
        assertEquals(90.30, rasterInfo.bounds.minLon, 0.0001)

        val validVector = createTestMbtiles(
            name = "bd_vector.mbtiles",
            title = "Bangladesh Roads",
            format = "pbf",
            bounds = "88.0,20.7,92.7,26.6",
            minZoom = "4",
            maxZoom = "14",
            includeTilesTable = true,
        )
        val vectorInfo = OfflineMapPackInspector.inspectFile(validVector, validVector.name).getOrThrow()
        assertEquals(OfflineMapFormat.MBTILES_VECTOR, vectorInfo.format)
        assertEquals("Bangladesh Roads", vectorInfo.name)

        val invalidSqlite = createTestMbtiles(
            name = "not_tiles.mbtiles",
            title = "Bad DB",
            format = "png",
            bounds = null,
            minZoom = "0",
            maxZoom = "10",
            includeTilesTable = false,
        )
        assertTrue(OfflineMapPackInspector.inspectFile(invalidSqlite, invalidSqlite.name).isFailure)
    }

    @Test
    fun fileOfflineMapRepository_persistsReloadsSelectsAndDeletesPacks() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repoDir = File(tempDir, "repo_store")
        val file1 = File(repoDir, "p1.mbtiles").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        val file2 = File(repoDir, "p2.pmtiles").apply {
            writeBytes("PMTiles12345".toByteArray(Charsets.US_ASCII))
        }

        val repo = FileOfflineMapRepository(context, baseDirOverride = repoDir)
        repo.registerExistingPackForTest(samplePack("p1", file1.absolutePath, OfflineMapFormat.MBTILES_RASTER))
        repo.registerExistingPackForTest(samplePack("p2", file2.absolutePath, OfflineMapFormat.PMTILES))
        repo.selectPack("p2")

        // Reload fresh repository instance from disk registry
        val reloaded = FileOfflineMapRepository(context, baseDirOverride = repoDir)
        assertEquals(2, reloaded.regionPacks.value.size)
        assertEquals("p2", reloaded.selectedPackId.value)

        // Delete active pack -> file deleted and selection falls back to p1
        reloaded.deletePack("p2")
        assertFalse(file2.exists())
        assertEquals(1, reloaded.regionPacks.value.size)
        assertEquals("p1", reloaded.selectedPackId.value)
    }

    private fun createTestMbtiles(
        name: String,
        title: String,
        format: String,
        bounds: String?,
        minZoom: String,
        maxZoom: String,
        includeTilesTable: Boolean,
    ): File {
        val file = File(tempDir, name)
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            db.execSQL("CREATE TABLE metadata (name TEXT, value TEXT)")
            db.execSQL("INSERT INTO metadata VALUES ('name', ?)", arrayOf(title))
            db.execSQL("INSERT INTO metadata VALUES ('format', ?)", arrayOf(format))
            if (bounds != null) {
                db.execSQL("INSERT INTO metadata VALUES ('bounds', ?)", arrayOf(bounds))
            }
            db.execSQL("INSERT INTO metadata VALUES ('minzoom', ?)", arrayOf(minZoom))
            db.execSQL("INSERT INTO metadata VALUES ('maxzoom', ?)", arrayOf(maxZoom))
            if (includeTilesTable) {
                db.execSQL("CREATE TABLE tiles (zoom_level INTEGER, tile_column INTEGER, tile_row INTEGER, tile_data BLOB)")
            }
        } finally {
            db.close()
        }
        return file
    }

    private fun samplePack(
        id: String,
        filePath: String,
        format: OfflineMapFormat,
    ): OfflineMapRegionPack = OfflineMapRegionPack(
        id = id,
        name = "Pack $id",
        sizeBytes = 1024L,
        downloadedAtMs = 1_700_000_000_000L,
        minLat = 23.70,
        minLon = 90.30,
        maxLat = 23.90,
        maxLon = 90.50,
        filePath = filePath,
        format = format,
        minZoom = 8,
        maxZoom = 16,
        attribution = "© OpenStreetMap contributors",
    )

    private fun routePoint(lat: Double, lon: Double): RoutePoint = RoutePoint(
        latitude = lat,
        longitude = lon,
        timestampMs = 1_700_000_000_000L,
        speedMs = 5.0f,
        horizontalAccuracyMeters = 4.0f,
        speedAccuracyMs = 0.5f,
        altitudeMeters = 10.0,
    )
}
