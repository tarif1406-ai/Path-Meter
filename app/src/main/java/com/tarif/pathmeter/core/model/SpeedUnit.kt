package com.tarif.pathmeter.core.model

import androidx.annotation.StringRes
import com.example.R
import java.util.Locale

enum class SpeedUnit(
    val id: String,
    @param:StringRes val labelRes: Int,
    val fromMetersPerSecond: Float,
    val fromKilometersPerHour: Float,
    val distanceUnitLabel: String,
    val distanceDivisorMeters: Double,
) {
    KMH(
        id = "kmh",
        labelRes = R.string.unit_kmh,
        fromMetersPerSecond = 3.6f,
        fromKilometersPerHour = 1.0f,
        distanceUnitLabel = "km",
        distanceDivisorMeters = 1000.0,
    ),
    MPH(
        id = "mph",
        labelRes = R.string.unit_mph,
        fromMetersPerSecond = 2.2369363f,
        fromKilometersPerHour = 0.6213712f,
        distanceUnitLabel = "mi",
        distanceDivisorMeters = 1609.344,
    ),
    MS(
        id = "ms",
        labelRes = R.string.unit_ms,
        fromMetersPerSecond = 1.0f,
        fromKilometersPerHour = 1f / 3.6f,
        distanceUnitLabel = "m",
        distanceDivisorMeters = 1.0,
    );

    fun convertFromMs(speedMs: Float): Float = speedMs * fromMetersPerSecond

    fun convertFromKmh(speedKmh: Float): Float = speedKmh * fromKilometersPerHour

    fun formatSpeed(speedMs: Float?): String {
        if (speedMs == null) return "--"
        val value = convertFromMs(speedMs)
        return when (this) {
            MS -> String.format(Locale.US, "%.1f", value)
            KMH, MPH -> if (value < 10f) {
                String.format(Locale.US, "%.1f", value)
            } else {
                String.format(Locale.US, "%.0f", value)
            }
        }
    }

    fun formatLimitFromKmh(limitKmh: Int): String {
        val converted = convertFromKmh(limitKmh.toFloat())
        return when (this) {
            MS -> String.format(Locale.US, "%.1f", converted)
            KMH, MPH -> String.format(Locale.US, "%.0f", converted)
        }
    }

    fun formatDistance(meters: Double?): String {
        if (meters == null) return "--"
        val converted = meters / distanceDivisorMeters
        return when (this) {
            MS -> String.format(Locale.US, "%.0f", converted)
            KMH, MPH -> String.format(Locale.US, "%.2f", converted)
        }
    }
}
