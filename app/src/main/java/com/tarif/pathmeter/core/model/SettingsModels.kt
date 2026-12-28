package com.tarif.pathmeter.core.model

data class AppSettings(
    val speedUnit: SpeedUnit = SpeedUnit.KMH,
    val defaultMode: MovementMode = MovementMode.CAR,
    val speedLimitKmhByMode: Map<MovementMode, Int> = MovementMode.entries.associateWith {
        it.defaultSpeedLimitKmh
    },
    val soundAlertEnabled: Boolean = true,
    val vibrationAlertEnabled: Boolean = true,
    val voiceAnnouncementEnabled: Boolean = false,
    val signalLostAlertEnabled: Boolean = true,
    val pureAmoledDarkTheme: Boolean = true,
    val keepScreenAlwaysOn: Boolean = false,
    val gpsUpdateProfile: GpsUpdateProfile = GpsUpdateProfile.HIGH_ACCURACY,
    val includeAccuracyInGpx: Boolean = true,
) {
    fun speedLimitKmhFor(mode: MovementMode): Int =
        speedLimitKmhByMode[mode] ?: mode.defaultSpeedLimitKmh
}

enum class OfflineMapFormat(val id: String, val badgeLabel: String) {
    MBTILES_RASTER("mbtiles_raster", "MBTILES · RASTER"),
    MBTILES_VECTOR("mbtiles_vector", "MBTILES · VECTOR"),
    PMTILES("pmtiles", "PMTILES"),
}

data class OfflineMapRegionPack(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val downloadedAtMs: Long,
    val minLat: Double,
    val minLon: Double,
    val maxLat: Double,
    val maxLon: Double,
    val filePath: String = "",
    val format: OfflineMapFormat = OfflineMapFormat.MBTILES_RASTER,
    val minZoom: Int = 0,
    val maxZoom: Int = 18,
    val attribution: String? = null,
) {
    val hasValidBounds: Boolean
        get() = maxLat > minLat &&
            maxLon > minLon &&
            minLat in -90.0..90.0 &&
            maxLat in -90.0..90.0 &&
            minLon in -180.0..180.0 &&
            maxLon in -180.0..180.0

    val centerLat: Double get() = (minLat + maxLat) / 2.0
    val centerLon: Double get() = (minLon + maxLon) / 2.0
}
