package com.tarif.pathmeter.core.maps

import android.database.sqlite.SQLiteDatabase
import com.tarif.pathmeter.core.model.OfflineMapFormat
import java.io.File
import java.util.Locale

data class MapBounds(
    val minLon: Double,
    val minLat: Double,
    val maxLon: Double,
    val maxLat: Double,
)

data class InspectedMapPack(
    val name: String,
    val format: OfflineMapFormat,
    val bounds: MapBounds,
    val minZoom: Int,
    val maxZoom: Int,
    val attribution: String?,
)

/**
 * Inspects local MBTiles (SQLite) and PMTiles archive files completely offline.
 * Never touches the network or requests broad storage permissions.
 */
object OfflineMapPackInspector {

    private val WORLD_BOUNDS = MapBounds(
        minLon = -180.0,
        minLat = -85.0,
        maxLon = 180.0,
        maxLat = 85.0,
    )

    private val PMTILES_MAGIC = "PMTiles".toByteArray(Charsets.US_ASCII)

    fun inspectFile(
        file: File,
        displayNameHint: String,
    ): Result<InspectedMapPack> {
        if (!file.exists() || file.length() <= 0L) {
            return Result.failure(IllegalArgumentException("Map pack file is empty or missing."))
        }
        val lowerHint = displayNameHint.lowercase(Locale.US)
        return when {
            lowerHint.endsWith(".pmtiles") || isValidPmtilesHeader(file) -> {
                inspectPmtilesFile(file, displayNameHint)
            }
            else -> {
                inspectMbtilesFile(file, displayNameHint)
            }
        }
    }

    fun inspectPmtilesFile(
        file: File,
        displayNameHint: String,
    ): Result<InspectedMapPack> {
        if (!isValidPmtilesHeader(file)) {
            return Result.failure(IllegalArgumentException("Invalid PMTiles archive header."))
        }
        val cleanedName = displayNameHint
            .substringBeforeLast('.')
            .replace('_', ' ')
            .trim()
            .ifBlank { "Offline PMTiles Pack" }
        return Result.success(
            InspectedMapPack(
                name = cleanedName,
                format = OfflineMapFormat.PMTILES,
                bounds = WORLD_BOUNDS,
                minZoom = 0,
                maxZoom = 18,
                attribution = "© OpenStreetMap contributors",
            ),
        )
    }

    fun inspectMbtilesFile(
        file: File,
        displayNameHint: String,
    ): Result<InspectedMapPack> {
        return runCatching {
            val db = SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            )
            try {
                val meta = mutableMapOf<String, String>()
                db.rawQuery("SELECT name, value FROM metadata", null).use { cursor ->
                    val nameIdx = cursor.getColumnIndexOrThrow("name")
                    val valIdx = cursor.getColumnIndexOrThrow("value")
                    while (cursor.moveToNext()) {
                        val k = cursor.getString(nameIdx)?.lowercase(Locale.US) ?: continue
                        val v = cursor.getString(valIdx) ?: continue
                        meta[k] = v
                    }
                }
                // Verify the required tiles table exists so random SQLite files are rejected cleanly.
                db.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type IN ('table','view') AND name='tiles' LIMIT 1",
                    null,
                ).use { cursor ->
                    require(cursor.moveToFirst()) {
                        "File is not a valid MBTiles archive (missing 'tiles' table)."
                    }
                }

                val formatRaw = meta["format"]?.lowercase(Locale.US).orEmpty()
                val format = if (formatRaw == "pbf" || formatRaw == "mvt") {
                    OfflineMapFormat.MBTILES_VECTOR
                } else {
                    OfflineMapFormat.MBTILES_RASTER
                }
                val parsedName = meta["name"]?.trim().takeIf { !it.isNullOrEmpty() }
                    ?: displayNameHint.substringBeforeLast('.').replace('_', ' ').trim()
                        .ifBlank { "Offline MBTiles Pack" }
                val bounds = parseBounds(meta["bounds"]) ?: WORLD_BOUNDS
                val minZoom = meta["minzoom"]?.toIntOrNull()?.coerceIn(0, 22) ?: 0
                val maxZoom = meta["maxzoom"]?.toIntOrNull()?.coerceIn(minZoom, 22) ?: 18
                val attribution = meta["attribution"]?.trim()?.takeIf { it.isNotEmpty() }
                    ?: "© OpenStreetMap contributors"

                InspectedMapPack(
                    name = parsedName,
                    format = format,
                    bounds = bounds,
                    minZoom = minZoom,
                    maxZoom = maxZoom,
                    attribution = attribution,
                )
            } finally {
                db.close()
            }
        }
    }

    fun isValidPmtilesHeader(file: File): Boolean {
        if (!file.exists() || file.length() < PMTILES_MAGIC.size) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(PMTILES_MAGIC.size)
                val read = input.read(header)
                read == PMTILES_MAGIC.size && header.contentEquals(PMTILES_MAGIC)
            }
        }.getOrDefault(false)
    }

    fun parseBounds(raw: String?): MapBounds? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split(',').mapNotNull { it.trim().toDoubleOrNull() }
        if (parts.size != 4) return null
        val (minLon, minLat, maxLon, maxLat) = parts
        if (!minLon.isFinite() || !minLat.isFinite() || !maxLon.isFinite() || !maxLat.isFinite()) {
            return null
        }
        if (minLon !in -180.0..180.0 || maxLon !in -180.0..180.0) return null
        if (minLat !in -90.0..90.0 || maxLat !in -90.0..90.0) return null
        if (maxLon <= minLon || maxLat <= minLat) return null
        return MapBounds(
            minLon = minLon,
            minLat = minLat,
            maxLon = maxLon,
            maxLat = maxLat,
        )
    }
}
