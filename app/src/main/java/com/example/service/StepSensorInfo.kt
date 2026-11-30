package com.example.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat

enum class ActiveSensorSource(val displayName: String, val shortLabel: String) {
    STEP_COUNTER("Hardware Step Counter (Primary)", "Step Counter"),
    STEP_DETECTOR("Hardware Step Detector", "Step Detector"),
    ACCELEROMETER_FALLBACK("Accelerometer Filter (Fallback)", "Accelerometer"),
    NONE("No Motion Sensor", "Unavailable")
}

data class StepSensorInfo(
    val hasStepCounter: Boolean,
    val hasStepDetector: Boolean,
    val hasAccelerometer: Boolean,
    val activeSource: ActiveSensorSource,
    val sensorName: String,
    val vendor: String,
    val powerMa: Float,
    val fifoMaxEventCount: Int
) {
    val isAnyStepTrackingAvailable: Boolean
        get() = activeSource != ActiveSensorSource.NONE

    val requiresActivityRecognitionPermission: Boolean
        get() = hasStepCounter || hasStepDetector ||
            (isAnyStepTrackingAvailable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)

    companion object {
        fun inspect(context: Context): StepSensorInfo {
            val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val stepCounter = manager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
            val stepDetector = manager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
            val accelerometer = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

            val (source, primarySensor) = when {
                stepCounter != null -> ActiveSensorSource.STEP_COUNTER to stepCounter
                stepDetector != null -> ActiveSensorSource.STEP_DETECTOR to stepDetector
                accelerometer != null -> ActiveSensorSource.ACCELEROMETER_FALLBACK to accelerometer
                else -> ActiveSensorSource.NONE to null
            }

            return StepSensorInfo(
                hasStepCounter = stepCounter != null,
                hasStepDetector = stepDetector != null,
                hasAccelerometer = accelerometer != null,
                activeSource = source,
                sensorName = primarySensor?.name ?: "Not Detected",
                vendor = primarySensor?.vendor ?: "Unavailable",
                powerMa = primarySensor?.power ?: 0f,
                fifoMaxEventCount = primarySensor?.fifoMaxEventCount ?: 0
            )
        }
    }
}

object StepPermissionHelper {
    fun hasActivityRecognitionPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACTIVITY_RECOGNITION
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun hasFineLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasAnyLocationPermission(context: Context): Boolean {
        return hasFineLocationPermission(context) ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
