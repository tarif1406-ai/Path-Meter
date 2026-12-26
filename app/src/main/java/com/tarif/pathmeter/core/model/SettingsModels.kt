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

data class OfflineMapRegionPack(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val downloadedAtMs: Long,
    val minLat: Double,
    val minLon: Double,
    val maxLat: Double,
    val maxLon: Double,
)
