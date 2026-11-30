package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.DateUtils
import com.example.ui.components.InteractiveStepBarChart
import com.example.ui.components.MetricTrendAreaChart
import com.example.ui.theme.LocalFitnessColors
import com.example.viewmodel.StatsRange
import com.example.viewmodel.StepTrackerUiState
import java.text.NumberFormat
import java.util.Locale

private enum class TrendMetric(val label: String) {
    DISTANCE("Distance (km)"),
    CALORIES("Calories (kcal)")
}

@Composable
fun StatisticsScreen(
    uiState: StepTrackerUiState,
    modifier: Modifier = Modifier
) {
    val fitnessColors = LocalFitnessColors.current
    val numberFormat = NumberFormat.getIntegerInstance(Locale.getDefault())

    var selectedRange by rememberSaveable { mutableStateOf(StatsRange.WEEK) }
    var selectedTrend by rememberSaveable { mutableStateOf(TrendMetric.DISTANCE) }

    val activePeriod = when (selectedRange) {
        StatsRange.WEEK -> uiState.last7DaysStats
        StatsRange.MONTH -> uiState.last30DaysStats
        StatsRange.YEAR -> uiState.last12MonthsStats
    }

    var selectedBarIndex by rememberSaveable(selectedRange) {
        mutableIntStateOf((activePeriod.points.lastIndex).coerceAtLeast(0))
    }

    LaunchedEffect(activePeriod.points.size) {
        if (selectedBarIndex !in activePeriod.points.indices && activePeriod.points.isNotEmpty()) {
            selectedBarIndex = activePeriod.points.lastIndex
        }
    }

    val selectedPoint = activePeriod.points.getOrNull(selectedBarIndex)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "PERFORMANCE ANALYTICS",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Statistics",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // Range Selector: 7 Days | 30 Days | 12 Months
            item {
                SegmentedPeriodControl(
                    options = StatsRange.entries.map { it.label },
                    selectedIndex = StatsRange.entries.indexOf(selectedRange),
                    onSelect = { selectedRange = StatsRange.entries[it] },
                    testTagPrefix = "stats_range"
                )
            }

            // Interactive Bar Chart Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        // Selected Bar Inspector Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(
                                    text = selectedPoint?.detailTitle ?: "Steps",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${numberFormat.format(selectedPoint?.steps ?: 0L)} steps",
                                    style = MaterialTheme.typography.displaySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("stats_selected_steps_value")
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = String.format(
                                            Locale.getDefault(),
                                            "%.2f km",
                                            selectedPoint?.distanceKm ?: 0.0
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = fitnessColors.distanceAccent
                                    )
                                    Text(
                                        text = String.format(
                                            Locale.getDefault(),
                                            "%.0f kcal",
                                            selectedPoint?.caloriesKcal ?: 0.0
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = fitnessColors.calorieAccent
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        InteractiveStepBarChart(
                            points = activePeriod.points,
                            selectedIndex = selectedBarIndex,
                            onSelectIndex = { selectedBarIndex = it },
                            showGoalLine = selectedRange != StatsRange.YEAR
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = if (selectedRange != StatsRange.YEAR) {
                                "Tap any bar to inspect • Dashed gold line marks your daily target"
                            } else {
                                "Tap any month bar to inspect monthly step totals"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Key KPI Grid (2 x 2)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatsKpiCard(
                            icon = Icons.Rounded.AutoGraph,
                            accent = fitnessColors.stepAccent,
                            title = if (selectedRange == StatsRange.YEAR) "Monthly Avg" else "Daily Average",
                            value = numberFormat.format(activePeriod.averageSteps),
                            subtitle = "Total: ${numberFormat.format(activePeriod.totalSteps)}",
                            modifier = Modifier.weight(1f)
                        )
                        StatsKpiCard(
                            icon = Icons.Rounded.TaskAlt,
                            accent = fitnessColors.distanceAccent,
                            title = "Goal Hit Rate",
                            value = "${activePeriod.goalCompletionRatePercent}%",
                            subtitle = "${String.format(Locale.getDefault(), "%.1f km", activePeriod.totalDistanceKm)} total",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatsKpiCard(
                            icon = Icons.Rounded.EmojiEvents,
                            accent = fitnessColors.goldAccent,
                            title = "All-Time Best",
                            value = uiState.allTimeBestDay?.let { numberFormat.format(it.steps) } ?: "0",
                            subtitle = uiState.allTimeBestDay?.let { DateUtils.formatMonthDay(it.date) } ?: "No records yet",
                            modifier = Modifier.weight(1f)
                        )
                        StatsKpiCard(
                            icon = Icons.Rounded.Whatshot,
                            accent = fitnessColors.calorieAccent,
                            title = "Streaks",
                            value = "${uiState.currentStreakDays}d active",
                            subtitle = "Longest: ${uiState.longestStreakDays} days",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Secondary Distance & Calories Trend Curve Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Output Trends",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TrendMetric.entries.forEach { metric ->
                                    val isSelected = metric == selectedTrend
                                    val accent = if (metric == TrendMetric.DISTANCE) {
                                        fitnessColors.distanceAccent
                                    } else {
                                        fitnessColors.calorieAccent
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(
                                                if (isSelected) accent.copy(alpha = 0.18f)
                                                else MaterialTheme.colorScheme.surfaceContainer
                                            )
                                            .clickable { selectedTrend = metric }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                            .testTag("trend_toggle_${metric.name.lowercase(Locale.US)}")
                                    ) {
                                        Text(
                                            text = if (metric == TrendMetric.DISTANCE) "km" else "kcal",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        val summaryText = if (selectedTrend == TrendMetric.DISTANCE) {
                            String.format(
                                Locale.getDefault(),
                                "Total Distance: %.2f km • Active Time: %s",
                                activePeriod.totalDistanceKm,
                                DateUtils.formatDuration(activePeriod.totalDurationSeconds)
                            )
                        } else {
                            String.format(
                                Locale.getDefault(),
                                "Total Calories Burned: %.0f kcal",
                                activePeriod.totalCaloriesKcal
                            )
                        }
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        val values = activePeriod.points.map {
                            if (selectedTrend == TrendMetric.DISTANCE) it.distanceKm else it.caloriesKcal
                        }
                        val labels = activePeriod.points.map { it.shortLabel }
                        val lineColor = if (selectedTrend == TrendMetric.DISTANCE) {
                            fitnessColors.distanceAccent
                        } else {
                            fitnessColors.calorieAccent
                        }

                        MetricTrendAreaChart(
                            values = values,
                            labels = labels,
                            lineColor = lineColor
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun StatsKpiCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(accent.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
