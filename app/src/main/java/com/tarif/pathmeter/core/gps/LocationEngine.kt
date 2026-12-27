package com.tarif.pathmeter.core.gps

import android.annotation.SuppressLint
import android.content.Context
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.tarif.pathmeter.core.model.GpsUpdateProfile
import com.tarif.pathmeter.core.permission.PermissionRequirements

data class SatelliteSummary(
    val satellitesInView: Int,
    val satellitesUsed: Int,
    val meanCn0DbHz: Float?,
)

enum class LocationEngineStartResult {
    STARTED,
    PERMISSION_MISSING,
    PRECISE_PERMISSION_REQUIRED,
    PROVIDER_DISABLED,
    FAILED,
}

interface LocationEngineListener {
    fun onGpsFix(fix: RawGpsFix)
    fun onSatelliteStatus(summary: SatelliteSummary)
    fun onProviderAvailabilityChanged(enabled: Boolean)
}

/**
 * Offline-first Android LocationManager (GPS_PROVIDER) and GnssStatus engine.
 * Never invokes listener callbacks synchronously inside start()/stop() to prevent re-entrancy loops.
 * Works completely offline (including Airplane mode).
 */
class LocationEngine(
    private val context: Context,
) {
    private val locationManager: LocationManager? =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var listener: LocationEngineListener? = null
    private var activeProfile: GpsUpdateProfile? = null
    private var isLocationRegistered = false
    private var isGnssRegistered = false

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (location.provider != LocationManager.GPS_PROVIDER) return
            val fix = runCatching { location.toRawGpsFix() }.getOrNull() ?: return
            listener?.onGpsFix(fix)
        }

        override fun onProviderEnabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER) {
                listener?.onProviderAvailabilityChanged(true)
            }
        }

        override fun onProviderDisabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER) {
                listener?.onProviderAvailabilityChanged(false)
            }
        }

        @Deprecated("Deprecated in API 29")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
            // Ignored on modern Android; freshness is tracked via monotonic elapsedRealtimeNanos.
        }
    }

    private val gnssStatusCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            val summary = runCatching {
                val total = status.satelliteCount
                var usedCount = 0
                var cn0Sum = 0f
                var cn0Count = 0
                for (i in 0 until total) {
                    val cn0 = status.getCn0DbHz(i)
                    if (status.usedInFix(i)) {
                        usedCount += 1
                        if (cn0.isFinite() && cn0 > 0f) {
                            cn0Sum += cn0
                            cn0Count += 1
                        }
                    }
                }
                val meanCn0 = if (cn0Count > 0) cn0Sum / cn0Count else null
                SatelliteSummary(
                    satellitesInView = total,
                    satellitesUsed = usedCount,
                    meanCn0DbHz = meanCn0,
                )
            }.getOrNull() ?: return
            listener?.onSatelliteStatus(summary)
        }
    }

    @SuppressLint("MissingPermission")
    fun start(
        profile: GpsUpdateProfile,
        engineListener: LocationEngineListener,
    ): LocationEngineStartResult {
        val manager = locationManager ?: return LocationEngineStartResult.FAILED
        if (!PermissionRequirements.hasFineLocation(context)) {
            stop()
            return if (PermissionRequirements.hasCoarseLocation(context)) {
                LocationEngineStartResult.PRECISE_PERMISSION_REQUIRED
            } else {
                LocationEngineStartResult.PERMISSION_MISSING
            }
        }

        val gpsEnabled = isProviderEnabled()
        if (!gpsEnabled) {
            stop()
            return LocationEngineStartResult.PROVIDER_DISABLED
        }

        // Skip re-registration if already running with identical profile & listener.
        if (isLocationRegistered && activeProfile == profile && listener === engineListener) {
            return LocationEngineStartResult.STARTED
        }

        stop()
        listener = engineListener
        activeProfile = profile

        return try {
            manager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                profile.minTimeMs,
                profile.minDistanceMeters,
                locationListener,
                Looper.getMainLooper(),
            )
            isLocationRegistered = true

            // Register GnssStatus independently so a device quirk here never kills speed updates.
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    manager.registerGnssStatusCallback(context.mainExecutor, gnssStatusCallback)
                } else {
                    @Suppress("DEPRECATION")
                    manager.registerGnssStatusCallback(gnssStatusCallback, mainHandler)
                }
                isGnssRegistered = true
            }
            LocationEngineStartResult.STARTED
        } catch (_: SecurityException) {
            stop()
            LocationEngineStartResult.PERMISSION_MISSING
        } catch (_: IllegalArgumentException) {
            stop()
            LocationEngineStartResult.PROVIDER_DISABLED
        } catch (_: Throwable) {
            stop()
            LocationEngineStartResult.FAILED
        }
    }

    fun isRunning(): Boolean = isLocationRegistered

    fun stop() {
        val manager = locationManager
        if (manager != null) {
            if (isLocationRegistered) {
                runCatching { manager.removeUpdates(locationListener) }
            }
            if (isGnssRegistered) {
                runCatching { manager.unregisterGnssStatusCallback(gnssStatusCallback) }
            }
        }
        isLocationRegistered = false
        isGnssRegistered = false
        activeProfile = null
        listener = null
    }

    fun isProviderEnabled(): Boolean {
        val manager = locationManager ?: return false
        return runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }
            .getOrDefault(false)
    }

    private fun Location.toRawGpsFix(): RawGpsFix {
        val elapsedNanos = if (elapsedRealtimeNanos > 0L) {
            elapsedRealtimeNanos
        } else {
            SystemClock.elapsedRealtimeNanos()
        }
        val wallTime = if (time > 0L) time else System.currentTimeMillis()
        val hasSpeedFlag = hasSpeed() && speed.isFinite() && speed >= 0f
        val hasAccFlag = hasAccuracy() && accuracy.isFinite() && accuracy >= 0f
        val hasSpeedAccFlag = hasSpeedAccuracy() &&
            speedAccuracyMetersPerSecond.isFinite() &&
            speedAccuracyMetersPerSecond >= 0f
        val hasAltFlag = hasAltitude() && altitude.isFinite()
        val hasBearingFlag = hasBearing() && bearing.isFinite()

        val hasValidCoord = latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0

        return RawGpsFix(
            wallTimeMs = wallTime,
            elapsedRealtimeNanos = elapsedNanos,
            hasSpeed = hasSpeedFlag,
            speedMs = if (hasSpeedFlag) speed else null,
            hasAccuracy = hasAccFlag,
            horizontalAccuracyMeters = if (hasAccFlag) accuracy else null,
            hasSpeedAccuracy = hasSpeedAccFlag,
            speedAccuracyMs = if (hasSpeedAccFlag) speedAccuracyMetersPerSecond else null,
            hasAltitude = hasAltFlag,
            altitudeMeters = if (hasAltFlag) altitude else null,
            hasBearing = hasBearingFlag,
            bearingDegrees = if (hasBearingFlag) bearing else null,
            latitude = if (hasValidCoord) latitude else null,
            longitude = if (hasValidCoord) longitude else null,
        )
    }
}
