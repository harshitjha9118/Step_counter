package com.example.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat

data class StepSensorInfo(
    val isHardwareAvailable: Boolean,
    val sensorName: String,
    val vendor: String,
    val powerMa: Float,
    val fifoMaxEventCount: Int
) {
    companion object {
        fun inspect(context: Context): StepSensorInfo {
            val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val sensor = manager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
            return if (sensor != null) {
                StepSensorInfo(
                    isHardwareAvailable = true,
                    sensorName = sensor.name ?: "Hardware Step Counter",
                    vendor = sensor.vendor ?: "System",
                    powerMa = sensor.power,
                    fifoMaxEventCount = sensor.fifoMaxEventCount
                )
            } else {
                StepSensorInfo(
                    isHardwareAvailable = false,
                    sensorName = "Not Detected",
                    vendor = "Unavailable",
                    powerMa = 0f,
                    fifoMaxEventCount = 0
                )
            }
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
