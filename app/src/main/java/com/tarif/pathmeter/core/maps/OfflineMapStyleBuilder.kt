package com.tarif.pathmeter.core.maps

import com.tarif.pathmeter.core.model.OfflineMapFormat
import com.tarif.pathmeter.core.model.OfflineMapRegionPack
import com.tarif.pathmeter.core.tracking.GeoMath
import com.tarif.pathmeter.core.tracking.TrackedPoint
import java.io.File
import java.util.Locale

/**
 * Pure Kotlin generator for strictly offline MapLibre Style JSON and GeoJSON route overlays.
 * Zero remote URLs, zero glyphs/sprite downloads, zero public tile scraping.
 */
object OfflineMapStyleBuilder {

    const val SOURCE_BASE_TILES = "pm-offline-tiles"
    const val SOURCE_ROUTE_HALO = "pm-route-halo"
    const val SOURCE_ROUTE_LINE = "pm-route-line"
    const val SOURCE_MARKERS = "pm-route-markers"
    const val SOURCE_LIVE_PUCK = "pm-live-puck"

    fun buildOfflineStyleJson(pack: OfflineMapRegionPack?): String {
        val usablePack = pack?.takeIf {
            it.filePath.isNotBlank() && File(it.filePath).exists()
        } ?: return buildAmoledEmptyStyleJson()

        val escapedPath = escapeJsonString(usablePack.filePath)
        val minZoom = usablePack.minZoom.coerceIn(0, 22)
        val maxZoom = usablePack.maxZoom.coerceIn(minZoom, 22)

        return when (usablePack.format) {
            OfflineMapFormat.MBTILES_RASTER -> """
                {
                  "version": 8,
                  "name": "Path Meter Offline Raster",
                  "sources": {
                    "$SOURCE_BASE_TILES": {
                      "type": "raster",
                      "url": "mbtiles://$escapedPath",
                      "tileSize": 256,
                      "minzoom": $minZoom,
                      "maxzoom": $maxZoom
                    }
                  },
                  "layers": [
                    {
                      "id": "pm-bg",
                      "type": "background",
                      "paint": { "background-color": "#05070B" }
                    },
                    {
                      "id": "pm-raster-layer",
                      "type": "raster",
                      "source": "$SOURCE_BASE_TILES",
                      "paint": {
                        "raster-brightness-max": 0.85,
                        "raster-saturation": -0.25,
                        "raster-contrast": 0.1
                      }
                    }
                  ]
                }
            """.trimIndent()

            OfflineMapFormat.MBTILES_VECTOR -> buildVectorStyleJson(
                sourceUrl = "mbtiles://$escapedPath",
                minZoom = minZoom,
                maxZoom = maxZoom,
                styleName = "Path Meter Offline Vector",
            )

            OfflineMapFormat.PMTILES -> buildVectorStyleJson(
                sourceUrl = "pmtiles://file://$escapedPath",
                minZoom = minZoom,
                maxZoom = maxZoom,
                styleName = "Path Meter Offline PMTiles",
            )
        }
    }

    fun buildAmoledEmptyStyleJson(): String = """
        {
          "version": 8,
          "name": "Path Meter Offline AMOLED Base",
          "sources": {},
          "layers": [
            {
              "id": "pm-bg",
              "type": "background",
              "paint": { "background-color": "#05070B" }
            }
          ]
        }
    """.trimIndent()

    /**
     * Generates a GeoJSON FeatureCollection containing a MultiLineString split cleanly
     * at every pause/resume break (`startsNewSegment`).
     */
    fun buildRouteGeoJson(points: List<TrackedPoint>): String {
        val segments = mutableListOf<MutableList<Pair<Double, Double>>>()
        points.forEachIndexed { index, tracked ->
            val p = tracked.routePoint
            if (!GeoMath.isValidCoordinate(p.latitude, p.longitude)) return@forEachIndexed
            if (index == 0 || tracked.startsNewSegment || segments.isEmpty()) {
                segments.add(mutableListOf())
            }
            segments.last().add(p.longitude to p.latitude)
        }
        val validSegments = segments.filter { it.size >= 2 }
        if (validSegments.isEmpty()) {
            return EMPTY_FEATURE_COLLECTION
        }
        val coordsJson = validSegments.joinToString(prefix = "[", postfix = "]") { seg ->
            seg.joinToString(prefix = "[", postfix = "]") { (lon, lat) ->
                "[${fmtCoord(lon)},${fmtCoord(lat)}]"
            }
        }
        return """
            {"type":"FeatureCollection","features":[{"type":"Feature","properties":{},"geometry":{"type":"MultiLineString","coordinates":$coordsJson}}]}
        """.trimIndent()
    }

    fun buildEndpointsGeoJson(
        points: List<TrackedPoint>,
        isCompleted: Boolean,
    ): String {
        val valid = points.filter {
            GeoMath.isValidCoordinate(it.routePoint.latitude, it.routePoint.longitude)
        }
        if (valid.isEmpty()) return EMPTY_FEATURE_COLLECTION
        val features = mutableListOf<String>()
        val start = valid.first().routePoint
        features.add(
            """{"type":"Feature","properties":{"kind":"start"},"geometry":{"type":"Point","coordinates":[${fmtCoord(start.longitude)},${fmtCoord(start.latitude)}]}}""",
        )
        if (isCompleted && valid.size >= 2) {
            val end = valid.last().routePoint
            features.add(
                """{"type":"Feature","properties":{"kind":"end"},"geometry":{"type":"Point","coordinates":[${fmtCoord(end.longitude)},${fmtCoord(end.latitude)}]}}""",
            )
        }
        return """{"type":"FeatureCollection","features":[${features.joinToString(",")}]}"""
    }

    fun buildLivePuckGeoJson(
        latitude: Double?,
        longitude: Double?,
    ): String {
        if (!GeoMath.isValidCoordinate(latitude, longitude)) return EMPTY_FEATURE_COLLECTION
        return """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{},"geometry":{"type":"Point","coordinates":[${fmtCoord(longitude!!)},${fmtCoord(latitude!!)}]}}]}"""
    }

    private fun buildVectorStyleJson(
        sourceUrl: String,
        minZoom: Int,
        maxZoom: Int,
        styleName: String,
    ): String = """
        {
          "version": 8,
          "name": "$styleName",
          "sources": {
            "$SOURCE_BASE_TILES": {
              "type": "vector",
              "url": "$sourceUrl",
              "minzoom": $minZoom,
              "maxzoom": $maxZoom
            }
          },
          "layers": [
            {
              "id": "pm-bg",
              "type": "background",
              "paint": { "background-color": "#06090F" }
            },
            {
              "id": "pm-water",
              "type": "fill",
              "source": "$SOURCE_BASE_TILES",
              "source-layer": "water",
              "paint": { "fill-color": "#0C2138" }
            },
            {
              "id": "pm-park",
              "type": "fill",
              "source": "$SOURCE_BASE_TILES",
              "source-layer": "park",
              "paint": { "fill-color": "#0D241C", "fill-opacity": 0.65 }
            },
            {
              "id": "pm-landuse",
              "type": "fill",
              "source": "$SOURCE_BASE_TILES",
              "source-layer": "landuse",
              "paint": { "fill-color": "#0E1522", "fill-opacity": 0.5 }
            },
            {
              "id": "pm-building",
              "type": "fill",
              "source": "$SOURCE_BASE_TILES",
              "source-layer": "building",
              "minzoom": 13,
              "paint": { "fill-color": "#141D2E" }
            },
            {
              "id": "pm-roads-minor",
              "type": "line",
              "source": "$SOURCE_BASE_TILES",
              "source-layer": "transportation",
              "paint": {
                "line-color": "#26344A",
                "line-width": 1.2
              }
            },
            {
              "id": "pm-roads-major",
              "type": "line",
              "source": "$SOURCE_BASE_TILES",
              "source-layer": "transportation",
              "filter": ["in", "class", "motorway", "trunk", "primary", "secondary"],
              "paint": {
                "line-color": "#3E5678",
                "line-width": 2.4
              }
            },
            {
              "id": "pm-boundary",
              "type": "line",
              "source": "$SOURCE_BASE_TILES",
              "source-layer": "boundary",
              "paint": {
                "line-color": "#2A3950",
                "line-width": 1.0,
                "line-dasharray": [3, 2]
              }
            }
          ]
        }
    """.trimIndent()

    private fun fmtCoord(value: Double): String = String.format(Locale.US, "%.7f", value)

    private fun escapeJsonString(input: String): String = input
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")

    private const val EMPTY_FEATURE_COLLECTION = """{"type":"FeatureCollection","features":[]}"""
}
