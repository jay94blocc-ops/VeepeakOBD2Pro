package com.veepeak.obd2pro.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.veepeak.obd2pro.ui.theme.AlertRed
import com.veepeak.obd2pro.ui.theme.ElectricCyan
import com.veepeak.obd2pro.ui.theme.SignalAmber
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-contrast automotive radial gauge rendered with Compose Canvas.
 * Supports an optional redline threshold for RPM/temperature warning zones.
 */
@Composable
fun RadialGaugeCard(
    title: String,
    value: Float,
    maxValue: Float,
    displayValue: String,
    unit: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    redlineStartRatio: Float? = null,
    accentColor: Color = ElectricCyan
) {
    val targetFraction = (value / maxValue).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "gaugeSweep"
    )

    val activeColor = when {
        redlineStartRatio != null && animatedFraction >= redlineStartRatio -> AlertRed
        redlineStartRatio != null && animatedFraction >= (redlineStartRatio - 0.12f) -> SignalAmber
        else -> accentColor
    }

    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)

    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = size.minDimension * 0.085f
                val inset = strokeWidth / 2f + 6f
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)

                val startAngle = 135f
                val totalSweep = 270f

                // Background track
                drawArc(
                    color = trackColor,
                    startAngle = startAngle,
                    sweepAngle = totalSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                // Optional redline warning zone on outer track
                if (redlineStartRatio != null) {
                    val redStart = startAngle + totalSweep * redlineStartRatio
                    val redSweep = totalSweep * (1f - redlineStartRatio)
                    drawArc(
                        color = AlertRed.copy(alpha = 0.35f),
                        startAngle = redStart,
                        sweepAngle = redSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                    )
                }

                // Active value sweep
                drawArc(
                    color = activeColor,
                    startAngle = startAngle,
                    sweepAngle = totalSweep * animatedFraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                // Major radial ticks
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerRadius = (size.minDimension / 2f) - strokeWidth - 10f
                val innerRadius = outerRadius - (size.minDimension * 0.045f)
                val tickCount = 10
                for (i in 0..tickCount) {
                    val angleDeg = startAngle + (totalSweep / tickCount) * i
                    val rad = angleDeg * (PI / 180.0)
                    val start = Offset(
                        x = center.x + (innerRadius * cos(rad)).toFloat(),
                        y = center.y + (innerRadius * sin(rad)).toFloat()
                    )
                    val end = Offset(
                        x = center.x + (outerRadius * cos(rad)).toFloat(),
                        y = center.y + (outerRadius * sin(rad)).toFloat()
                    )
                    drawLine(
                        color = tickColor,
                        start = start,
                        end = end,
                        strokeWidth = 2.5f,
                        cap = StrokeCap.Round
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = displayValue,
                    style = MaterialTheme.typography.displayMedium,
                    color = activeColor
                )
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}
