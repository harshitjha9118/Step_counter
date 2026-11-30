package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DailyStepEntity
import com.example.domain.DateUtils
import com.example.ui.theme.LocalFitnessColors
import com.example.viewmodel.HistoryTab
import com.example.viewmodel.MonthlyHistorySummary
import com.example.viewmodel.StepTrackerUiState
import com.example.viewmodel.WeeklyHistorySummary
import java.text.NumberFormat
import java.util.Locale

@Composable
fun HistoryScreen(
    uiState: StepTrackerUiState,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableStateOf(HistoryTab.DAILY) }
    var expandedWeekKey by rememberSaveable { mutableStateOf<String?>(null) }
    val numberFormat = NumberFormat.getIntegerInstance(Locale.getDefault())

    val hasAnyStepData = uiState.dailyHistory.any { it.steps > 0L }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item {
                Column {
                    Text(
                        text = "WALKING LOG",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "History",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // Segmented Tab Switcher (Daily / Weekly / Monthly)
            item {
                SegmentedPeriodControl(
                    options = HistoryTab.entries.map { it.label },
                    selectedIndex = HistoryTab.entries.indexOf(selectedTab),
                    onSelect = { selectedTab = HistoryTab.entries[it] },
                    testTagPrefix = "history_tab"
                )
            }

            // Lifetime Summary Ribbon
            if (hasAnyStepData) {
                item {
                    val totalSteps = uiState.dailyHistory.sumOf { it.steps }
                    val totalKm = uiState.dailyHistory.sumOf { it.distanceKm }
                    val totalKcal = uiState.dailyHistory.sumOf { it.caloriesKcal }
                    val activeDays = uiState.dailyHistory.count { it.steps > 0L }
                    HistorySummaryRibbon(
                        totalSteps = numberFormat.format(totalSteps),
                        totalKm = String.format(Locale.getDefault(), "%.1f km", totalKm),
                        totalKcal = String.format(Locale.getDefault(), "%.0f kcal", totalKcal),
                        activeDays = "$activeDays ${if (activeDays == 1) "day" else "days"}"
                    )
                }
            }

            if (!hasAnyStepData) {
                item {
                    EmptyHistoryIllustrationCard()
                }
            } else {
                when (selectedTab) {
                    HistoryTab.DAILY -> {
                        items(
                            items = uiState.dailyHistory,
                            key = { it.date }
                        ) { record ->
                            DailyHistoryCard(
                                record = record,
                                todayIso = uiState.todayIso,
                                numberFormat = numberFormat
                            )
                        }
                    }

                    HistoryTab.WEEKLY -> {
                        items(
                            items = uiState.weeklyHistory,
                            key = { it.weekStartIso }
                        ) { week ->
                            WeeklyHistoryCard(
                                summary = week,
                                todayIso = uiState.todayIso,
                                isExpanded = expandedWeekKey == week.weekStartIso,
                                onToggleExpand = {
                                    expandedWeekKey = if (expandedWeekKey == week.weekStartIso) {
                                        null
                                    } else {
                                        week.weekStartIso
                                    }
                                },
                                numberFormat = numberFormat
                            )
                        }
                    }

                    HistoryTab.MONTHLY -> {
                        items(
                            items = uiState.monthlyHistory,
                            key = { it.monthKey }
                        ) { month ->
                            MonthlyHistoryCard(
                                summary = month,
                                numberFormat = numberFormat
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
fun SegmentedPeriodControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainer
                        )
                        .clickable { onSelect(idx) }
                        .testTag("${testTagPrefix}_${label.lowercase(Locale.US).replace(" ", "_")}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun HistorySummaryRibbon(
    totalSteps: String,
    totalKm: String,
    totalKcal: String,
    activeDays: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SummaryRibbonItem(label = "Total Steps", value = totalSteps, modifier = Modifier.weight(1.2f))
            SummaryRibbonItem(label = "Distance", value = totalKm, modifier = Modifier.weight(1f))
            SummaryRibbonItem(label = "Burned", value = totalKcal, modifier = Modifier.weight(1f))
            SummaryRibbonItem(label = "Active", value = activeDays, modifier = Modifier.weight(0.8f))
        }
    }
}

@Composable
private fun SummaryRibbonItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun DailyHistoryCard(
    record: DailyStepEntity,
    todayIso: String,
    numberFormat: NumberFormat
) {
    val fitnessColors = LocalFitnessColors.current
    val progress = if (record.goal > 0) {
        (record.steps.toFloat() / record.goal.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val goalMet = record.goal > 0 && record.steps >= record.goal

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = DateUtils.formatHistoryDayTitle(record.date, todayIso),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Goal ${numberFormat.format(record.goal)} steps",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (goalMet) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Goal achieved",
                            tint = fitnessColors.goldAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = numberFormat.format(record.steps),
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (goalMet) fitnessColors.stepAccent else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(50)),
                color = if (goalMet) fitnessColors.goldAccent else MaterialTheme.colorScheme.primary,
                trackColor = fitnessColors.ringTrack,
                strokeCap = StrokeCap.Round
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                InlineMetricChip(
                    icon = Icons.Rounded.Route,
                    tint = fitnessColors.distanceAccent,
                    text = String.format(Locale.getDefault(), "%.2f km", record.distanceKm)
                )
                InlineMetricChip(
                    icon = Icons.Rounded.LocalFireDepartment,
                    tint = fitnessColors.calorieAccent,
                    text = String.format(Locale.getDefault(), "%.0f kcal", record.caloriesKcal)
                )
                InlineMetricChip(
                    icon = Icons.Rounded.Timer,
                    tint = fitnessColors.durationAccent,
                    text = DateUtils.formatDuration(record.durationSeconds)
                )
            }
        }
    }
}

@Composable
private fun WeeklyHistoryCard(
    summary: WeeklyHistorySummary,
    todayIso: String,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    numberFormat: NumberFormat
) {
    val fitnessColors = LocalFitnessColors.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onToggleExpand),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.rangeLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Avg ${numberFormat.format(summary.averageSteps)}/day • ${summary.daysGoalMet}/7 goals met",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = numberFormat.format(summary.totalSteps),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse week" else "Expand week",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                InlineMetricChip(
                    icon = Icons.Rounded.Route,
                    tint = fitnessColors.distanceAccent,
                    text = String.format(Locale.getDefault(), "%.2f km", summary.totalDistanceKm)
                )
                InlineMetricChip(
                    icon = Icons.Rounded.LocalFireDepartment,
                    tint = fitnessColors.calorieAccent,
                    text = String.format(Locale.getDefault(), "%.0f kcal", summary.totalCaloriesKcal)
                )
                InlineMetricChip(
                    icon = Icons.Rounded.Timer,
                    tint = fitnessColors.durationAccent,
                    text = DateUtils.formatDuration(summary.totalDurationSeconds)
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.height(8.dp))
                    summary.dailyRecords.forEach { day ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = DateUtils.formatHistoryDayTitle(day.date, todayIso),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${numberFormat.format(day.steps)} steps • ${String.format(Locale.getDefault(), "%.2f km", day.distanceKm)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyHistoryCard(
    summary: MonthlyHistorySummary,
    numberFormat: NumberFormat
) {
    val fitnessColors = LocalFitnessColors.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(fitnessColors.stepContainer, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = fitnessColors.stepAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = summary.monthLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${summary.activeDays} active days • ${summary.daysGoalMet} goals met",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = numberFormat.format(summary.totalSteps),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                InlineMetricChip(
                    icon = Icons.Rounded.Route,
                    tint = fitnessColors.distanceAccent,
                    text = String.format(Locale.getDefault(), "%.1f km", summary.totalDistanceKm)
                )
                InlineMetricChip(
                    icon = Icons.Rounded.LocalFireDepartment,
                    tint = fitnessColors.calorieAccent,
                    text = String.format(Locale.getDefault(), "%.0f kcal", summary.totalCaloriesKcal)
                )
                InlineMetricChip(
                    icon = Icons.Rounded.Timer,
                    tint = fitnessColors.durationAccent,
                    text = DateUtils.formatDuration(summary.totalDurationSeconds)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Daily Avg: ${numberFormat.format(summary.averageSteps)} • Best Day: ${numberFormat.format(summary.bestDaySteps)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun InlineMetricChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    text: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun EmptyHistoryIllustrationCard() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_empty_state"),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_stride_empty_state),
                contentDescription = "Walking trail illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .clip(MaterialTheme.shapes.large)
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.history_empty_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.history_empty_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
