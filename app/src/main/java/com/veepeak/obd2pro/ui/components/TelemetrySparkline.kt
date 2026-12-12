package com.veepeak.obd2pro.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.veepeak.obd2pro.data.obd.ObdTelemetry
import com.veepeak.obd2pro.ui.theme.ElectricCyan
import com.veepeak.obd2pro.ui.theme.NominalGreen

/**
 * Rolling dual-series live telemetry sparkline chart rendered with Compose Canvas.
 * Overlays normalized Engine RPM (0-7000) and Vehicle Speed (0-220 km/h).
 */
@Composable
fun TelemetrySparklineCard(
    history: List<ObdTelemetry>,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.surfaceVariant

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Live Telemetry Trend",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(color = ElectricCyan, label = "RPM")
                    LegendDot(color = NominalGreen, label = "Speed")
                }
            }

            if (history.size < 2) {
                Text(
                    text = "Waiting for live OBD-II samples...",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                ) {
                    val width = size.width
                    val height = size.height
                    val topPad = 6f
                    val bottomPad = 6f
                    val usableHeight = (height - topPad - bottomPad).coerceAtLeast(1f)

                    // Horizontal reference gridlines (25%, 50%, 75%)
                    for (step in 1..3) {
                        val y = topPad + (usableHeight * step / 4f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(width, y),
                            strokeWidth = 1.5f
                        )
                    }

                    val stepX = width / (history.size - 1).coerceAtLeast(1)

                    fun buildPath(normalizedValue: (ObdTelemetry) -> Float): Path {
                        return Path().apply {
                            history.forEachIndexed { index, sample ->
                                val x = index * stepX
                                val norm = normalizedValue(sample).coerceIn(0f, 1f)
                                val y = topPad + usableHeight * (1f - norm)
                                if (index == 0) moveTo(x, y) else lineTo(x, y)
                            }
                        }
                    }

                    val rpmPath = buildPath { it.rpm / 7000f }
                    val speedPath = buildPath { it.speedKmh / 220f }

                    drawPath(
                        path = speedPath,
                        color = NominalGreen,
                        style = Stroke(
                            width = 4f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                    drawPath(
                        path = rpmPath,
                        color = ElectricCyan,
                        style = Stroke(
                            width = 4.5f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color = color, shape = CircleShape)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
