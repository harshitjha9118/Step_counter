package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.StepTrackerApplication
import com.example.data.local.DailyStepEntity
import com.example.data.local.WalkingSessionEntity
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserSettings
import com.example.data.repository.StepRepository
import com.example.domain.DateUtils
import com.example.domain.DistanceSource
import com.example.domain.FitnessCalculator
import com.example.domain.SmartDistanceResolver
import com.example.service.ActiveSensorSource
import com.example.service.ActiveWalkingSessionState
import com.example.service.StepNotificationHelper
import com.example.service.StepPermissionHelper
import com.example.service.StepSensorInfo
import com.example.service.StepTrackingService
import com.example.service.WalkingSessionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HistoryTab(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    SESSIONS("Sessions")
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
    val yesterdayRecord: DailyStepEntity? = null,
    val todayDistanceKm: Double = 0.0,
    val todayDistanceSource: DistanceSource = DistanceSource.ESTIMATED,
    val currentWalkingSpeedKmh: Double = 0.0,
    val averageCadenceSpm: Int = 0,
    val userSettings: UserSettings = UserSettings(),
    val sensorInfo: StepSensorInfo = StepSensorInfo(
        hasStepCounter = false,
        hasStepDetector = false,
        hasAccelerometer = false,
        activeSource = ActiveSensorSource.NONE,
        sensorName = "Checking...",
        vendor = "",
        powerMa = 0f,
        fifoMaxEventCount = 0
    ),
    val activeSensorSource: ActiveSensorSource = ActiveSensorSource.NONE,
    val hasActivityPermission: Boolean = false,
    val hasLocationPermission: Boolean = false,
    val hasFineLocationPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isServiceRunning: Boolean = false,
    val activeWalkingSession: ActiveWalkingSessionState = ActiveWalkingSessionState(),
    val walkingSessions: List<WalkingSessionEntity> = emptyList(),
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
    val hasLocationPermission: Boolean,
    val hasFineLocationPermission: Boolean,
    val hasNotificationPermission: Boolean
)

private data class ServiceLiveBundle(
    val isServiceRunning: Boolean,
    val activeSource: ActiveSensorSource,
    val walkingSession: ActiveWalkingSessionState,
    val liveSpeedKmh: Double
)

class StepTrackerViewModel(
    application: Application,
    private val repository: StepRepository
) : AndroidViewModel(application) {

    private val envState = MutableStateFlow(readRuntimeEnv())

    private val serviceBundleFlow = combine(
        StepTrackingService.isRunning,
        StepTrackingService.activeSensorSource,
        StepTrackingService.walkingSession,
        StepTrackingService.liveWalkingSpeedKmh
    ) { running, source, session, speed ->
        ServiceLiveBundle(running, source, session, speed)
    }

    val uiState: StateFlow<StepTrackerUiState> = combine(
        repository.allHistoryFlow,
        repository.allWalkingSessionsFlow,
        repository.userSettingsFlow,
        serviceBundleFlow,
        envState
    ) { allRecords, sessions, settings, serviceBundle, env ->
        buildUiState(
            allRecords = allRecords,
            sessions = sessions,
            settings = settings,
            serviceBundle = serviceBundle,
            env = env
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StepTrackerUiState(
            sensorInfo = envState.value.sensorInfo,
            activeSensorSource = envState.value.sensorInfo.activeSource,
            hasActivityPermission = envState.value.hasActivityPermission,
            hasLocationPermission = envState.value.hasLocationPermission,
            hasFineLocationPermission = envState.value.hasFineLocationPermission,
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
            val canStartBg = settings.backgroundTrackingEnabled &&
                updatedEnv.sensorInfo.isAnyStepTrackingAvailable &&
                (!updatedEnv.sensorInfo.requiresActivityRecognitionPermission || updatedEnv.hasActivityPermission)

            if (canStartBg) {
                if (StepTrackingService.isRunning.value) {
                    StepTrackingService.flush(getApplication())
                } else {
                    StepTrackingService.start(getApplication())
                }
            } else if (settings.backgroundTrackingEnabled &&
                settings.permissionReminderEnabled &&
                updatedEnv.sensorInfo.requiresActivityRecognitionPermission &&
                !updatedEnv.hasActivityPermission
            ) {
                StepNotificationHelper.notifyPermissionMissing(getApplication())
            }
        }
    }

    fun onForegroundHardwareReading(rawCumulativeSteps: Long) {
        viewModelScope.launch {
            repository.processHardwareSensorReading(rawCumulativeSteps)
        }
    }

    fun onForegroundFallbackStepDelta(delta: Long) {
        viewModelScope.launch {
            repository.processFallbackStepDelta(delta)
        }
    }

    fun startWalkingSession() {
        refreshEnvironmentAndRollover()
        StepTrackingService.startWalkingSession(getApplication())
    }

    fun pauseWalkingSession() {
        StepTrackingService.pauseWalkingSession(getApplication())
    }

    fun resumeWalkingSession() {
        StepTrackingService.resumeWalkingSession(getApplication())
    }

    fun stopWalkingSession() {
        StepTrackingService.stopWalkingSession(getApplication())
    }

    fun updateUserName(name: String) {
        viewModelScope.launch {
            repository.updateUserName(name)
        }
    }

    fun updateDailyGoal(goal: Int) {
        viewModelScope.launch {
            repository.updateDailyGoal(goal)
            StepTrackingService.flush(getApplication())
        }
    }

    fun updateBodyMetrics(heightCm: Float, weightKg: Float) {
        viewModelScope.launch {
            repository.updateBodyMetrics(heightCm, weightKg)
            StepTrackingService.flush(getApplication())
        }
    }

    fun saveManualStride(strideCm: Float) {
        viewModelScope.launch {
            repository.saveManualStride(strideCm)
            StepTrackingService.flush(getApplication())
        }
    }

    fun resetStrideCalibration() {
        viewModelScope.launch {
            repository.resetStrideCalibration()
            StepTrackingService.flush(getApplication())
        }
    }

    fun setAutoStrideCalibrationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateAutoStrideCalibrationEnabled(enabled)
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
                StepTrackingService.start(app)
            } else if (!StepTrackingService.walkingSession.value.isRunningOrPaused) {
                StepTrackingService.stop(app)
            }
        }
    }

    fun setGoalNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateGoalNotificationEnabled(enabled)
        }
    }

    fun setSessionNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSessionNotificationsEnabled(enabled)
        }
    }

    fun setPermissionReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updatePermissionReminderEnabled(enabled)
        }
    }

    fun setGpsHighAccuracyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateGpsHighAccuracyEnabled(enabled)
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
            hasLocationPermission = StepPermissionHelper.hasAnyLocationPermission(ctx),
            hasFineLocationPermission = StepPermissionHelper.hasFineLocationPermission(ctx),
            hasNotificationPermission = StepPermissionHelper.hasNotificationPermission(ctx)
        )
    }

    private fun buildUiState(
        allRecords: List<DailyStepEntity>,
        sessions: List<WalkingSessionEntity>,
        settings: UserSettings,
        serviceBundle: ServiceLiveBundle,
        env: RuntimeEnvState
    ): StepTrackerUiState {
        val todayIso = env.todayIso
        val yesterdayIso = DateUtils.offsetDays(todayIso, -1)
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
        val yesterdayEntity = recordsByDate[yesterdayIso]

        // Combine persisted today's GPS distance with any in-progress active GPS session
        // without double-counting overlapping steps!
        val activeSession = serviceBundle.walkingSession
        val activeSessionGpsKm = if (activeSession.isRunningOrPaused &&
            activeSession.distanceSource == DistanceSource.GPS &&
            activeSession.gpsDistanceMeters > 0.0
        ) {
            activeSession.gpsDistanceMeters / 1000.0
        } else {
            0.0
        }
        val activeSessionGpsSteps = if (activeSessionGpsKm > 0.0) activeSession.sessionSteps else 0L

        val smartDailyDistance = SmartDistanceResolver.resolveDailyDistance(
            totalSteps = todayEntity.steps,
            gpsDistanceKm = todayEntity.gpsDistanceKm + activeSessionGpsKm,
            gpsSteps = todayEntity.gpsSteps + activeSessionGpsSteps,
            strideLengthCm = settings.strideLengthCm,
            isActiveGpsSessionRunning = activeSession.status == WalkingSessionStatus.ACTIVE && activeSessionGpsKm > 0.0
        )

        val effectiveSpeedKmh = if (activeSession.status == WalkingSessionStatus.ACTIVE) {
            activeSession.currentSpeedKmh
        } else {
            serviceBundle.liveSpeedKmh
        }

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

        val effectiveSource = if (serviceBundle.activeSource != ActiveSensorSource.NONE) {
            serviceBundle.activeSource
        } else {
            env.sensorInfo.activeSource
        }

        return StepTrackerUiState(
            todayIso = todayIso,
            todayRecord = todayEntity,
            yesterdayRecord = yesterdayEntity,
            todayDistanceKm = smartDailyDistance.distanceKm,
            todayDistanceSource = smartDailyDistance.source,
            currentWalkingSpeedKmh = effectiveSpeedKmh,
            averageCadenceSpm = cadence,
            userSettings = settings,
            sensorInfo = env.sensorInfo,
            activeSensorSource = effectiveSource,
            hasActivityPermission = env.hasActivityPermission,
            hasLocationPermission = env.hasLocationPermission,
            hasFineLocationPermission = env.hasFineLocationPermission,
            hasNotificationPermission = env.hasNotificationPermission,
            isServiceRunning = serviceBundle.isServiceRunning,
            activeWalkingSession = activeSession,
            walkingSessions = sessions,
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
