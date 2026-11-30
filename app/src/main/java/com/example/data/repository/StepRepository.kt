package com.example.data.repository

import com.example.data.local.DailyStepDao
import com.example.data.local.DailyStepEntity
import com.example.data.preferences.StepPreferencesStore
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserSettings
import com.example.domain.ArchivedDayRecord
import com.example.domain.DateUtils
import com.example.domain.FitnessCalculator
import com.example.domain.SensorTrackingState
import com.example.domain.StepCalculationEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class StepProcessOutcome(
    val todayRecord: DailyStepEntity,
    val newlyReachedGoal: Boolean
)

/**
 * Single source of truth coordinating Room history, DataStore preferences/baselines,
 * and atomic hardware step sensor processing.
 */
class StepRepository(
    private val dailyStepDao: DailyStepDao,
    private val preferencesStore: StepPreferencesStore
) {
    private val stateMutex = Mutex()

    val userSettingsFlow: Flow<UserSettings> = preferencesStore.userSettingsFlow
    val sensorStateFlow: Flow<SensorTrackingState> = preferencesStore.sensorTrackingStateFlow
    val allHistoryFlow: Flow<List<DailyStepEntity>> = dailyStepDao.observeAllDescending()

    fun observeDateRecord(date: String): Flow<DailyStepEntity?> = dailyStepDao.observeByDate(date)

    suspend fun getUserSettings(): UserSettings = preferencesStore.getUserSettings()

    /**
     * Ensures that if the calendar date changed while the device was idle, yesterday's record
     * is safely persisted to Room and today starts cleanly at 0 steps.
     */
    suspend fun checkAndHandleDayRollover(nowMs: Long = System.currentTimeMillis()): DailyStepEntity {
        return stateMutex.withLock {
            val today = DateUtils.todayIsoDate(nowMs)
            val currentState = preferencesStore.getSensorTrackingState()
            val settings = preferencesStore.getUserSettings()
            val result = StepCalculationEngine.onDateRolloverCheck(currentState, today)

            result.archivedPreviousDay?.let { archived ->
                persistArchivedDay(archived, settings, nowMs)
            }

            if (result.newState != currentState) {
                preferencesStore.saveSensorTrackingState(result.newState)
            }

            val existingToday = dailyStepDao.getByDate(today)
            val mergedSteps = maxOf(existingToday?.steps ?: 0L, result.newState.accumulatedStepsToday)
            val mergedDurationSec = maxOf(
                existingToday?.durationSeconds ?: 0L,
                result.newState.walkingDurationMsToday / 1000L
            )

            val todayEntity = buildDailyEntity(
                date = today,
                steps = mergedSteps,
                durationSeconds = mergedDurationSec,
                settings = settings,
                nowMs = nowMs
            )
            dailyStepDao.upsert(todayEntity)
            todayEntity
        }
    }

    /**
     * Invoked on BOOT_COMPLETED / LOCKED_BOOT_COMPLETED so hardware baseline resets cleanly to 0
     * while preserving all steps already counted earlier today.
     */
    suspend fun handleDeviceReboot(nowMs: Long = System.currentTimeMillis()) {
        stateMutex.withLock {
            val today = DateUtils.todayIsoDate(nowMs)
            val currentState = preferencesStore.getSensorTrackingState()
            val settings = preferencesStore.getUserSettings()
            val result = StepCalculationEngine.onDeviceRebooted(currentState, today)

            result.archivedPreviousDay?.let { archived ->
                persistArchivedDay(archived, settings, nowMs)
            }
            preferencesStore.saveSensorTrackingState(result.newState)
        }
    }

    /**
     * Processes a genuine reading from Android Sensor.TYPE_STEP_COUNTER.
     */
    suspend fun processHardwareSensorReading(
        rawCumulativeSteps: Long,
        nowMs: Long = System.currentTimeMillis()
    ): StepProcessOutcome {
        return stateMutex.withLock {
            val today = DateUtils.todayIsoDate(nowMs)
            val currentState = preferencesStore.getSensorTrackingState()
            val settings = preferencesStore.getUserSettings()

            val result = StepCalculationEngine.onHardwareSensorReading(
                currentState = currentState,
                rawCumulativeSteps = rawCumulativeSteps,
                nowMs = nowMs,
                todayDate = today
            )

            result.archivedPreviousDay?.let { archived ->
                persistArchivedDay(archived, settings, nowMs)
            }

            var finalState = result.newState
            val todaySteps = finalState.accumulatedStepsToday
            val goalReachedNow = settings.goalNotificationEnabled &&
                todaySteps >= settings.dailyStepGoal &&
                finalState.goalNotifiedDate != today

            if (goalReachedNow) {
                finalState = finalState.copy(goalNotifiedDate = today)
            }

            preferencesStore.saveSensorTrackingState(finalState)

            val todayEntity = buildDailyEntity(
                date = today,
                steps = todaySteps,
                durationSeconds = finalState.walkingDurationMsToday / 1000L,
                settings = settings,
                nowMs = nowMs
            )
            dailyStepDao.upsert(todayEntity)

            StepProcessOutcome(
                todayRecord = todayEntity,
                newlyReachedGoal = goalReachedNow
            )
        }
    }

    suspend fun updateDailyGoal(goal: Int) {
        stateMutex.withLock {
            preferencesStore.updateDailyGoal(goal)
            recalculateTodayRecordLocked()
        }
    }

    suspend fun updateBodyMetrics(
        heightCm: Float,
        weightKg: Float,
        strideLengthCm: Float,
        autoCalculateStride: Boolean
    ) {
        stateMutex.withLock {
            preferencesStore.updateBodyMetrics(
                heightCm = heightCm,
                weightKg = weightKg,
                strideLengthCm = strideLengthCm,
                autoCalculateStride = autoCalculateStride
            )
            recalculateTodayRecordLocked()
        }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        preferencesStore.updateThemeMode(mode)
    }

    suspend fun updateBackgroundTrackingEnabled(enabled: Boolean) {
        preferencesStore.updateBackgroundTrackingEnabled(enabled)
    }

    suspend fun updateGoalNotificationEnabled(enabled: Boolean) {
        preferencesStore.updateGoalNotificationEnabled(enabled)
    }

    suspend fun clearAllHistory() {
        stateMutex.withLock {
            val today = DateUtils.todayIsoDate()
            val currentRaw = preferencesStore.getSensorTrackingState().lastRawSensorValue
            dailyStepDao.deleteAll()
            preferencesStore.resetSensorTrackingState(
                todayDate = today,
                keepLastRawSensor = currentRaw
            )
            val settings = preferencesStore.getUserSettings()
            dailyStepDao.upsert(
                buildDailyEntity(
                    date = today,
                    steps = 0L,
                    durationSeconds = 0L,
                    settings = settings,
                    nowMs = System.currentTimeMillis()
                )
            )
        }
    }

    private suspend fun recalculateTodayRecordLocked() {
        val nowMs = System.currentTimeMillis()
        val today = DateUtils.todayIsoDate(nowMs)
        val settings = preferencesStore.getUserSettings()
        val state = preferencesStore.getSensorTrackingState()
        val steps = if (state.activeDate == today) state.accumulatedStepsToday else 0L
        val durationSec = if (state.activeDate == today) state.walkingDurationMsToday / 1000L else 0L
        dailyStepDao.upsert(
            buildDailyEntity(
                date = today,
                steps = steps,
                durationSeconds = durationSec,
                settings = settings,
                nowMs = nowMs
            )
        )
    }

    private suspend fun persistArchivedDay(
        archived: ArchivedDayRecord,
        settings: UserSettings,
        nowMs: Long
    ) {
        val existing = dailyStepDao.getByDate(archived.date)
        val finalSteps = maxOf(existing?.steps ?: 0L, archived.steps)
        val finalDuration = maxOf(existing?.durationSeconds ?: 0L, archived.durationSeconds)
        val entity = buildDailyEntity(
            date = archived.date,
            steps = finalSteps,
            durationSeconds = finalDuration,
            settings = settings,
            nowMs = nowMs,
            goalOverride = existing?.goal ?: settings.dailyStepGoal
        )
        dailyStepDao.upsert(entity)
    }

    private fun buildDailyEntity(
        date: String,
        steps: Long,
        durationSeconds: Long,
        settings: UserSettings,
        nowMs: Long,
        goalOverride: Int? = null
    ): DailyStepEntity {
        val distanceKm = FitnessCalculator.calculateDistanceKm(steps, settings.strideLengthCm)
        val caloriesKcal = FitnessCalculator.calculateCaloriesKcal(
            steps = steps,
            strideLengthCm = settings.strideLengthCm,
            weightKg = settings.weightKg
        )
        return DailyStepEntity(
            date = date,
            steps = steps,
            goal = goalOverride ?: settings.dailyStepGoal,
            distanceKm = distanceKm,
            caloriesKcal = caloriesKcal,
            durationSeconds = durationSeconds,
            updatedAtMs = nowMs
        )
    }
}
