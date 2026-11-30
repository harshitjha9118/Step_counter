package com.example.data.repository

import com.example.data.local.DailyStepDao
import com.example.data.local.DailyStepEntity
import com.example.data.local.WalkingSessionDao
import com.example.data.local.WalkingSessionEntity
import com.example.data.preferences.StepPreferencesStore
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserSettings
import com.example.domain.ArchivedDayRecord
import com.example.domain.DateUtils
import com.example.domain.FitnessCalculator
import com.example.domain.SensorTrackingState
import com.example.domain.SmartDistanceResolver
import com.example.domain.StepCalculationEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class StepProcessOutcome(
    val todayRecord: DailyStepEntity,
    val stepDelta: Long,
    val newlyReachedGoal: Boolean
)

/**
 * Single source of truth coordinating Room daily history, GPS walking sessions, DataStore
 * preferences/baselines, automatic stride calibration, and atomic hybrid step processing.
 */
class StepRepository(
    private val dailyStepDao: DailyStepDao,
    private val walkingSessionDao: WalkingSessionDao,
    private val preferencesStore: StepPreferencesStore
) {
    private val stateMutex = Mutex()

    val userSettingsFlow: Flow<UserSettings> = preferencesStore.userSettingsFlow
    val sensorStateFlow: Flow<SensorTrackingState> = preferencesStore.sensorTrackingStateFlow
    val allHistoryFlow: Flow<List<DailyStepEntity>> = dailyStepDao.observeAllDescending()
    val allWalkingSessionsFlow: Flow<List<WalkingSessionEntity>> = walkingSessionDao.observeAllDescending()

    suspend fun getUserSettings(): UserSettings = preferencesStore.getUserSettings()

    suspend fun checkAndHandleDayRollover(nowMs: Long = System.currentTimeMillis()): DailyStepEntity {
        return stateMutex.withLock {
            val today = DateUtils.todayIsoDate(nowMs)
            val currentState = preferencesStore.getSensorTrackingState()
            val settings = preferencesStore.getUserSettings()
            val result = StepCalculationEngine.onDateRolloverCheck(currentState, today)

            result.archivedPreviousDay?.let { archived ->
                persistArchivedDayLocked(archived, settings, nowMs)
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
                gpsDistanceKm = existingToday?.gpsDistanceKm ?: 0.0,
                gpsSteps = existingToday?.gpsSteps ?: 0L,
                settings = settings,
                nowMs = nowMs
            )
            dailyStepDao.upsert(todayEntity)
            todayEntity
        }
    }

    suspend fun handleDeviceReboot(nowMs: Long = System.currentTimeMillis()) {
        stateMutex.withLock {
            val today = DateUtils.todayIsoDate(nowMs)
            val currentState = preferencesStore.getSensorTrackingState()
            val settings = preferencesStore.getUserSettings()
            val result = StepCalculationEngine.onDeviceRebooted(currentState, today)

            result.archivedPreviousDay?.let { archived ->
                persistArchivedDayLocked(archived, settings, nowMs)
            }
            preferencesStore.saveSensorTrackingState(result.newState)
        }
    }

    /**
     * Primary authoritative reading from Android Sensor.TYPE_STEP_COUNTER.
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
            commitStepUpdateLocked(result, settings, today, nowMs)
        }
    }

    /**
     * Direct step increment used strictly when TYPE_STEP_COUNTER is unavailable
     * (TYPE_STEP_DETECTOR or filtered Accelerometer fallback).
     */
    suspend fun processFallbackStepDelta(
        stepDelta: Long,
        nowMs: Long = System.currentTimeMillis()
    ): StepProcessOutcome {
        return stateMutex.withLock {
            val today = DateUtils.todayIsoDate(nowMs)
            val currentState = preferencesStore.getSensorTrackingState()
            val settings = preferencesStore.getUserSettings()

            val result = StepCalculationEngine.onDirectStepDelta(
                currentState = currentState,
                stepDelta = stepDelta,
                nowMs = nowMs,
                todayDate = today
            )
            commitStepUpdateLocked(result, settings, today, nowMs)
        }
    }

    /**
     * Records a completed walking session and attributes its reliable GPS distance/steps to today's
     * daily total without double-counting estimated step distance for those same steps.
     */
    suspend fun saveWalkingSession(session: WalkingSessionEntity): Long {
        return stateMutex.withLock {
            val insertedId = walkingSessionDao.insert(session)
            if (session.usedGpsDistance && session.gpsDistanceMeters > 0.0) {
                val nowMs = System.currentTimeMillis()
                val settings = preferencesStore.getUserSettings()
                val existing = dailyStepDao.getByDate(session.date)
                val currentSteps = maxOf(existing?.steps ?: 0L, session.steps)
                val updatedGpsKm = (existing?.gpsDistanceKm ?: 0.0) + (session.gpsDistanceMeters / 1000.0)
                val updatedGpsSteps = ((existing?.gpsSteps ?: 0L) + session.steps).coerceAtMost(currentSteps)

                val updatedEntity = buildDailyEntity(
                    date = session.date,
                    steps = currentSteps,
                    durationSeconds = maxOf(existing?.durationSeconds ?: 0L, session.durationSeconds),
                    gpsDistanceKm = updatedGpsKm,
                    gpsSteps = updatedGpsSteps,
                    settings = settings,
                    nowMs = nowMs,
                    goalOverride = existing?.goal
                )
                dailyStepDao.upsert(updatedEntity)
            }
            insertedId
        }
    }

    suspend fun saveGpsCalibratedStride(strideCm: Float, sampleSteps: Long) {
        stateMutex.withLock {
            val settings = preferencesStore.getUserSettings()
            if (!settings.autoStrideCalibrationEnabled) return
            preferencesStore.saveGpsCalibratedStride(
                strideCm = strideCm,
                sampleSteps = sampleSteps
            )
            recalculateTodayRecordLocked()
        }
    }

    suspend fun updateUserName(name: String) {
        preferencesStore.updateUserName(name)
    }

    suspend fun updateDailyGoal(goal: Int) {
        stateMutex.withLock {
            preferencesStore.updateDailyGoal(goal)
            recalculateTodayRecordLocked()
        }
    }

    suspend fun updateBodyMetrics(heightCm: Float, weightKg: Float) {
        stateMutex.withLock {
            preferencesStore.updateBodyMetrics(heightCm, weightKg)
            recalculateTodayRecordLocked()
        }
    }

    suspend fun saveManualStride(strideCm: Float) {
        stateMutex.withLock {
            preferencesStore.saveManualStride(strideCm)
            recalculateTodayRecordLocked()
        }
    }

    suspend fun resetStrideCalibration() {
        stateMutex.withLock {
            preferencesStore.resetStrideCalibration()
            recalculateTodayRecordLocked()
        }
    }

    suspend fun updateAutoStrideCalibrationEnabled(enabled: Boolean) {
        preferencesStore.updateAutoStrideCalibrationEnabled(enabled)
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

    suspend fun updateSessionNotificationsEnabled(enabled: Boolean) {
        preferencesStore.updateSessionNotificationsEnabled(enabled)
    }

    suspend fun updatePermissionReminderEnabled(enabled: Boolean) {
        preferencesStore.updatePermissionReminderEnabled(enabled)
    }

    suspend fun updateGpsHighAccuracyEnabled(enabled: Boolean) {
        preferencesStore.updateGpsHighAccuracyEnabled(enabled)
    }

    suspend fun clearAllHistory() {
        stateMutex.withLock {
            val today = DateUtils.todayIsoDate()
            val currentRaw = preferencesStore.getSensorTrackingState().lastRawSensorValue
            dailyStepDao.deleteAll()
            walkingSessionDao.deleteAll()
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
                    gpsDistanceKm = 0.0,
                    gpsSteps = 0L,
                    settings = settings,
                    nowMs = System.currentTimeMillis()
                )
            )
        }
    }

    private suspend fun commitStepUpdateLocked(
        result: com.example.domain.StepUpdateResult,
        settings: UserSettings,
        today: String,
        nowMs: Long
    ): StepProcessOutcome {
        result.archivedPreviousDay?.let { archived ->
            persistArchivedDayLocked(archived, settings, nowMs)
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

        val existingToday = dailyStepDao.getByDate(today)
        val todayEntity = buildDailyEntity(
            date = today,
            steps = todaySteps,
            durationSeconds = finalState.walkingDurationMsToday / 1000L,
            gpsDistanceKm = existingToday?.gpsDistanceKm ?: 0.0,
            gpsSteps = existingToday?.gpsSteps ?: 0L,
            settings = settings,
            nowMs = nowMs
        )
        dailyStepDao.upsert(todayEntity)

        return StepProcessOutcome(
            todayRecord = todayEntity,
            stepDelta = result.stepDelta,
            newlyReachedGoal = goalReachedNow
        )
    }

    private suspend fun recalculateTodayRecordLocked() {
        val nowMs = System.currentTimeMillis()
        val today = DateUtils.todayIsoDate(nowMs)
        val settings = preferencesStore.getUserSettings()
        val state = preferencesStore.getSensorTrackingState()
        val existingToday = dailyStepDao.getByDate(today)
        val steps = if (state.activeDate == today) state.accumulatedStepsToday else 0L
        val durationSec = if (state.activeDate == today) state.walkingDurationMsToday / 1000L else 0L
        dailyStepDao.upsert(
            buildDailyEntity(
                date = today,
                steps = steps,
                durationSeconds = durationSec,
                gpsDistanceKm = existingToday?.gpsDistanceKm ?: 0.0,
                gpsSteps = existingToday?.gpsSteps ?: 0L,
                settings = settings,
                nowMs = nowMs
            )
        )
    }

    private suspend fun persistArchivedDayLocked(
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
            gpsDistanceKm = existing?.gpsDistanceKm ?: 0.0,
            gpsSteps = existing?.gpsSteps ?: 0L,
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
        gpsDistanceKm: Double,
        gpsSteps: Long,
        settings: UserSettings,
        nowMs: Long,
        goalOverride: Int? = null
    ): DailyStepEntity {
        val smartDistance = SmartDistanceResolver.resolveDailyDistance(
            totalSteps = steps,
            gpsDistanceKm = gpsDistanceKm,
            gpsSteps = gpsSteps,
            strideLengthCm = settings.strideLengthCm
        )
        val caloriesKcal = smartDistance.distanceKm * settings.weightKg.coerceIn(30f, 200f) * 0.75
        return DailyStepEntity(
            date = date,
            steps = steps,
            goal = goalOverride ?: settings.dailyStepGoal,
            distanceKm = smartDistance.distanceKm,
            caloriesKcal = caloriesKcal,
            durationSeconds = durationSeconds,
            updatedAtMs = nowMs,
            gpsDistanceKm = gpsDistanceKm,
            gpsSteps = gpsSteps.coerceAtMost(steps)
        )
    }
}
