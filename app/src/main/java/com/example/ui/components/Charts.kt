package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalFitnessColors
import com.example.viewmodel.ChartDataPoint
import kotlin.math.max

/**
 * Interactive animated Bar Chart with dashed goal reference line and tap-to-inspect selection.
 */
@Composable
fun InteractiveStepBarChart(
    points: List<ChartDataPoint>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    showGoalLine: Boolean,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return

    val fitnessColors = LocalFitnessColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val goldColor = fitnessColors.goldAccent
    val gridColor = fitnessColors.chartGrid
    val trackColor = fitnessColors.ringTrack
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    var revealTarget by remember(points) { mutableFloatStateOf(0f) }
    LaunchedEffect(points) { revealTarget = 1f }
    val animProgress by animateFloatAsState(
        targetValue = revealTarget,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "bar_chart_reveal"
    )

    val goalValue = points.lastOrNull()?.goal?.toLong()?.coerceAtLeast(1L) ?: 10_000L
    val maxStepsInData = points.maxOfOrNull { it.steps } ?: 0L
    val yAxisMax = max(
        maxStepsInData.toFloat(),
        if (showGoalLine) goalValue.toFloat() * 1.15f else 1_000f
    ).coerceAtLeast(1_000f)

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .testTag("statistics_bar_chart")
                .pointerInput(points) {
                    detectTapGestures { tapOffset ->
                        val slotWidth = size.width.toFloat() / points.size.coerceAtLeast(1)
                        val tapped = (tapOffset.x / slotWidth).toInt().coerceIn(0, points.lastIndex)
                        onSelectIndex(tapped)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val topPad = 14.dp.toPx()
                val bottomPad = 8.dp.toPx()
                val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                // Horizontal subtle grid lines (3 lines)
                for (i in 0..2) {
                    val y = topPad + (chartHeight * i / 2f)
                    drawLine(
                        color = gridColor.copy(alpha = 0.55f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Goal target dashed line
                if (showGoalLine) {
                    val goalRatio = (goalValue.toFloat() / yAxisMax).coerceIn(0f, 1f)
                    val goalY = topPad + chartHeight * (1f - goalRatio)
                    drawLine(
                        color = goldColor.copy(alpha = 0.7f),
                        start = Offset(0f, goalY),
                        end = Offset(size.width, goalY),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                    )
                }

                val slotWidth = size.width / points.size.coerceAtLeast(1)
                val barWidth = (slotWidth * (if (points.size > 15) 0.58f else 0.46f))
                    .coerceIn(4.dp.toPx(), 28.dp.toPx())
                val cornerPx = (barWidth / 2f).coerceAtMost(8.dp.toPx())

                points.forEachIndexed { index, point ->
                    val centerX = slotWidth * index + slotWidth / 2f
                    val left = centerX - barWidth / 2f

                    // Subtle empty slot pill
                    drawRoundRect(
                        color = trackColor.copy(alpha = 0.35f),
                        topLeft = Offset(left, topPad),
                        size = Size(barWidth, chartHeight),
                        cornerRadius = CornerRadius(cornerPx, cornerPx)
                    )

                    if (point.steps > 0L) {
                        val heightFraction = (point.steps.toFloat() / yAxisMax).coerceIn(0f, 1f) * animProgress
                        val barH = (chartHeight * heightFraction).coerceAtLeast(6.dp.toPx())
                        val barTop = topPad + chartHeight - barH

                        val isSelected = index == selectedIndex
                        val metGoal = point.goal > 0 && point.steps >= point.goal
                        val brush = when {
                            isSelected -> Brush.verticalGradient(
                                colors = listOf(
                                    if (metGoal) goldColor else primaryColor,
                                    primaryColor
                                ),
                                startY = barTop,
                                endY = topPad + chartHeight
                            )
                            metGoal -> Brush.verticalGradient(
                                colors = listOf(primaryColor, primaryColor.copy(alpha = 0.65f)),
                                startY = barTop,
                                endY = topPad + chartHeight
                            )
                            else -> Brush.verticalGradient(
                                colors = listOf(
                                    tertiaryColor.copy(alpha = 0.85f),
                                    tertiaryColor.copy(alpha = 0.45f)
                                ),
                                startY = barTop,
                                endY = topPad + chartHeight
                            )
                        }

                        drawRoundRect(
                            brush = brush,
                            topLeft = Offset(left, barTop),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(cornerPx, cornerPx)
                        )

                        if (isSelected) {
                            drawCircle(
                                color = if (metGoal) goldColor else primaryColor,
                                radius = 3.5.dp.toPx(),
                                center = Offset(centerX, (barTop - 7.dp.toPx()).coerceAtLeast(4.dp.toPx()))
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // X-axis labels (intelligently thinned when 30 bars are displayed)
        val labelStep = when {
            points.size <= 12 -> 1
            else -> 5
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEachIndexed { index, point ->
                val showLabel = index % labelStep == 0 || index == points.lastIndex
                val isSelected = index == selectedIndex
                Text(
                    text = if (showLabel) point.shortLabel else "",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) primaryColor else labelColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * Smooth area trend chart for Distance (km) or Calories (kcal).
 */
@Composable
fun MetricTrendAreaChart(
    values: List<Double>,
    labels: List<String>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    if (values.isEmpty()) return
    val gridColor = LocalFitnessColors.current.chartGrid
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    var revealTarget by remember(values) { mutableFloatStateOf(0f) }
    LaunchedEffect(values) { revealTarget = 1f }
    val animProgress by animateFloatAsState(
        targetValue = revealTarget,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "area_chart_reveal"
    )

    val maxVal = (values.maxOrNull() ?: 0.0).coerceAtLeast(0.5)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val padTop = 14.dp.toPx()
            val padBottom = 10.dp.toPx()
            val padHoriz = 8.dp.toPx()
            val usableW = (size.width - padHoriz * 2f).coerceAtLeast(1f)
            val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)

            for (i in 0..2) {
                val y = padTop + usableH * i / 2f
                drawLine(
                    color = gridColor.copy(alpha = 0.45f),
                    start = Offset(padHoriz, y),
                    end = Offset(size.width - padHoriz, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val stepX = if (values.size > 1) usableW / (values.size - 1) else 0f
            val coords = values.mapIndexed { idx, value ->
                val x = padHoriz + idx * stepX
                val ratio = ((value / maxVal).toFloat() * animProgress).coerceIn(0f, 1f)
                val y = padTop + usableH * (1f - ratio)
                Offset(x, y)
            }

            if (coords.size >= 2) {
                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 0 until coords.lastIndex) {
                        val p0 = coords[i]
                        val p1 = coords[i + 1]
                        val midX = (p0.x + p1.x) / 2f
                        cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                    }
                }

                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(coords.last().x, padTop + usableH)
                    lineTo(coords.first().x, padTop + usableH)
                    close()
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            lineColor.copy(alpha = 0.28f),
                            lineColor.copy(alpha = 0.01f)
                        ),
                        startY = padTop,
                        endY = padTop + usableH
                    )
                )

                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(
                        width = 2.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                if (coords.size <= 12) {
                    coords.forEach { pt ->
                        drawCircle(
                            color = lineColor,
                            radius = 3.5.dp.toPx(),
                            center = pt
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        val labelStep = if (labels.size <= 12) 1 else 5
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            labels.forEachIndexed { idx, label ->
                val show = idx % labelStep == 0 || idx == labels.lastIndex
                Text(
                    text = if (show) label else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Compact 7-day sparkline bar card preview used on the Home dashboard.
 */
@Composable
fun MiniWeeklySparkBars(
    points: List<ChartDataPoint>,
    modifier: Modifier = Modifier
) {
    val fitnessColors = LocalFitnessColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = fitnessColors.ringTrack
    val goldColor = fitnessColors.goldAccent
    val maxVal = max(
        points.maxOfOrNull { it.steps } ?: 0L,
        points.lastOrNull()?.goal?.toLong() ?: 10_000L
    ).coerceAtLeast(1_000L)

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        points.forEach { point ->
            val ratio = (point.steps.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
            val metGoal = point.goal > 0 && point.steps >= point.goal
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    val barW = size.width.coerceAtMost(14.dp.toPx())
                    val left = (size.width - barW) / 2f
                    val radius = barW / 2f

                    drawRoundRect(
                        color = trackColor.copy(alpha = 0.55f),
                        topLeft = Offset(left, 0f),
                        size = Size(barW, size.height),
                        cornerRadius = CornerRadius(radius, radius)
                    )

                    if (point.steps > 0L) {
                        val h = (size.height * ratio).coerceAtLeast(6.dp.toPx())
                        drawRoundRect(
                            color = when {
                                point.isCurrentPeriod -> primaryColor
                                metGoal -> goldColor
                                else -> primaryColor.copy(alpha = 0.5f)
                            },
                            topLeft = Offset(left, size.height - h),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(radius, radius)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = point.shortLabel.take(1),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (point.isCurrentPeriod) FontWeight.Bold else FontWeight.Medium,
                    color = if (point.isCurrentPeriod) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
