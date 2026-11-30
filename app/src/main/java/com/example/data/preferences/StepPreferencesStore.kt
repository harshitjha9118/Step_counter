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
import com.example.domain.StrideCalibrationEngine
import com.example.domain.StrideCalibrationSource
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
    val userName: String = DEFAULT_USER_NAME,
    val dailyStepGoal: Int = 10_000,
    val heightCm: Float = 172f,
    val weightKg: Float = 70f,
    val strideLengthCm: Float = FitnessCalculator.estimateStrideLengthCm(172f),
    val strideCalibrationSource: StrideCalibrationSource = StrideCalibrationSource.HEIGHT_ESTIMATE,
    val calibratedStrideCm: Float? = null,
    val autoStrideCalibrationEnabled: Boolean = true,
    val lastCalibratedTimestampMs: Long = 0L,
    val calibrationSampleSteps: Long = 0L,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val backgroundTrackingEnabled: Boolean = true,
    val goalNotificationEnabled: Boolean = true,
    val sessionNotificationsEnabled: Boolean = true,
    val permissionReminderEnabled: Boolean = true,
    val gpsHighAccuracyEnabled: Boolean = true
) {
    companion object {
        const val DEFAULT_USER_NAME = "Harsh"
    }
}

private val Context.stepDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "harsh_step_tracker_prefs"
)

class StepPreferencesStore(private val context: Context) {

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_display_name")
        val DAILY_GOAL = intPreferencesKey("daily_step_goal")
        val HEIGHT_CM = floatPreferencesKey("height_cm")
        val WEIGHT_KG = floatPreferencesKey("weight_kg")
        val STRIDE_LENGTH_CM = floatPreferencesKey("stride_length_cm")
        val STRIDE_SOURCE = stringPreferencesKey("stride_calibration_source")
        val CALIBRATED_STRIDE_CM = floatPreferencesKey("gps_calibrated_stride_cm")
        val AUTO_STRIDE_CALIBRATION = booleanPreferencesKey("auto_gps_stride_calibration")
        val LAST_CALIBRATED_TS = longPreferencesKey("last_calibrated_timestamp_ms")
        val CALIBRATION_SAMPLE_STEPS = longPreferencesKey("calibration_sample_steps")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BACKGROUND_TRACKING = booleanPreferencesKey("background_tracking_enabled")
        val GOAL_NOTIFICATION = booleanPreferencesKey("goal_notification_enabled")
        val SESSION_NOTIFICATION = booleanPreferencesKey("session_notification_enabled")
        val PERMISSION_REMINDER = booleanPreferencesKey("permission_reminder_enabled")
        val GPS_HIGH_ACCURACY = booleanPreferencesKey("gps_high_accuracy_enabled")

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
        val rawName = prefs[Keys.USER_NAME]?.trim()
        val userName = if (rawName.isNullOrBlank()) UserSettings.DEFAULT_USER_NAME else rawName
        val height = (prefs[Keys.HEIGHT_CM] ?: 172f).coerceIn(120f, 230f)
        val weight = (prefs[Keys.WEIGHT_KG] ?: 70f).coerceIn(30f, 200f)

        val calibratedStride = prefs[Keys.CALIBRATED_STRIDE_CM]
            ?.takeIf { it in StrideCalibrationEngine.MIN_VALID_STRIDE_CM..StrideCalibrationEngine.MAX_VALID_STRIDE_CM }
        val manualStride = prefs[Keys.STRIDE_LENGTH_CM]
            ?.takeIf { it in StrideCalibrationEngine.MIN_VALID_STRIDE_CM..StrideCalibrationEngine.MAX_VALID_STRIDE_CM }

        val sourceStr = prefs[Keys.STRIDE_SOURCE]
        val parsedSource = sourceStr?.let { runCatching { StrideCalibrationSource.valueOf(it) }.getOrNull() }

        val effectiveSource = when {
            parsedSource == StrideCalibrationSource.MANUAL && manualStride != null -> StrideCalibrationSource.MANUAL
            parsedSource == StrideCalibrationSource.AUTO_GPS && calibratedStride != null -> StrideCalibrationSource.AUTO_GPS
            calibratedStride != null && parsedSource == null -> StrideCalibrationSource.AUTO_GPS
            else -> StrideCalibrationSource.HEIGHT_ESTIMATE
        }

        val effectiveStride = when (effectiveSource) {
            StrideCalibrationSource.MANUAL -> manualStride ?: FitnessCalculator.estimateStrideLengthCm(height)
            StrideCalibrationSource.AUTO_GPS -> calibratedStride ?: FitnessCalculator.estimateStrideLengthCm(height)
            StrideCalibrationSource.HEIGHT_ESTIMATE -> FitnessCalculator.estimateStrideLengthCm(height)
        }

        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)

        UserSettings(
            userName = userName,
            dailyStepGoal = (prefs[Keys.DAILY_GOAL] ?: 10_000).coerceIn(1_000, 50_000),
            heightCm = height,
            weightKg = weight,
            strideLengthCm = effectiveStride,
            strideCalibrationSource = effectiveSource,
            calibratedStrideCm = calibratedStride,
            autoStrideCalibrationEnabled = prefs[Keys.AUTO_STRIDE_CALIBRATION] ?: true,
            lastCalibratedTimestampMs = prefs[Keys.LAST_CALIBRATED_TS] ?: 0L,
            calibrationSampleSteps = prefs[Keys.CALIBRATION_SAMPLE_STEPS] ?: 0L,
            themeMode = theme,
            backgroundTrackingEnabled = prefs[Keys.BACKGROUND_TRACKING] ?: true,
            goalNotificationEnabled = prefs[Keys.GOAL_NOTIFICATION] ?: true,
            sessionNotificationsEnabled = prefs[Keys.SESSION_NOTIFICATION] ?: true,
            permissionReminderEnabled = prefs[Keys.PERMISSION_REMINDER] ?: true,
            gpsHighAccuracyEnabled = prefs[Keys.GPS_HIGH_ACCURACY] ?: true
        )
    }

    val sensorTrackingStateFlow: Flow<SensorTrackingState> = safeData.map { prefs ->
        SensorTrackingState(
            activeDate = prefs[Keys.ACTIVE_DATE] ?: "",
            lastRawSensorValue = prefs[Keys.LAST_RAW_SENSOR] ?: -1L,
            accumulatedStepsToday = prefs[Keys.ACCUMULATED_STEPS_TODAY] ?: 0L,
            walkingDurationMsToday = prefs[Keys.WALKING_DURATION_MS_TODAY] ?: 0L,
            lastStepEventTimestampMs = prefs[Keys.LAST_STEP_EVENT_TS] ?: 0L,
            rebootPending = prefs[Keys.REBOOT_PENDING] ?: false,
            goalNotifiedDate = prefs[Keys.GOAL_NOTIFIED_DATE] ?: ""
        )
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

    suspend fun updateUserName(name: String) {
        val cleaned = name.trim().take(30).ifBlank { UserSettings.DEFAULT_USER_NAME }
        context.stepDataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = cleaned
        }
    }

    suspend fun updateDailyGoal(goal: Int) {
        context.stepDataStore.edit { prefs ->
            prefs[Keys.DAILY_GOAL] = goal.coerceIn(1_000, 50_000)
        }
    }

    suspend fun updateBodyMetrics(heightCm: Float, weightKg: Float) {
        context.stepDataStore.edit { prefs ->
            prefs[Keys.HEIGHT_CM] = heightCm.coerceIn(120f, 230f)
            prefs[Keys.WEIGHT_KG] = weightKg.coerceIn(30f, 200f)
        }
    }

    suspend fun saveManualStride(strideCm: Float) {
        val clamped = strideCm.coerceIn(
            StrideCalibrationEngine.MIN_VALID_STRIDE_CM,
            StrideCalibrationEngine.MAX_VALID_STRIDE_CM
        )
        context.stepDataStore.edit { prefs ->
            prefs[Keys.STRIDE_LENGTH_CM] = clamped
            prefs[Keys.STRIDE_SOURCE] = StrideCalibrationSource.MANUAL.name
        }
    }

    suspend fun saveGpsCalibratedStride(
        strideCm: Float,
        sampleSteps: Long,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val clamped = strideCm.coerceIn(
            StrideCalibrationEngine.MIN_VALID_STRIDE_CM,
            StrideCalibrationEngine.MAX_VALID_STRIDE_CM
        )
        context.stepDataStore.edit { prefs ->
            prefs[Keys.CALIBRATED_STRIDE_CM] = clamped
            prefs[Keys.STRIDE_SOURCE] = StrideCalibrationSource.AUTO_GPS.name
            prefs[Keys.LAST_CALIBRATED_TS] = timestampMs
            prefs[Keys.CALIBRATION_SAMPLE_STEPS] = sampleSteps
        }
    }

    suspend fun resetStrideCalibration() {
        context.stepDataStore.edit { prefs ->
            prefs.remove(Keys.CALIBRATED_STRIDE_CM)
            prefs.remove(Keys.STRIDE_LENGTH_CM)
            prefs[Keys.STRIDE_SOURCE] = StrideCalibrationSource.HEIGHT_ESTIMATE.name
            prefs[Keys.LAST_CALIBRATED_TS] = 0L
            prefs[Keys.CALIBRATION_SAMPLE_STEPS] = 0L
        }
    }

    suspend fun updateAutoStrideCalibrationEnabled(enabled: Boolean) {
        context.stepDataStore.edit { prefs ->
            prefs[Keys.AUTO_STRIDE_CALIBRATION] = enabled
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

    suspend fun updateSessionNotificationsEnabled(enabled: Boolean) {
        context.stepDataStore.edit { prefs ->
            prefs[Keys.SESSION_NOTIFICATION] = enabled
        }
    }

    suspend fun updatePermissionReminderEnabled(enabled: Boolean) {
        context.stepDataStore.edit { prefs ->
            prefs[Keys.PERMISSION_REMINDER] = enabled
        }
    }

    suspend fun updateGpsHighAccuracyEnabled(enabled: Boolean) {
        context.stepDataStore.edit { prefs ->
            prefs[Keys.GPS_HIGH_ACCURACY] = enabled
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
}
