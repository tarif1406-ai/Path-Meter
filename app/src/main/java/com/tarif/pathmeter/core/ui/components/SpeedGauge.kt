package com.tarif.pathmeter.core.ui.components

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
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
    statusLabel: String,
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

    val limitFraction = (speedLimitKmh.toFloat() / mode.maxScaleKmh).coerceIn(0f, 1f)
    val isOverLimit = currentSpeedMs != null &&
        unit.convertFromMs(currentSpeedMs) > unit.convertFromKmh(speedLimitKmh.toFloat())
    val activeColor = if (isOverLimit) tokens.danger else accent
    val tickColor = colors.onSurfaceVariant.copy(alpha = 0.55f)
    val majorTickColor = colors.onSurface.copy(alpha = 0.85f)
    val trackColor = colors.surfaceContainerHigh
    val hairlineColor = tokens.hairline
    val tickTextStyle = TelemetryTextStyles.GaugeTick.copy(color = colors.onSurfaceVariant)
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

            // Ambient radial halo when a speed reading is active, subtle standby glow otherwise
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activeColor.copy(alpha = if (hasLiveReading) 0.14f else 0.06f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = radius * 0.92f,
                ),
                radius = radius * 0.92f,
                center = center,
            )

            // Subtle inner precision bezel rings
            drawCircle(
                color = hairlineColor,
                radius = radius * 0.72f,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
            drawCircle(
                color = activeColor.copy(alpha = if (hasLiveReading) 0.16f else 0.08f),
                radius = radius * 0.56f,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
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

            // Speed limit alert band along the outer rim
            val limitStart = startAngle + totalSweep * limitFraction
            val limitSweep = totalSweep * (1f - limitFraction)
            if (limitSweep > 2f) {
                val outerPad = strokeWidth * 0.72f
                val outerDiameter = arcDiameter + outerPad * 2f
                val outerTopLeft = Offset(
                    x = (size.width - outerDiameter) / 2f,
                    y = (size.height - outerDiameter) / 2f,
                )
                drawArc(
                    color = tokens.danger.copy(alpha = 0.55f),
                    startAngle = limitStart,
                    sweepAngle = limitSweep,
                    useCenter = false,
                    topLeft = outerTopLeft,
                    size = Size(outerDiameter, outerDiameter),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Active progress arc
            if (animatedFraction > 0.004f) {
                val sweepBrush = Brush.sweepGradient(
                    colors = listOf(accent.copy(alpha = 0.75f), activeColor),
                    center = center,
                )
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
            val majorCount = 6
            val minorPerMajor = 4
            val totalTicks = majorCount * minorPerMajor
            val labelRadius = radius - strokeWidth * 1.45f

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

            // Threshold marker notch
            val limitAngleRad = limitStart * PI / 180.0
            drawCircle(
                color = tokens.danger,
                radius = 4.dp.toPx(),
                center = Offset(
                    center.x + (cos(limitAngleRad) * (radius + strokeWidth * 0.72f)).toFloat(),
                    center.y + (sin(limitAngleRad) * (radius + strokeWidth * 0.72f)).toFloat(),
                ),
            )

            // ------------------------------------------------------------------
            // Analog Speedometer Needle (rotates smoothly with animatedFraction)
            // Drawn in the outer dial band so the center digital readout stays crisp.
            // ------------------------------------------------------------------
            val needleColor = if (isOverLimit) tokens.danger else Color.White
            val needleAlpha = if (hasLiveReading) 1f else 0.58f
            val needleTipX = center.x + radius + strokeWidth * 0.12f
            val needleBaseX = center.x + radius * 0.54f
            val shaftStartX = center.x + radius * 0.16f
            val needleHalfWidth = (strokeWidth * 0.24f).coerceAtLeast(3.dp.toPx())

            rotate(degrees = needleAngle, pivot = center) {
                // Faint radial guide connecting hub to outer blade for authentic analog feel
                drawLine(
                    color = activeColor.copy(alpha = if (hasLiveReading) 0.18f else 0.08f),
                    start = Offset(shaftStartX, center.y),
                    end = Offset(needleBaseX, center.y),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                // Soft glowing aura around the analog needle blade
                val glowPath = Path().apply {
                    moveTo(needleTipX + 2.dp.toPx(), center.y)
                    lineTo(needleBaseX - 3.dp.toPx(), center.y - needleHalfWidth * 1.65f)
                    lineTo(needleBaseX - 3.dp.toPx(), center.y + needleHalfWidth * 1.65f)
                    close()
                }
                drawPath(
                    path = glowPath,
                    color = activeColor.copy(alpha = if (hasLiveReading) 0.34f else 0.16f),
                )

                // Tapered precision analog needle blade
                val bladePath = Path().apply {
                    moveTo(needleTipX, center.y)
                    lineTo(needleBaseX, center.y - needleHalfWidth)
                    lineTo(needleBaseX + needleHalfWidth * 0.65f, center.y)
                    lineTo(needleBaseX, center.y + needleHalfWidth)
                    close()
                }
                drawPath(
                    path = bladePath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            activeColor.copy(alpha = needleAlpha * 0.9f),
                            needleColor.copy(alpha = needleAlpha),
                        ),
                        startX = needleBaseX,
                        endX = needleTipX,
                    ),
                )

                // Glowing tip beacon sliding right along the active speed arc
                drawCircle(
                    color = activeColor.copy(alpha = if (hasLiveReading) 0.50f else 0.25f),
                    radius = (strokeWidth * 0.44f).coerceAtLeast(6.dp.toPx()),
                    center = Offset(center.x + radius, center.y),
                )
                drawCircle(
                    color = needleColor.copy(alpha = needleAlpha),
                    radius = (strokeWidth * 0.18f).coerceAtLeast(2.5.dp.toPx()),
                    center = Offset(center.x + radius, center.y),
                )

                // Small crimson/cyan base cap anchoring needle to inner precision bezel
                drawCircle(
                    color = activeColor.copy(alpha = needleAlpha),
                    radius = 2.5.dp.toPx(),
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
                tint = activeColor.copy(alpha = 0.9f),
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
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}
