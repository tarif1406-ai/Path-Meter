package com.tarif.pathmeter.core.model

import androidx.annotation.StringRes
import com.example.R

enum class MovementMode(
    val id: String,
    @param:StringRes val labelRes: Int,
    val maxScaleKmh: Float,
    val majorStepKmh: Float,
    val defaultSpeedLimitKmh: Int,
    val maxReasonableSpeedMs: Float,
) {
    WALKING(
        id = "walking",
        labelRes = R.string.mode_walking,
        maxScaleKmh = 12f,
        majorStepKmh = 2f,
        defaultSpeedLimitKmh = 8,
        maxReasonableSpeedMs = 6f,
    ),
    RUNNING(
        id = "running",
        labelRes = R.string.mode_running,
        maxScaleKmh = 30f,
        majorStepKmh = 5f,
        defaultSpeedLimitKmh = 20,
        maxReasonableSpeedMs = 13f,
    ),
    CYCLING(
        id = "cycling",
        labelRes = R.string.mode_cycling,
        maxScaleKmh = 60f,
        majorStepKmh = 10f,
        defaultSpeedLimitKmh = 40,
        maxReasonableSpeedMs = 28f,
    ),
    MOTORCYCLE(
        id = "motorcycle",
        labelRes = R.string.mode_motorcycle,
        maxScaleKmh = 180f,
        majorStepKmh = 30f,
        defaultSpeedLimitKmh = 100,
        maxReasonableSpeedMs = 85f,
    ),
    CAR(
        id = "car",
        labelRes = R.string.mode_car,
        maxScaleKmh = 240f,
        majorStepKmh = 20f,
        defaultSpeedLimitKmh = 120,
        maxReasonableSpeedMs = 90f,
    ),
}
