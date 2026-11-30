package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.GpsRouteFilter
import com.example.domain.GpsSignalQuality
import com.example.ui.theme.LocalFitnessColors
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max

/**
 * 100% offline vector GPS Route Map rendered natively with Jetpack Compose Canvas.
 * Projects real latitude/longitude points using cosine-corrected meter coordinates with
 * topographic grid, start/live markers, scale bar, and live GPS accuracy HUD.
 */
@Composable
fun GpsRouteMapCanvas(
    coordinates: List<Pair<Double, Double>>,
    isLiveSession: Boolean,
    signalQuality: GpsSignalQuality,
    accuracyMeters: Float?,
    modifier: Modifier = Modifier
) {
    val fitnessColors = LocalFitnessColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val goldColor = fitnessColors.goldAccent
    val gridColor = fitnessColors.chartGrid
    val mapBg = MaterialTheme.colorScheme.surfaceContainer

    val pulseRadiusFactor = if (isLiveSession) {
        val transition = rememberInfiniteTransition(label = "gps_live_pulse")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 2.15f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200),
                repeatMode = RepeatMode.Reverse
            ),
            label = "gps_halo"
        )
        value
    } else {
        1f
    }

    // Compute approximate bounding span in meters for scale bar readout
    val spanMeters = computeRouteSpanMeters(coordinates)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(mapBg)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f),
                shape = MaterialTheme.shapes.extraLarge
            )
            .testTag("gps_route_map_canvas")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle radial tactical map atmosphere
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.07f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = size.maxDimension * 0.65f
                )
            )

            // Crisp topographic grid
            val gridCols = 6
            val gridRows = 4
            for (c in 1 until gridCols) {
                val x = size.width * c / gridCols
                drawLine(
                    color = gridColor.copy(alpha = 0.45f),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.dp.toPx()
                )
            }
            for (r in 1 until gridRows) {
                val y = size.height * r / gridRows
                drawLine(
                    color = gridColor.copy(alpha = 0.45f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            if (coordinates.isEmpty()) {
                // Centered subtle radar rings while awaiting GPS lock / start
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseR = size.minDimension * 0.16f
                for (i in 1..3) {
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.18f / i),
                        radius = baseR * i,
                        center = center,
                        style = Stroke(
                            width = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                        )
                    )
                }
                if (isLiveSession) {
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.25f),
                        radius = 11.dp.toPx() * pulseRadiusFactor,
                        center = center
                    )
                    drawCircle(
                        color = primaryColor,
                        radius = 6.dp.toPx(),
                        center = center
                    )
                }
            } else {
                // Cosine-corrected equirectangular projection into local meters
                val refLat = coordinates.map { it.first }.average()
                val cosLat = cos(Math.toRadians(refLat)).coerceAtLeast(0.1)
                val projected = coordinates.map { (lat, lng) ->
                    val x = (lng * cosLat)
                    val y = -lat // North is up
                    x to y
                }

                val minX = projected.minOf { it.first }
                val maxX = projected.maxOf { it.first }
                val minY = projected.minOf { it.second }
                val maxY = projected.maxOf { it.second }

                val pad = 34.dp.toPx()
                val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
                val usableH = (size.height - pad * 2f).coerceAtLeast(1f)

                val rangeX = (maxX - minX).coerceAtLeast(0.00015)
                val rangeY = (maxY - minY).coerceAtLeast(0.00015)
                val scale = minOf(usableW / rangeX.toFloat(), usableH / rangeY.toFloat())

                val drawnW = (rangeX * scale).toFloat()
                val drawnH = (rangeY * scale).toFloat()
                val offsetX = (size.width - drawnW) / 2f
                val offsetY = (size.height - drawnH) / 2f

                val screenPts = projected.map { (px, py) ->
                    Offset(
                        x = offsetX + ((px - minX) * scale).toFloat(),
                        y = offsetY + ((py - minY) * scale).toFloat()
                    )
                }

                if (screenPts.size >= 2) {
                    val path = Path().apply {
                        moveTo(screenPts.first().x, screenPts.first().y)
                        for (i in 1 until screenPts.size) {
                            lineTo(screenPts[i].x, screenPts[i].y)
                        }
                    }

                    // Route outer glow
                    drawPath(
                        path = path,
                        brush = Brush.linearGradient(
                            colors = listOf(primaryColor.copy(alpha = 0.28f), tertiaryColor.copy(alpha = 0.28f))
                        ),
                        style = Stroke(
                            width = 11.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    // Crisp main GPS route polyline
                    drawPath(
                        path = path,
                        brush = Brush.linearGradient(
                            colors = listOf(primaryColor, tertiaryColor)
                        ),
                        style = Stroke(
                            width = 4.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                // Start point marker
                val startPt = screenPts.first()
                drawCircle(color = Color.White, radius = 7.dp.toPx(), center = startPt)
                drawCircle(color = primaryColor, radius = 4.5.dp.toPx(), center = startPt)

                // Current / End point marker
                val endPt = screenPts.last()
                if (isLiveSession) {
                    drawCircle(
                        color = tertiaryColor.copy(alpha = 0.25f),
                        radius = 10.dp.toPx() * pulseRadiusFactor,
                        center = endPt
                    )
                    drawCircle(color = Color.White, radius = 7.5.dp.toPx(), center = endPt)
                    drawCircle(color = tertiaryColor, radius = 5.dp.toPx(), center = endPt)
                } else if (screenPts.size >= 2) {
                    drawCircle(color = Color.White, radius = 7.dp.toPx(), center = endPt)
                    drawCircle(color = goldColor, radius = 4.5.dp.toPx(), center = endPt)
                }
            }
        }

        // Top-left GPS Accuracy & Signal HUD
        if (isLiveSession || signalQuality != GpsSignalQuality.OFF) {
            val (gpsIcon, gpsColor) = when (signalQuality) {
                GpsSignalQuality.EXCELLENT, GpsSignalQuality.GOOD -> Icons.Rounded.GpsFixed to fitnessColors.stepAccent
                GpsSignalQuality.FAIR, GpsSignalQuality.SEARCHING -> Icons.Rounded.GpsNotFixed to fitnessColors.calorieAccent
                GpsSignalQuality.WEAK -> Icons.Rounded.GpsNotFixed to MaterialTheme.colorScheme.error
                GpsSignalQuality.OFF -> Icons.Rounded.GpsOff to MaterialTheme.colorScheme.onSurfaceVariant
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp),
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = gpsIcon,
                        contentDescription = "GPS accuracy",
                        tint = gpsColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (accuracyMeters != null) {
                            "${signalQuality.label} • ±${String.format(Locale.getDefault(), "%.0f", accuracyMeters)}m"
                        } else {
                            signalQuality.label
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = gpsColor
                    )
                }
            }
        }

        // Top-right Compass North Badge
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Explore,
                    contentDescription = "North orientation",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "N",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Bottom overlay: scale & point count or waiting hint
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
            ) {
                Text(
                    text = when {
                        coordinates.isEmpty() && isLiveSession -> "Waiting for GPS route lock..."
                        coordinates.isEmpty() -> "Start a walk to record your offline GPS route"
                        spanMeters >= 1000.0 -> String.format(Locale.getDefault(), "Span: %.2f km • %d pts", spanMeters / 1000.0, coordinates.size)
                        else -> String.format(Locale.getDefault(), "Span: %.0f m • %d pts", spanMeters, coordinates.size)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

private fun computeRouteSpanMeters(coordinates: List<Pair<Double, Double>>): Double {
    if (coordinates.size < 2) return 0.0
    val minLat = coordinates.minOf { it.first }
    val maxLat = coordinates.maxOf { it.first }
    val minLng = coordinates.minOf { it.second }
    val maxLng = coordinates.maxOf { it.second }
    val ns = GpsRouteFilter.distanceMetersBetween(minLat, minLng, maxLat, minLng)
    val ew = GpsRouteFilter.distanceMetersBetween(minLat, minLng, minLat, maxLng)
    return max(ns, ew)
}
