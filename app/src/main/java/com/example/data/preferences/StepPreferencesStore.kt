package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.FitnessCalculator
import com.example.domain.SensorTrackingState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

data class UserSettings(
    val dailyStepGoal: Int = 10_000,
    val heightCm: Float = 172f,
    val weightKg: Float = 70f,
    val strideLengthCm: Float = 71f,
    val autoCalculateStride: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val backgroundTrackingEnabled: Boolean = true,
    val goalNotificationEnabled: Boolean = true
)

private val Context.stepDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "harsh_step_tracker_prefs"
)

class StepPreferencesStore(private val context: Context) {

    private object Keys {
        val DAILY_GOAL = intPreferencesKey("daily_step_goal")
        val HEIGHT_CM = floatPreferencesKey("height_cm")
        val WEIGHT_KG = floatPreferencesKey("weight_kg")
        val STRIDE_LENGTH_CM = floatPreferencesKey("stride_length_cm")
        val AUTO_STRIDE = booleanPreferencesKey("auto_calculate_stride")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BACKGROUND_TRACKING = booleanPreferencesKey("background_tracking_enabled")
        val GOAL_NOTIFICATION = booleanPreferencesKey("goal_notification_enabled")

        // Hardware sensor baseline & state keys
        val ACTIVE_DATE = stringPreferencesKey("sensor_active_date")
        val LAST_RAW_SENSOR = longPreferencesKey("sensor_last_raw_value")
        val ACCUMULATED_STEPS_TODAY = longPreferencesKey("sensor_accumulated_steps_today")
        val WALKING_DURATION_MS_TODAY = longPreferencesKey("sensor_walking_duration_ms_today")
        val LAST_STEP_EVENT_TS = longPreferencesKey("sensor_last_event_ts_ms")
        val REBOOT_PENDING = booleanPreferencesKey("sensor_reboot_pending")
        val GOAL_NOTIFIED_DATE = stringPreferencesKey("goal_notified_date")
    }

    private val safeData: Flow<Preferences> = context.stepDataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val userSettingsFlow: Flow<UserSettings> = safeData.map { prefs ->
        val height = prefs[Keys.HEIGHT_CM] ?: 172f
        val autoStride = prefs[Keys.AUTO_STRIDE] ?: true
        val stride = if (autoStride) {
            FitnessCalculator.estimateStrideLengthCm(height)
        } else {
            prefs[Keys.STRIDE_LENGTH_CM] ?: FitnessCalculator.estimateStrideLengthCm(height)
        }
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)

        UserSettings(
            dailyStepGoal = (prefs[Keys.DAILY_GOAL] ?: 10_000).coerceIn(1_000, 50_000),
            heightCm = height.coerceIn(120f, 230f),
            weightKg = (prefs[Keys.WEIGHT_KG] ?: 70f).coerceIn(30f, 200f),
            strideLengthCm = stride.coerceIn(40f, 120f),
            autoCalculateStride = autoStride,
            themeMode = theme,
            backgroundTrackingEnabled = prefs[Keys.BACKGROUND_TRACKING] ?: true,
            goalNotificationEnabled = prefs[Keys.GOAL_NOTIFICATION] ?: true
        )
    }

    val sensorTrackingStateFlow: Flow<SensorTrackingState> = safeData.map { prefs ->
        mapSensorState(prefs)
    }

    suspend fun getUserSettings(): UserSettings = userSettingsFlow.first()

    suspend fun getSensorTrackingState(): SensorTrackingState = sensorTrackingStateFlow.first()

    suspend fun saveSensorTrackingState(state: SensorTrackingState) {
        context.stepDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_DATE] = state.activeDate
            prefs[Keys.LAST_RAW_SENSOR] = state.lastRawSensorValue
            prefs[Keys.ACCUMULATED_STEPS_TODAY] = state.accumulatedStepsToday
            prefs[Keys.WALKING_DURATION_MS_TODAY] = state.walkingDurationMsToday
            prefs[Keys.LAST_STEP_EVENT_TS] = state.lastStepEventTimestampMs
            prefs[Keys.REBOOT_PENDING] = state.rebootPending
            prefs[Keys.GOAL_NOTIFIED_DATE] = state.goalNotifiedDate
        }
    }

    suspend fun updateDailyGoal(goal: Int) {
        context.stepDataStore.edit { prefs ->
            prefs[Keys.DAILY_GOAL] = goal.coerceIn(1_000, 50_000)
        }
    }

    suspend fun updateBodyMetrics(
        heightCm: Float,
        weightKg: Float,
        strideLengthCm: Float,
        autoCalculateStride: Boolean
    ) {
        val clampedHeight = heightCm.coerceIn(120f, 230f)
        val effectiveStride = if (autoCalculateStride) {
            FitnessCalculator.estimateStrideLengthCm(clampedHeight)
        } else {
            strideLengthCm.coerceIn(40f, 120f)
        }
        context.stepDataStore.edit { prefs ->
            prefs[Keys.HEIGHT_CM] = clampedHeight
            prefs[Keys.WEIGHT_KG] = weightKg.coerceIn(30f, 200f)
            prefs[Keys.STRIDE_LENGTH_CM] = effectiveStride
            prefs[Keys.AUTO_STRIDE] = autoCalculateStride
        }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.stepDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun updateBackgroundTrackingEnabled(enabled: Boolean) {
        context.stepDataStore.edit { prefs ->
            prefs[Keys.BACKGROUND_TRACKING] = enabled
        }
    }

    suspend fun updateGoalNotificationEnabled(enabled: Boolean) {
        context.stepDataStore.edit { prefs ->
            prefs[Keys.GOAL_NOTIFICATION] = enabled
        }
    }

    suspend fun resetSensorTrackingState(todayDate: String, keepLastRawSensor: Long) {
        context.stepDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_DATE] = todayDate
            prefs[Keys.LAST_RAW_SENSOR] = keepLastRawSensor
            prefs[Keys.ACCUMULATED_STEPS_TODAY] = 0L
            prefs[Keys.WALKING_DURATION_MS_TODAY] = 0L
            prefs[Keys.LAST_STEP_EVENT_TS] = 0L
            prefs[Keys.REBOOT_PENDING] = false
            prefs[Keys.GOAL_NOTIFIED_DATE] = ""
        }
    }

    private fun mapSensorState(prefs: Preferences): SensorTrackingState {
        return SensorTrackingState(
            activeDate = prefs[Keys.ACTIVE_DATE] ?: "",
            lastRawSensorValue = prefs[Keys.LAST_RAW_SENSOR] ?: -1L,
            accumulatedStepsToday = prefs[Keys.ACCUMULATED_STEPS_TODAY] ?: 0L,
            walkingDurationMsToday = prefs[Keys.WALKING_DURATION_MS_TODAY] ?: 0L,
            lastStepEventTimestampMs = prefs[Keys.LAST_STEP_EVENT_TS] ?: 0L,
            rebootPending = prefs[Keys.REBOOT_PENDING] ?: false,
            goalNotifiedDate = prefs[Keys.GOAL_NOTIFIED_DATE] ?: ""
        )
    }
}
