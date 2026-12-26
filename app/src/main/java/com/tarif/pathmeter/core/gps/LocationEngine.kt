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

interface LocationEngineListener {
    fun onGpsFix(fix: RawGpsFix)
    fun onSatelliteStatus(summary: SatelliteSummary)
    fun onProviderAvailabilityChanged(enabled: Boolean)
}

/**
 * Offline-first Android LocationManager (GPS_PROVIDER) and GnssStatus engine.
 * Never depends on Google Play Services or internet access — works in Airplane mode.
 */
class LocationEngine(
    private val context: Context,
) {
    private val locationManager: LocationManager? =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var listener: LocationEngineListener? = null
    private var activeProfile: GpsUpdateProfile? = null
    private var isRegistered = false

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (location.provider != LocationManager.GPS_PROVIDER) return
            listener?.onGpsFix(location.toRawGpsFix())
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
            val total = status.satelliteCount
            var usedCount = 0
            var cn0Sum = 0f
            var cn0Count = 0
            for (i in 0 until total) {
                val cn0 = status.getCn0DbHz(i)
                if (status.usedInFix(i)) {
                    usedCount += 1
                    if (cn0 > 0f) {
                        cn0Sum += cn0
                        cn0Count += 1
                    }
                }
            }
            val meanCn0 = if (cn0Count > 0) cn0Sum / cn0Count else null
            listener?.onSatelliteStatus(
                SatelliteSummary(
                    satellitesInView = total,
                    satellitesUsed = usedCount,
                    meanCn0DbHz = meanCn0,
                ),
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun start(
        profile: GpsUpdateProfile,
        engineListener: LocationEngineListener,
    ): Boolean {
        val manager = locationManager ?: return false
        if (!PermissionRequirements.hasFineLocation(context) &&
            !PermissionRequirements.hasCoarseLocation(context)
        ) {
            return false
        }

        // Skip re-registration if already running with identical profile & listener.
        if (isRegistered && activeProfile == profile && listener === engineListener) {
            return true
        }

        stop()
        listener = engineListener
        activeProfile = profile

        val gpsEnabled = runCatching {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }.getOrDefault(false)
        engineListener.onProviderAvailabilityChanged(gpsEnabled)

        if (!gpsEnabled) {
            return false
        }

        return runCatching {
            manager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                profile.minTimeMs,
                profile.minDistanceMeters,
                locationListener,
                Looper.getMainLooper(),
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.registerGnssStatusCallback(context.mainExecutor, gnssStatusCallback)
            } else {
                @Suppress("DEPRECATION")
                manager.registerGnssStatusCallback(gnssStatusCallback, mainHandler)
            }
            isRegistered = true
            true
        }.getOrElse {
            stop()
            false
        }
    }

    fun stop() {
        val manager = locationManager
        if (isRegistered && manager != null) {
            runCatching { manager.removeUpdates(locationListener) }
            runCatching { manager.unregisterGnssStatusCallback(gnssStatusCallback) }
        }
        isRegistered = false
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
        val hasSpeedAcc = hasSpeedAccuracy()
        return RawGpsFix(
            wallTimeMs = wallTime,
            elapsedRealtimeNanos = elapsedNanos,
            hasSpeed = hasSpeed(),
            speedMs = if (hasSpeed()) speed else null,
            hasAccuracy = hasAccuracy(),
            horizontalAccuracyMeters = if (hasAccuracy()) accuracy else null,
            hasSpeedAccuracy = hasSpeedAcc,
            speedAccuracyMs = if (hasSpeedAcc) speedAccuracyMetersPerSecond else null,
            hasAltitude = hasAltitude(),
            altitudeMeters = if (hasAltitude()) altitude else null,
            hasBearing = hasBearing(),
            bearingDegrees = if (hasBearing()) bearing else null,
        )
    }
}
