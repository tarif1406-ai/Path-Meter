package com.tarif.pathmeter.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.model.SpeedUnit
import com.tarif.pathmeter.core.theme.PathMeterThemeTokens
import com.tarif.pathmeter.core.theme.TelemetryTextStyles
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun SpeedGauge(
    currentSpeedMs: Float?,
    mode: MovementMode,
    unit: SpeedUnit,
    speedLimitKmh: Int,
    modifier: Modifier = Modifier,
) {
    val accent = mode.accentColor()
    val colors = MaterialTheme.colorScheme
    val tokens = PathMeterThemeTokens.colors
    val textMeasurer = rememberTextMeasurer()
    val gaugeCd = stringResource(R.string.cd_speed_gauge)

    val maxScaleInUnit = unit.convertFromKmh(mode.maxScaleKmh)
    val speedInUnit = currentSpeedMs?.let { unit.convertFromMs(it).coerceAtLeast(0f) } ?: 0f
    val targetFraction = if (maxScaleInUnit > 0f && speedInUnit.isFinite()) {
        (speedInUnit / maxScaleInUnit).coerceIn(0f, 1f)
    } else {
        0f
    }
    // Natural automotive analog needle spring physics (smooth sweep with slight crisp damping).
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = 180f,
        ),
        label = "speed_gauge_fraction",
    )

    val isOverLimit = currentSpeedMs != null &&
        currentSpeedMs > (speedLimitKmh / 3.6f)
    val dangerProgress by animateFloatAsState(
        targetValue = if (isOverLimit) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "speed_gauge_danger_progress",
    )
    val activeColor by animateColorAsState(
        targetValue = if (isOverLimit) tokens.danger else accent,
        animationSpec = tween(durationMillis = 220),
        label = "speed_gauge_active_color",
    )
    val dangerPulse = if (isOverLimit) {
        val infiniteTransition = rememberInfiniteTransition(label = "speed_gauge_danger_pulse")
        val pulse by infiniteTransition.animateFloat(
            initialValue = 0.78f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 550),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "danger_pulse_alpha",
        )
        pulse
    } else {
        1f
    }

    val dangerTintBright = lerp(tokens.danger, Color.White, 0.32f)
    val tickColor = lerp(colors.onSurfaceVariant.copy(alpha = 0.55f), tokens.danger.copy(alpha = 0.75f), dangerProgress)
    val majorTickColor = lerp(colors.onSurface.copy(alpha = 0.9f), dangerTintBright, dangerProgress)
    val trackColor = lerp(colors.surfaceContainerHigh, tokens.danger.copy(alpha = 0.38f), dangerProgress)
    val hairlineColor = lerp(tokens.hairline, tokens.danger.copy(alpha = 0.65f), dangerProgress)
    val labelColor = lerp(colors.onSurfaceVariant, dangerTintBright, dangerProgress)

    val majorCount = if (mode.majorStepKmh > 0f) {
        (mode.maxScaleKmh / mode.majorStepKmh).roundToInt().coerceAtLeast(1)
    } else {
        6
    }
    val minorPerMajor = if (majorCount >= 10) 2 else 4
    val tickTextStyle = TelemetryTextStyles.GaugeTick.copy(
        color = labelColor,
        fontSize = if (majorCount >= 10) 9.sp else TelemetryTextStyles.GaugeTick.fontSize,
    )
    val hasLiveReading = currentSpeedMs != null

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .testTag("speed_gauge")
            .semantics { contentDescription = gaugeCd },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minSide = size.minDimension
            val strokeWidth = minSide * 0.055f
            val inset = strokeWidth * 1.1f
            val arcDiameter = minSide - inset * 2f
            val topLeft = Offset(
                x = (size.width - arcDiameter) / 2f,
                y = (size.height - arcDiameter) / 2f,
            )
            val arcSize = Size(arcDiameter, arcDiameter)
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = arcDiameter / 2f

            val startAngle = 140f
            val totalSweep = 260f
            val needleAngle = startAngle + totalSweep * animatedFraction

            // Full-meter ambient glow; floods the entire dial red when over speed limit.
            if (dangerProgress > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            tokens.danger.copy(alpha = 0.42f * dangerProgress * dangerPulse),
                            tokens.danger.copy(alpha = 0.24f * dangerProgress * dangerPulse),
                            tokens.danger.copy(alpha = 0.10f * dangerProgress * dangerPulse),
                        ),
                        center = center,
                        radius = minSide / 2f,
                    ),
                    radius = minSide / 2f,
                    center = center,
                )
                drawCircle(
                    color = tokens.danger.copy(alpha = 0.85f * dangerProgress * dangerPulse),
                    radius = (minSide / 2f) - 2.dp.toPx(),
                    center = center,
                    style = Stroke(width = 3.dp.toPx()),
                )
            } else {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            activeColor.copy(alpha = if (hasLiveReading) 0.15f else 0.07f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = radius * 0.92f,
                    ),
                    radius = radius * 0.92f,
                    center = center,
                )
            }

            // Subtle inner precision bezel rings
            drawCircle(
                color = hairlineColor,
                radius = radius * 0.70f,
                center = center,
                style = Stroke(width = if (isOverLimit) 1.5.dp.toPx() else 1.dp.toPx()),
            )
            drawCircle(
                color = activeColor.copy(
                    alpha = when {
                        isOverLimit -> 0.55f * dangerPulse
                        hasLiveReading -> 0.18f
                        else -> 0.10f
                    },
                ),
                radius = radius * 0.54f,
                center = center,
                style = Stroke(width = if (isOverLimit) 1.5.dp.toPx() else 1.dp.toPx()),
            )

            // Base track arc
            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            // Active progress arc
            if (animatedFraction > 0.004f) {
                val sweepBrush = if (isOverLimit) {
                    Brush.sweepGradient(
                        colors = listOf(tokens.danger.copy(alpha = 0.85f), dangerTintBright),
                        center = center,
                    )
                } else {
                    Brush.sweepGradient(
                        colors = listOf(accent.copy(alpha = 0.75f), activeColor),
                        center = center,
                    )
                }
                drawArc(
                    brush = sweepBrush,
                    startAngle = startAngle,
                    sweepAngle = totalSweep * animatedFraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }

            // Major and minor ticks derived cleanly from the movement mode scale
            val totalTicks = majorCount * minorPerMajor
            val labelRadius = if (majorCount >= 10) {
                radius - strokeWidth * 1.48f
            } else {
                radius - strokeWidth * 1.45f
            }

            for (i in 0..totalTicks) {
                val frac = i.toFloat() / totalTicks
                val angleDeg = startAngle + totalSweep * frac
                val angleRad = angleDeg * PI / 180.0
                val isMajor = i % minorPerMajor == 0
                val outerTickR = radius - strokeWidth * 0.62f
                val innerTickR = if (isMajor) radius - strokeWidth * 1.02f else radius - strokeWidth * 0.82f

                drawLine(
                    color = if (isMajor) majorTickColor else tickColor,
                    start = Offset(
                        center.x + (cos(angleRad) * innerTickR).toFloat(),
                        center.y + (sin(angleRad) * innerTickR).toFloat(),
                    ),
                    end = Offset(
                        center.x + (cos(angleRad) * outerTickR).toFloat(),
                        center.y + (sin(angleRad) * outerTickR).toFloat(),
                    ),
                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                if (isMajor) {
                    val tickVal = maxScaleInUnit * frac
                    val label = if (unit == SpeedUnit.MS && maxScaleInUnit < 15f) {
                        String.format(java.util.Locale.US, "%.1f", tickVal)
                    } else {
                        tickVal.roundToInt().toString()
                    }
                    val layout = textMeasurer.measure(label, style = tickTextStyle)
                    val lx = center.x + (cos(angleRad) * labelRadius).toFloat() - layout.size.width / 2f
                    val ly = center.y + (sin(angleRad) * labelRadius).toFloat() - layout.size.height / 2f
                    drawText(layout, topLeft = Offset(lx, ly))
                }
            }

            // ------------------------------------------------------------------
            // Ultra-Bright Floating Analog Needle (rotates with animatedFraction)
            // No thin connecting line from center hub; pure illuminated outer blade.
            // ------------------------------------------------------------------
            val needleColor = Color.White
            val needleGlowColor = if (isOverLimit) tokens.danger else activeColor
            val needleAlpha = if (hasLiveReading) 1f else 0.94f
            val needleTipX = center.x + radius + strokeWidth * 0.16f
            val needleBaseX = center.x + radius * 0.56f
            val needleHalfWidth = (strokeWidth * 0.25f).coerceAtLeast(3.2.dp.toPx())

            rotate(degrees = needleAngle, pivot = center) {
                // Wide soft outer halo around the needle blade
                val outerGlowPath = Path().apply {
                    moveTo(needleTipX + 4.dp.toPx(), center.y)
                    lineTo(needleBaseX - 5.dp.toPx(), center.y - needleHalfWidth * 2.25f)
                    lineTo(needleBaseX - 5.dp.toPx(), center.y + needleHalfWidth * 2.25f)
                    close()
                }
                drawPath(
                    path = outerGlowPath,
                    color = needleGlowColor.copy(alpha = if (hasLiveReading) 0.44f else 0.32f),
                )

                // Intense inner neon glow around the needle blade
                val innerGlowPath = Path().apply {
                    moveTo(needleTipX + 2.dp.toPx(), center.y)
                    lineTo(needleBaseX - 2.dp.toPx(), center.y - needleHalfWidth * 1.48f)
                    lineTo(needleBaseX - 2.dp.toPx(), center.y + needleHalfWidth * 1.48f)
                    close()
                }
                drawPath(
                    path = innerGlowPath,
                    color = needleGlowColor.copy(alpha = if (hasLiveReading) 0.72f else 0.55f),
                )

                // Tapered high-luminance analog needle blade
                val bladePath = Path().apply {
                    moveTo(needleTipX, center.y)
                    lineTo(needleBaseX, center.y - needleHalfWidth)
                    lineTo(needleBaseX + needleHalfWidth * 0.55f, center.y)
                    lineTo(needleBaseX, center.y + needleHalfWidth)
                    close()
                }
                drawPath(
                    path = bladePath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            lerp(needleGlowColor, Color.White, 0.35f).copy(alpha = needleAlpha),
                            needleColor.copy(alpha = needleAlpha),
                        ),
                        startX = needleBaseX,
                        endX = needleTipX,
                    ),
                )

                // Hot white spine highlight down the center of the blade for crisp brightness
                drawLine(
                    color = Color.White.copy(alpha = needleAlpha),
                    start = Offset(needleBaseX + needleHalfWidth * 0.6f, center.y),
                    end = Offset(needleTipX - 1.dp.toPx(), center.y),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                // Glowing layered tip beacon sliding along the speed arc
                drawCircle(
                    color = needleGlowColor.copy(alpha = if (hasLiveReading) 0.58f else 0.42f),
                    radius = (strokeWidth * 0.54f).coerceAtLeast(7.5.dp.toPx()),
                    center = Offset(center.x + radius, center.y),
                )
                drawCircle(
                    color = needleGlowColor.copy(alpha = 0.90f),
                    radius = (strokeWidth * 0.32f).coerceAtLeast(4.5.dp.toPx()),
                    center = Offset(center.x + radius, center.y),
                )
                drawCircle(
                    color = Color.White.copy(alpha = needleAlpha),
                    radius = (strokeWidth * 0.20f).coerceAtLeast(3.dp.toPx()),
                    center = Offset(center.x + radius, center.y),
                )

                // Bright luminous base cap anchoring blade to the outer dial band
                drawCircle(
                    color = needleGlowColor.copy(alpha = 0.70f),
                    radius = 4.2.dp.toPx(),
                    center = Offset(needleBaseX, center.y),
                )
                drawCircle(
                    color = Color.White.copy(alpha = needleAlpha),
                    radius = 2.2.dp.toPx(),
                    center = Offset(needleBaseX, center.y),
                )
            }
        }

        // Center digital readout
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            Icon(
                imageVector = mode.iconVector(),
                contentDescription = stringResource(R.string.cd_mode_icon),
                tint = if (isOverLimit) tokens.danger else activeColor.copy(alpha = 0.95f),
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = unit.formatSpeed(currentSpeedMs),
                style = TelemetryTextStyles.SpeedHero,
                color = if (isOverLimit) tokens.danger else colors.onBackground,
                modifier = Modifier.testTag("speed_hero_value"),
            )
            Text(
                text = stringResource(unit.labelRes).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = activeColor,
            )
        }
    }
}
