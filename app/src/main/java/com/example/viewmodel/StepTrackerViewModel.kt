package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.StepTrackerApplication
import com.example.data.local.DailyStepEntity
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserSettings
import com.example.data.repository.StepRepository
import com.example.domain.DateUtils
import com.example.domain.FitnessCalculator
import com.example.service.StepPermissionHelper
import com.example.service.StepSensorInfo
import com.example.service.StepTrackingService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HistoryTab(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

enum class StatsRange(val label: String) {
    WEEK("7 Days"),
    MONTH("30 Days"),
    YEAR("12 Months")
}

data class WeeklyHistorySummary(
    val weekStartIso: String,
    val rangeLabel: String,
    val totalSteps: Long,
    val averageSteps: Long,
    val totalDistanceKm: Double,
    val totalCaloriesKcal: Double,
    val totalDurationSeconds: Long,
    val daysGoalMet: Int,
    val activeDays: Int,
    val dailyRecords: List<DailyStepEntity>
)

data class MonthlyHistorySummary(
    val monthKey: String,
    val monthLabel: String,
    val totalSteps: Long,
    val averageSteps: Long,
    val totalDistanceKm: Double,
    val totalCaloriesKcal: Double,
    val totalDurationSeconds: Long,
    val daysGoalMet: Int,
    val activeDays: Int,
    val bestDaySteps: Long
)

data class ChartDataPoint(
    val id: String,
    val shortLabel: String,
    val detailTitle: String,
    val steps: Long,
    val goal: Int,
    val distanceKm: Double,
    val caloriesKcal: Double,
    val durationSeconds: Long,
    val isCurrentPeriod: Boolean
)

data class PeriodStatistics(
    val points: List<ChartDataPoint>,
    val totalSteps: Long,
    val averageSteps: Long,
    val totalDistanceKm: Double,
    val totalCaloriesKcal: Double,
    val totalDurationSeconds: Long,
    val goalCompletionRatePercent: Int,
    val bestPoint: ChartDataPoint?
)

data class StepTrackerUiState(
    val todayIso: String = DateUtils.todayIsoDate(),
    val todayRecord: DailyStepEntity = DailyStepEntity(
        date = DateUtils.todayIsoDate(),
        steps = 0L,
        goal = 10_000,
        distanceKm = 0.0,
        caloriesKcal = 0.0,
        durationSeconds = 0L,
        updatedAtMs = 0L
    ),
    val averageCadenceSpm: Int = 0,
    val userSettings: UserSettings = UserSettings(),
    val sensorInfo: StepSensorInfo = StepSensorInfo(false, "Checking...", "", 0f, 0),
    val hasActivityPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isServiceRunning: Boolean = false,
    val dailyHistory: List<DailyStepEntity> = emptyList(),
    val weeklyHistory: List<WeeklyHistorySummary> = emptyList(),
    val monthlyHistory: List<MonthlyHistorySummary> = emptyList(),
    val last7DaysStats: PeriodStatistics = PeriodStatistics(emptyList(), 0, 0, 0.0, 0.0, 0, 0, null),
    val last30DaysStats: PeriodStatistics = PeriodStatistics(emptyList(), 0, 0, 0.0, 0.0, 0, 0, null),
    val last12MonthsStats: PeriodStatistics = PeriodStatistics(emptyList(), 0, 0, 0.0, 0.0, 0, 0, null),
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val allTimeBestDay: DailyStepEntity? = null
) {
    val progressFraction: Float
        get() = if (todayRecord.goal > 0) {
            (todayRecord.steps.toFloat() / todayRecord.goal.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val remainingSteps: Long
        get() = (todayRecord.goal - todayRecord.steps).coerceAtLeast(0L)

    val isGoalReached: Boolean
        get() = todayRecord.goal > 0 && todayRecord.steps >= todayRecord.goal
}

private data class RuntimeEnvState(
    val todayIso: String,
    val sensorInfo: StepSensorInfo,
    val hasActivityPermission: Boolean,
    val hasNotificationPermission: Boolean
)

class StepTrackerViewModel(
    application: Application,
    private val repository: StepRepository
) : AndroidViewModel(application) {

    private val envState = MutableStateFlow(readRuntimeEnv())

    val uiState: StateFlow<StepTrackerUiState> = combine(
        repository.allHistoryFlow,
        repository.userSettingsFlow,
        StepTrackingService.isRunning,
        envState
    ) { allRecords, settings, serviceRunning, env ->
        buildUiState(
            allRecords = allRecords,
            settings = settings,
            serviceRunning = serviceRunning,
            env = env
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StepTrackerUiState(
            sensorInfo = envState.value.sensorInfo,
            hasActivityPermission = envState.value.hasActivityPermission,
            hasNotificationPermission = envState.value.hasNotificationPermission
        )
    )

    init {
        viewModelScope.launch {
            repository.checkAndHandleDayRollover()
        }
    }

    fun refreshEnvironmentAndRollover() {
        val updatedEnv = readRuntimeEnv()
        envState.value = updatedEnv
        viewModelScope.launch {
            repository.checkAndHandleDayRollover()
            val settings = repository.getUserSettings()
            if (settings.backgroundTrackingEnabled &&
                updatedEnv.sensorInfo.isHardwareAvailable &&
                updatedEnv.hasActivityPermission
            ) {
                if (StepTrackingService.isRunning.value) {
                    StepTrackingService.flush(getApplication())
                } else {
                    StepTrackingService.start(getApplication())
                }
            }
        }
    }

    fun onForegroundHardwareReading(rawCumulativeSteps: Long) {
        viewModelScope.launch {
            repository.processHardwareSensorReading(rawCumulativeSteps)
        }
    }

    fun updateDailyGoal(goal: Int) {
        viewModelScope.launch {
            repository.updateDailyGoal(goal)
            StepTrackingService.flush(getApplication())
        }
    }

    fun updateBodyMetrics(
        heightCm: Float,
        weightKg: Float,
        strideLengthCm: Float,
        autoCalculateStride: Boolean
    ) {
        viewModelScope.launch {
            repository.updateBodyMetrics(
                heightCm = heightCm,
                weightKg = weightKg,
                strideLengthCm = strideLengthCm,
                autoCalculateStride = autoCalculateStride
            )
            StepTrackingService.flush(getApplication())
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.updateThemeMode(mode)
        }
    }

    fun setBackgroundTrackingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateBackgroundTrackingEnabled(enabled)
            val app = getApplication<Application>()
            if (enabled) {
                if (StepSensorInfo.inspect(app).isHardwareAvailable &&
                    StepPermissionHelper.hasActivityRecognitionPermission(app)
                ) {
                    StepTrackingService.start(app)
                }
            } else {
                StepTrackingService.stop(app)
            }
        }
    }

    fun setGoalNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateGoalNotificationEnabled(enabled)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAllHistory()
            StepTrackingService.flush(getApplication())
        }
    }

    private fun readRuntimeEnv(): RuntimeEnvState {
        val ctx = getApplication<Application>()
        return RuntimeEnvState(
            todayIso = DateUtils.todayIsoDate(),
            sensorInfo = StepSensorInfo.inspect(ctx),
            hasActivityPermission = StepPermissionHelper.hasActivityRecognitionPermission(ctx),
            hasNotificationPermission = StepPermissionHelper.hasNotificationPermission(ctx)
        )
    }

    private fun buildUiState(
        allRecords: List<DailyStepEntity>,
        settings: UserSettings,
        serviceRunning: Boolean,
        env: RuntimeEnvState
    ): StepTrackerUiState {
        val todayIso = env.todayIso
        val recordsByDate = allRecords.associateBy { it.date }
        val todayEntity = recordsByDate[todayIso] ?: DailyStepEntity(
            date = todayIso,
            steps = 0L,
            goal = settings.dailyStepGoal,
            distanceKm = 0.0,
            caloriesKcal = 0.0,
            durationSeconds = 0L,
            updatedAtMs = 0L
        )

        val visibleHistory = allRecords.filter { it.steps > 0L || it.date == todayIso }
        val weeklyHistory = buildWeeklySummaries(visibleHistory)
        val monthlyHistory = buildMonthlySummaries(visibleHistory)

        val stats7 = buildDailyPeriodStats(
            dates = DateUtils.lastNDates(7, todayIso),
            recordsByDate = recordsByDate,
            defaultGoal = settings.dailyStepGoal,
            todayIso = todayIso,
            useWeekdayLabel = true
        )
        val stats30 = buildDailyPeriodStats(
            dates = DateUtils.lastNDates(30, todayIso),
            recordsByDate = recordsByDate,
            defaultGoal = settings.dailyStepGoal,
            todayIso = todayIso,
            useWeekdayLabel = false
        )
        val stats12M = buildMonthlyPeriodStats(
            monthKeys = DateUtils.lastNMonthKeys(12, todayIso),
            allRecords = allRecords,
            defaultGoal = settings.dailyStepGoal,
            currentMonthKey = DateUtils.monthKey(todayIso)
        )

        val (currentStreak, longestStreak) = computeStreaks(recordsByDate, todayIso)
        val bestDay = allRecords.filter { it.steps > 0L }.maxByOrNull { it.steps }
        val cadence = FitnessCalculator.calculateAverageCadenceSpm(
            steps = todayEntity.steps,
            durationSeconds = todayEntity.durationSeconds
        )

        return StepTrackerUiState(
            todayIso = todayIso,
            todayRecord = todayEntity,
            averageCadenceSpm = cadence,
            userSettings = settings,
            sensorInfo = env.sensorInfo,
            hasActivityPermission = env.hasActivityPermission,
            hasNotificationPermission = env.hasNotificationPermission,
            isServiceRunning = serviceRunning,
            dailyHistory = visibleHistory,
            weeklyHistory = weeklyHistory,
            monthlyHistory = monthlyHistory,
            last7DaysStats = stats7,
            last30DaysStats = stats30,
            last12MonthsStats = stats12M,
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreak,
            allTimeBestDay = bestDay
        )
    }

    private fun buildWeeklySummaries(records: List<DailyStepEntity>): List<WeeklyHistorySummary> {
        if (records.isEmpty()) return emptyList()
        return records
            .groupBy { DateUtils.weekStartIso(it.date) }
            .entries
            .sortedByDescending { it.key }
            .map { (weekStart, weekRecords) ->
                val sortedDays = weekRecords.sortedByDescending { it.date }
                val totalSteps = sortedDays.sumOf { it.steps }
                val activeCount = sortedDays.count { it.steps > 0L }.coerceAtLeast(1)
                WeeklyHistorySummary(
                    weekStartIso = weekStart,
                    rangeLabel = DateUtils.formatWeekRangeLabel(weekStart),
                    totalSteps = totalSteps,
                    averageSteps = totalSteps / activeCount,
                    totalDistanceKm = sortedDays.sumOf { it.distanceKm },
                    totalCaloriesKcal = sortedDays.sumOf { it.caloriesKcal },
                    totalDurationSeconds = sortedDays.sumOf { it.durationSeconds },
                    daysGoalMet = sortedDays.count { it.goal > 0 && it.steps >= it.goal },
                    activeDays = sortedDays.count { it.steps > 0L },
                    dailyRecords = sortedDays
                )
            }
    }

    private fun buildMonthlySummaries(records: List<DailyStepEntity>): List<MonthlyHistorySummary> {
        if (records.isEmpty()) return emptyList()
        return records
            .groupBy { DateUtils.monthKey(it.date) }
            .entries
            .sortedByDescending { it.key }
            .map { (monthKey, monthRecords) ->
                val totalSteps = monthRecords.sumOf { it.steps }
                val activeCount = monthRecords.count { it.steps > 0L }.coerceAtLeast(1)
                MonthlyHistorySummary(
                    monthKey = monthKey,
                    monthLabel = DateUtils.formatMonthLabel(monthKey),
                    totalSteps = totalSteps,
                    averageSteps = totalSteps / activeCount,
                    totalDistanceKm = monthRecords.sumOf { it.distanceKm },
                    totalCaloriesKcal = monthRecords.sumOf { it.caloriesKcal },
                    totalDurationSeconds = monthRecords.sumOf { it.durationSeconds },
                    daysGoalMet = monthRecords.count { it.goal > 0 && it.steps >= it.goal },
                    activeDays = monthRecords.count { it.steps > 0L },
                    bestDaySteps = monthRecords.maxOfOrNull { it.steps } ?: 0L
                )
            }
    }

    private fun buildDailyPeriodStats(
        dates: List<String>,
        recordsByDate: Map<String, DailyStepEntity>,
        defaultGoal: Int,
        todayIso: String,
        useWeekdayLabel: Boolean
    ): PeriodStatistics {
        val points = dates.map { iso ->
            val rec = recordsByDate[iso]
            ChartDataPoint(
                id = iso,
                shortLabel = if (useWeekdayLabel) {
                    DateUtils.formatShortDayLabel(iso)
                } else {
                    DateUtils.formatDayOfMonth(iso)
                },
                detailTitle = DateUtils.formatHistoryDayTitle(iso, todayIso),
                steps = rec?.steps ?: 0L,
                goal = rec?.goal ?: defaultGoal,
                distanceKm = rec?.distanceKm ?: 0.0,
                caloriesKcal = rec?.caloriesKcal ?: 0.0,
                durationSeconds = rec?.durationSeconds ?: 0L,
                isCurrentPeriod = iso == todayIso
            )
        }
        val totalSteps = points.sumOf { it.steps }
        val activePoints = points.filter { it.steps > 0L }
        val avgSteps = if (activePoints.isNotEmpty()) totalSteps / activePoints.size else 0L
        val goalsMet = points.count { it.goal > 0 && it.steps >= it.goal }
        val completionPct = if (points.isNotEmpty()) (goalsMet * 100) / points.size else 0

        return PeriodStatistics(
            points = points,
            totalSteps = totalSteps,
            averageSteps = avgSteps,
            totalDistanceKm = points.sumOf { it.distanceKm },
            totalCaloriesKcal = points.sumOf { it.caloriesKcal },
            totalDurationSeconds = points.sumOf { it.durationSeconds },
            goalCompletionRatePercent = completionPct,
            bestPoint = activePoints.maxByOrNull { it.steps }
        )
    }

    private fun buildMonthlyPeriodStats(
        monthKeys: List<String>,
        allRecords: List<DailyStepEntity>,
        defaultGoal: Int,
        currentMonthKey: String
    ): PeriodStatistics {
        val grouped = allRecords.groupBy { DateUtils.monthKey(it.date) }
        val points = monthKeys.map { key ->
            val recs = grouped[key].orEmpty()
            val total = recs.sumOf { it.steps }
            ChartDataPoint(
                id = key,
                shortLabel = DateUtils.formatMonthShortLabel(key),
                detailTitle = DateUtils.formatMonthLabel(key),
                steps = total,
                goal = defaultGoal * 30,
                distanceKm = recs.sumOf { it.distanceKm },
                caloriesKcal = recs.sumOf { it.caloriesKcal },
                durationSeconds = recs.sumOf { it.durationSeconds },
                isCurrentPeriod = key == currentMonthKey
            )
        }
        val totalSteps = points.sumOf { it.steps }
        val activeMonths = points.filter { it.steps > 0L }
        val avgSteps = if (activeMonths.isNotEmpty()) totalSteps / activeMonths.size else 0L
        val totalDaysRecorded = allRecords.count { it.steps > 0L }
        val totalDaysGoalMet = allRecords.count { it.goal > 0 && it.steps >= it.goal }
        val completionPct = if (totalDaysRecorded > 0) (totalDaysGoalMet * 100) / totalDaysRecorded else 0

        return PeriodStatistics(
            points = points,
            totalSteps = totalSteps,
            averageSteps = avgSteps,
            totalDistanceKm = points.sumOf { it.distanceKm },
            totalCaloriesKcal = points.sumOf { it.caloriesKcal },
            totalDurationSeconds = points.sumOf { it.durationSeconds },
            goalCompletionRatePercent = completionPct,
            bestPoint = activeMonths.maxByOrNull { it.steps }
        )
    }

    private fun computeStreaks(
        recordsByDate: Map<String, DailyStepEntity>,
        todayIso: String
    ): Pair<Int, Int> {
        if (recordsByDate.isEmpty()) return 0 to 0

        // Current streak: count backwards starting today (or yesterday if today isn't done yet)
        var currentStreak = 0
        var cursor = todayIso
        val todayMet = recordsByDate[todayIso]?.let { it.goal > 0 && it.steps >= it.goal } == true
        if (!todayMet) {
            cursor = DateUtils.offsetDays(todayIso, -1)
        }
        while (true) {
            val rec = recordsByDate[cursor]
            if (rec != null && rec.goal > 0 && rec.steps >= rec.goal) {
                currentStreak++
                cursor = DateUtils.offsetDays(cursor, -1)
            } else {
                break
            }
        }

        // Longest streak across all historical days
        val goalDates = recordsByDate.values
            .filter { it.goal > 0 && it.steps >= it.goal }
            .map { it.date }
            .sorted()

        var longest = 0
        var run = 0
        var prevDate: String? = null
        for (date in goalDates) {
            if (prevDate != null && DateUtils.offsetDays(prevDate, 1) == date) {
                run++
            } else {
                run = 1
            }
            if (run > longest) longest = run
            prevDate = date
        }

        return currentStreak to longest
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as StepTrackerApplication
                StepTrackerViewModel(
                    application = app,
                    repository = app.stepRepository
                )
            }
        }
    }
}
