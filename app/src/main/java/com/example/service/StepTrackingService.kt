package com.example.service

import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.StepTrackerApplication
import com.example.data.local.DailyStepEntity
import com.example.data.repository.StepRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Battery-optimized Foreground Service that continuously listens to the device's hardware
 * Sensor.TYPE_STEP_COUNTER using hardware FIFO batching and updates Room + live notification.
 */
class StepTrackingService : Service(), SensorEventListener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var sensorManager: SensorManager
    private lateinit var repository: StepRepository
    private var stepCounterSensor: Sensor? = null
    private var isSensorRegistered = false
    private var isDateReceiverRegistered = false

    private val dateChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            // Flush hardware sensor buffer right at midnight/timezone change, then roll over cleanly
            flushHardwareSensor()
            serviceScope.launch {
                val todayRecord = repository.checkAndHandleDayRollover()
                updateNotification(todayRecord)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val app = application as StepTrackerApplication
        repository = app.stepRepository
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        stepCounterSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        StepNotificationHelper.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTrackingAndSelf()
                return START_NOT_STICKY
            }
            ACTION_FLUSH -> {
                flushHardwareSensor()
                serviceScope.launch {
                    val today = repository.checkAndHandleDayRollover()
                    updateNotification(today)
                }
                return START_STICKY
            }
        }

        if (!StepPermissionHelper.hasActivityRecognitionPermission(this) || stepCounterSensor == null) {
            stopTrackingAndSelf()
            return START_NOT_STICKY
        }

        val initialNotification = StepNotificationHelper.buildTrackingNotification(
            context = this,
            steps = 0L,
            goal = 10_000,
            distanceKm = 0.0,
            caloriesKcal = 0.0
        )

        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
        } else {
            0
        }

        runCatching {
            ServiceCompat.startForeground(
                this,
                StepNotificationHelper.TRACKING_NOTIFICATION_ID,
                initialNotification,
                foregroundType
            )
        }.onFailure {
            stopTrackingAndSelf()
            return START_NOT_STICKY
        }

        registerHardwareStepSensor()
        registerDateChangeReceiver()
        _isRunning.value = true

        serviceScope.launch {
            val today = repository.checkAndHandleDayRollover()
            updateNotification(today)
        }

        return START_STICKY
    }

    private fun registerHardwareStepSensor() {
        if (isSensorRegistered) return
        val sensor = stepCounterSensor ?: return
        // Use SENSOR_DELAY_NORMAL with 3-second hardware FIFO batching to balance real-time UI
        // responsiveness with minimal CPU wakeups and strong battery life.
        isSensorRegistered = sensorManager.registerListener(
            this,
            sensor,
            SensorManager.SENSOR_DELAY_NORMAL,
            HARDWARE_BATCH_LATENCY_US
        )
    }

    private fun flushHardwareSensor() {
        if (isSensorRegistered) {
            runCatching { sensorManager.flush(this) }
        }
    }

    private fun registerDateChangeReceiver() {
        if (isDateReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(
            this,
            dateChangeReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        isDateReceiverRegistered = true
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_STEP_COUNTER) return
        val rawCumulativeSteps = event.values.firstOrNull()?.toLong() ?: return
        val nowMs = System.currentTimeMillis()

        serviceScope.launch {
            val outcome = repository.processHardwareSensorReading(
                rawCumulativeSteps = rawCumulativeSteps,
                nowMs = nowMs
            )
            updateNotification(outcome.todayRecord)
            if (outcome.newlyReachedGoal) {
                StepNotificationHelper.notifyGoalReached(
                    context = this@StepTrackingService,
                    steps = outcome.todayRecord.steps,
                    goal = outcome.todayRecord.goal
                )
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No-op for TYPE_STEP_COUNTER
    }

    private fun updateNotification(record: DailyStepEntity) {
        val notification = StepNotificationHelper.buildTrackingNotification(
            context = this,
            steps = record.steps,
            goal = record.goal,
            distanceKm = record.distanceKm,
            caloriesKcal = record.caloriesKcal
        )
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(StepNotificationHelper.TRACKING_NOTIFICATION_ID, notification)
    }

    private fun stopTrackingAndSelf() {
        unregisterResources()
        _isRunning.value = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun unregisterResources() {
        if (isSensorRegistered) {
            runCatching { sensorManager.unregisterListener(this) }
            isSensorRegistered = false
        }
        if (isDateReceiverRegistered) {
            runCatching { unregisterReceiver(dateChangeReceiver) }
            isDateReceiverRegistered = false
        }
    }

    override fun onDestroy() {
        unregisterResources()
        _isRunning.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val HARDWARE_BATCH_LATENCY_US = 3_000_000 // 3 seconds hardware batching
        const val ACTION_START = "com.example.action.START_STEP_TRACKING"
        const val ACTION_STOP = "com.example.action.STOP_STEP_TRACKING"
        const val ACTION_FLUSH = "com.example.action.FLUSH_STEP_SENSOR"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context): Boolean {
            val sensorInfo = StepSensorInfo.inspect(context)
            if (!sensorInfo.isHardwareAvailable) return false
            if (!StepPermissionHelper.hasActivityRecognitionPermission(context)) return false

            val intent = Intent(context, StepTrackingService::class.java).apply {
                action = ACTION_START
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }

        fun flush(context: Context) {
            if (!_isRunning.value) return
            val intent = Intent(context, StepTrackingService::class.java).apply {
                action = ACTION_FLUSH
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, StepTrackingService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
