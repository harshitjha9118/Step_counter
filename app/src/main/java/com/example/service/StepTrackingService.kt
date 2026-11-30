package com.example.service

import android.annotation.SuppressLint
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
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.StepTrackerApplication
import com.example.data.local.DailyStepEntity
import com.example.data.local.WalkingSessionEntity
import com.example.data.repository.StepRepository
import com.example.domain.AccelerometerStepFilter
import com.example.domain.DateUtils
import com.example.domain.DistanceSource
import com.example.domain.FitnessCalculator
import com.example.domain.GpsRouteFilter
import com.example.domain.GpsSignalQuality
import com.example.domain.RouteEncoder
import com.example.domain.RoutePoint
import com.example.domain.SmartDistanceResolver
import com.example.domain.StrideCalibrationBuffer
import com.example.domain.StrideCalibrationEngine
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Battery-optimized hybrid Foreground Service managing:
 * 1. Primary hardware TYPE_STEP_COUNTER + low-latency TYPE_STEP_DETECTOR companion (zero double counting)
 *    with filtered TYPE_ACCELEROMETER fallback on devices lacking dedicated step sensors.
 * 2. On-demand Fused Location Provider GPS tracking strictly during active Walking Sessions.
 * 3. Real-time automatic stride calibration (GPS distance / genuine steps, >=100 steps, <=10m accuracy).
 */
class StepTrackingService : Service(), SensorEventListener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var sensorManager: SensorManager
    private lateinit var repository: StepRepository
    private lateinit var fusedLocationClient: FusedLocationProviderClient

    private var stepCounterSensor: Sensor? = null
    private var stepDetectorSensor: Sensor? = null
    private var accelerometerSensor: Sensor? = null
    private var activeSource: ActiveSensorSource = ActiveSensorSource.NONE

    private val accelerometerFilter = AccelerometerStepFilter()
    private val gpsRouteFilter = GpsRouteFilter()

    private var isSensorRegistered = false
    private var isDateReceiverRegistered = false
    private var isLocationUpdatesActive = false
    private var sessionTimerJob: Job? = null

    private var lastKnownTodayRecord: DailyStepEntity? = null

    // Tracks genuine steps accumulated since the previous GPS fix to pair strictly with GPS segments
    @Volatile
    private var stepsSinceLastGpsSegment: Long = 0L

    // Real-time speed estimate from step cadence when GPS is not running
    @Volatile
    private var lastLiveStepTimestampMs: Long = 0L

    private val dateChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            flushHardwareSensor()
            serviceScope.launch {
                val todayRecord = repository.checkAndHandleDayRollover()
                lastKnownTodayRecord = todayRecord
                updateNotification(todayRecord)
            }
        }
    }

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val currentSession = _walkingSession.value
            if (currentSession.status != WalkingSessionStatus.ACTIVE) return

            for (loc in result.locations) {
                val point = RoutePoint(
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    accuracyMeters = loc.accuracy,
                    speedMps = if (loc.hasSpeed()) loc.speed else 0f,
                    timestampMs = loc.time.takeIf { it > 0L } ?: System.currentTimeMillis()
                )
                handleLocationFix(point)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val app = application as StepTrackerApplication
        repository = app.stepRepository
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        stepCounterSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        stepDetectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
        accelerometerSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        StepNotificationHelper.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopWalkingSessionInternal(saveRecord = _walkingSession.value.isRunningOrPaused)
                stopTrackingAndSelf()
                return START_NOT_STICKY
            }
            ACTION_FLUSH -> {
                flushHardwareSensor()
                serviceScope.launch {
                    val today = repository.checkAndHandleDayRollover()
                    lastKnownTodayRecord = today
                    updateNotification(today)
                }
                return START_STICKY
            }
            ACTION_START_WALKING -> {
                if (!promoteForeground(includeLocationType = StepPermissionHelper.hasAnyLocationPermission(this))) {
                    stopTrackingAndSelf()
                    return START_NOT_STICKY
                }
                ensureSensorsAndDateReceiver()
                startWalkingSessionInternal()
                return START_STICKY
            }
            ACTION_PAUSE_WALKING -> {
                pauseWalkingSessionInternal()
                return START_STICKY
            }
            ACTION_RESUME_WALKING -> {
                if (promoteForeground(includeLocationType = StepPermissionHelper.hasAnyLocationPermission(this))) {
                    resumeWalkingSessionInternal()
                }
                return START_STICKY
            }
            ACTION_STOP_WALKING -> {
                stopWalkingSessionInternal(saveRecord = true)
                return START_STICKY
            }
        }

        // Standard start for continuous background step tracking
        val sensorInfo = StepSensorInfo.inspect(this)
        if (!sensorInfo.isAnyStepTrackingAvailable) {
            stopTrackingAndSelf()
            return START_NOT_STICKY
        }
        if (sensorInfo.requiresActivityRecognitionPermission &&
            !StepPermissionHelper.hasActivityRecognitionPermission(this)
        ) {
            serviceScope.launch {
                val settings = repository.getUserSettings()
                if (settings.permissionReminderEnabled) {
                    StepNotificationHelper.notifyPermissionMissing(this@StepTrackingService)
                }
            }
            stopTrackingAndSelf()
            return START_NOT_STICKY
        }

        val includeLocation = _walkingSession.value.status == WalkingSessionStatus.ACTIVE &&
            StepPermissionHelper.hasAnyLocationPermission(this)
        if (!promoteForeground(includeLocationType = includeLocation)) {
            stopTrackingAndSelf()
            return START_NOT_STICKY
        }

        ensureSensorsAndDateReceiver()

        serviceScope.launch {
            val today = repository.checkAndHandleDayRollover()
            lastKnownTodayRecord = today
            updateNotification(today)
        }

        return START_STICKY
    }

    private fun promoteForeground(includeLocationType: Boolean): Boolean {
        val current = lastKnownTodayRecord
        val notification = StepNotificationHelper.buildTrackingNotification(
            context = this,
            steps = current?.steps ?: 0L,
            goal = current?.goal ?: 10_000,
            distanceKm = current?.distanceKm ?: 0.0,
            caloriesKcal = current?.caloriesKcal ?: 0.0,
            activeSession = _walkingSession.value
        )

        val foregroundType = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                var mask = 0
                if (StepPermissionHelper.hasActivityRecognitionPermission(this)) {
                    mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
                }
                if (includeLocationType && StepPermissionHelper.hasAnyLocationPermission(this)) {
                    mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                }
                if (mask == 0) return false
                mask
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                includeLocationType &&
                StepPermissionHelper.hasAnyLocationPermission(this) -> {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            }
            else -> 0
        }

        return runCatching {
            ServiceCompat.startForeground(
                this,
                StepNotificationHelper.TRACKING_NOTIFICATION_ID,
                notification,
                foregroundType
            )
            _isRunning.value = true
            true
        }.getOrDefault(false)
    }

    private fun ensureSensorsAndDateReceiver() {
        registerHybridStepSensors()
        registerDateChangeReceiver()
    }

    private fun registerHybridStepSensors() {
        if (isSensorRegistered) return
        val hasActPerm = StepPermissionHelper.hasActivityRecognitionPermission(this)

        when {
            stepCounterSensor != null && hasActPerm -> {
                // Primary authoritative hardware step counter with FIFO batching
                val counterOk = sensorManager.registerListener(
                    this,
                    stepCounterSensor,
                    SensorManager.SENSOR_DELAY_NORMAL,
                    HARDWARE_BATCH_LATENCY_US
                )
                // Optional low-latency step detector companion for immediate cadence/session feedback
                // (never added onto daily totals to prevent any double counting!)
                stepDetectorSensor?.let { detector ->
                    sensorManager.registerListener(
                        this,
                        detector,
                        SensorManager.SENSOR_DELAY_NORMAL
                    )
                }
                activeSource = ActiveSensorSource.STEP_COUNTER
                isSensorRegistered = counterOk
            }
            stepDetectorSensor != null && hasActPerm -> {
                isSensorRegistered = sensorManager.registerListener(
                    this,
                    stepDetectorSensor,
                    SensorManager.SENSOR_DELAY_NORMAL
                )
                activeSource = ActiveSensorSource.STEP_DETECTOR
            }
            accelerometerSensor != null -> {
                accelerometerFilter.resetRhythmState()
                isSensorRegistered = sensorManager.registerListener(
                    this,
                    accelerometerSensor,
                    SensorManager.SENSOR_DELAY_GAME
                )
                activeSource = ActiveSensorSource.ACCELEROMETER_FALLBACK
            }
            else -> {
                activeSource = ActiveSensorSource.NONE
                isSensorRegistered = false
            }
        }
        _activeSensorSource.value = activeSource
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
        if (event == null) return
        val nowMs = System.currentTimeMillis()

        when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> {
                if (activeSource != ActiveSensorSource.STEP_COUNTER) return
                val rawCumulative = event.values.firstOrNull()?.toLong() ?: return
                serviceScope.launch {
                    val outcome = repository.processHardwareSensorReading(rawCumulative, nowMs)
                    handleStepOutcome(outcome.todayRecord, outcome.stepDelta, outcome.newlyReachedGoal, nowMs)
                }
            }

            Sensor.TYPE_STEP_DETECTOR -> {
                if (activeSource == ActiveSensorSource.STEP_COUNTER) {
                    // Companion mode: flush hardware TYPE_STEP_COUNTER immediately when user is actively
                    // walking so small/short steps appear live without any double counting!
                    if (_walkingSession.value.status == WalkingSessionStatus.ACTIVE) {
                        flushHardwareSensor()
                    }
                    updateLiveCadenceSpeed(nowMs)
                } else if (activeSource == ActiveSensorSource.STEP_DETECTOR) {
                    serviceScope.launch {
                        val outcome = repository.processFallbackStepDelta(1L, nowMs)
                        handleStepOutcome(outcome.todayRecord, outcome.stepDelta, outcome.newlyReachedGoal, nowMs)
                    }
                }
            }

            Sensor.TYPE_ACCELEROMETER -> {
                if (activeSource != ActiveSensorSource.ACCELEROMETER_FALLBACK) return
                val gpsSpeedMps = _walkingSession.value
                    .takeIf { it.status == WalkingSessionStatus.ACTIVE && it.gpsAccuracyMeters != null }
                    ?.let { (it.currentSpeedKmh / 3.6).toFloat() }
                val detected = accelerometerFilter.processSample(
                    ax = event.values[0],
                    ay = event.values[1],
                    az = event.values[2],
                    timestampMs = nowMs,
                    activeGpsSpeedMps = gpsSpeedMps
                )
                if (detected > 0) {
                    serviceScope.launch {
                        val outcome = repository.processFallbackStepDelta(detected.toLong(), nowMs)
                        handleStepOutcome(outcome.todayRecord, outcome.stepDelta, outcome.newlyReachedGoal, nowMs)
                    }
                }
            }
        }
    }

    private suspend fun handleStepOutcome(
        todayRecord: DailyStepEntity,
        stepDelta: Long,
        newlyReachedGoal: Boolean,
        nowMs: Long
    ) {
        lastKnownTodayRecord = todayRecord

        if (stepDelta > 0L) {
            updateLiveCadenceSpeed(nowMs)

            val session = _walkingSession.value
            if (session.status == WalkingSessionStatus.ACTIVE) {
                stepsSinceLastGpsSegment += stepDelta
                val settings = repository.getUserSettings()
                val newSessionSteps = session.sessionSteps + stepDelta
                val estimatedMeters = FitnessCalculator.calculateDistanceKm(
                    newSessionSteps,
                    settings.strideLengthCm
                ) * 1000.0
                val resolved = SmartDistanceResolver.resolveSessionDistance(
                    gpsDistanceMeters = session.gpsDistanceMeters,
                    sessionSteps = newSessionSteps,
                    strideLengthCm = settings.strideLengthCm,
                    isGpsAvailable = session.gpsDistanceMeters > 0.0
                )
                _walkingSession.update { cur ->
                    cur.copy(
                        sessionSteps = newSessionSteps,
                        estimatedDistanceMeters = estimatedMeters,
                        distanceSource = resolved.source
                    )
                }
            }
        }

        updateNotification(todayRecord)

        if (newlyReachedGoal) {
            val settings = repository.getUserSettings()
            StepNotificationHelper.notifyGoalReached(
                context = this,
                userName = settings.userName,
                steps = todayRecord.steps,
                goal = todayRecord.goal
            )
        }
    }

    private fun updateLiveCadenceSpeed(nowMs: Long) {
        val prev = lastLiveStepTimestampMs
        lastLiveStepTimestampMs = nowMs
        if (prev > 0L) {
            val gapSec = (nowMs - prev) / 1000.0
            if (gapSec in 0.25..2.0) {
                serviceScope.launch {
                    val strideM = repository.getUserSettings().strideLengthCm / 100.0
                    val speedKmh = (strideM / gapSec) * 3.6
                    if (speedKmh in 0.5..12.0 && _walkingSession.value.status != WalkingSessionStatus.ACTIVE) {
                        _liveWalkingSpeedKmh.value = speedKmh
                    }
                }
            }
        }
    }

    private fun startWalkingSessionInternal() {
        gpsRouteFilter.reset()
        stepsSinceLastGpsSegment = 0L
        val hasLoc = StepPermissionHelper.hasAnyLocationPermission(this)

        _walkingSession.value = ActiveWalkingSessionState(
            status = WalkingSessionStatus.ACTIVE,
            startTimeMs = System.currentTimeMillis(),
            gpsSignalQuality = if (hasLoc) GpsSignalQuality.SEARCHING else GpsSignalQuality.OFF,
            distanceSource = DistanceSource.ESTIMATED
        )

        if (hasLoc) {
            startLocationUpdates()
        }
        startSessionTimer()
        lastKnownTodayRecord?.let { updateNotification(it) }
    }

    private fun pauseWalkingSessionInternal() {
        val current = _walkingSession.value
        if (current.status != WalkingSessionStatus.ACTIVE) return
        stopLocationUpdates()
        sessionTimerJob?.cancel()
        gpsRouteFilter.reset()
        stepsSinceLastGpsSegment = 0L
        _walkingSession.update {
            it.copy(
                status = WalkingSessionStatus.PAUSED,
                currentSpeedKmh = 0.0,
                gpsSignalQuality = GpsSignalQuality.OFF
            )
        }
        _liveWalkingSpeedKmh.value = 0.0
        lastKnownTodayRecord?.let { updateNotification(it) }
    }

    private fun resumeWalkingSessionInternal() {
        val current = _walkingSession.value
        if (current.status != WalkingSessionStatus.PAUSED) return
        gpsRouteFilter.reset()
        stepsSinceLastGpsSegment = 0L
        val hasLoc = StepPermissionHelper.hasAnyLocationPermission(this)
        _walkingSession.update {
            it.copy(
                status = WalkingSessionStatus.ACTIVE,
                gpsSignalQuality = if (hasLoc) GpsSignalQuality.SEARCHING else GpsSignalQuality.OFF
            )
        }
        if (hasLoc) {
            startLocationUpdates()
        }
        startSessionTimer()
        lastKnownTodayRecord?.let { updateNotification(it) }
    }

    private fun stopWalkingSessionInternal(saveRecord: Boolean) {
        stopLocationUpdates()
        sessionTimerJob?.cancel()
        gpsRouteFilter.reset()
        flushHardwareSensor()

        val finished = _walkingSession.value
        _walkingSession.value = ActiveWalkingSessionState(status = WalkingSessionStatus.IDLE)
        _liveWalkingSpeedKmh.value = 0.0
        stepsSinceLastGpsSegment = 0L

        if (saveRecord && finished.isRunningOrPaused &&
            (finished.activeDurationSeconds >= 5L || finished.sessionSteps > 0L || finished.gpsDistanceMeters > 2.0)
        ) {
            serviceScope.launch {
                val settings = repository.getUserSettings()
                val nowMs = System.currentTimeMillis()
                val usedGps = finished.distanceSource == DistanceSource.GPS && finished.gpsDistanceMeters > 0.0
                val primaryDistKm = finished.primaryDistanceKm
                val avgSpeedKmh = if (finished.activeDurationSeconds > 0L) {
                    (primaryDistKm / (finished.activeDurationSeconds / 3600.0)).coerceIn(0.0, 25.0)
                } else {
                    0.0
                }
                val calories = primaryDistKm * settings.weightKg.coerceIn(30f, 200f) * 0.75

                val entity = WalkingSessionEntity(
                    date = DateUtils.todayIsoDate(finished.startTimeMs.takeIf { it > 0L } ?: nowMs),
                    startTimeMs = finished.startTimeMs.takeIf { it > 0L } ?: nowMs,
                    endTimeMs = nowMs,
                    durationSeconds = finished.activeDurationSeconds,
                    steps = finished.sessionSteps,
                    gpsDistanceMeters = finished.gpsDistanceMeters,
                    estimatedDistanceMeters = finished.estimatedDistanceMeters,
                    usedGpsDistance = usedGps,
                    averageSpeedKmh = avgSpeedKmh,
                    maxSpeedKmh = finished.maxSpeedKmh,
                    caloriesKcal = calories,
                    calibratedStrideCm = finished.calibratedStrideDuringSessionCm,
                    routePointsEncoded = RouteEncoder.encode(finished.routePoints)
                )
                repository.saveWalkingSession(entity)

                if (settings.sessionNotificationsEnabled) {
                    StepNotificationHelper.notifySessionStopped(
                        context = this@StepTrackingService,
                        steps = entity.steps,
                        distanceMeters = entity.primaryDistanceMeters,
                        durationSeconds = entity.durationSeconds,
                        calibratedStrideCm = entity.calibratedStrideCm
                    )
                }

                // Downgrade foreground service to health-only (or stop if background tracking disabled)
                val today = repository.checkAndHandleDayRollover()
                lastKnownTodayRecord = today
                if (settings.backgroundTrackingEnabled) {
                    promoteForeground(includeLocationType = false)
                    updateNotification(today)
                } else {
                    stopTrackingAndSelf()
                }
            }
        } else {
            serviceScope.launch {
                val settings = repository.getUserSettings()
                val today = repository.checkAndHandleDayRollover()
                lastKnownTodayRecord = today
                if (settings.backgroundTrackingEnabled) {
                    promoteForeground(includeLocationType = false)
                    updateNotification(today)
                } else {
                    stopTrackingAndSelf()
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        if (isLocationUpdatesActive) return
        if (!StepPermissionHelper.hasAnyLocationPermission(this)) return

        serviceScope.launch(Dispatchers.Main) {
            val highAccuracy = repository.getUserSettings().gpsHighAccuracyEnabled
            val priority = if (highAccuracy) {
                Priority.PRIORITY_HIGH_ACCURACY
            } else {
                Priority.PRIORITY_BALANCED_POWER_ACCURACY
            }
            val request = LocationRequest.Builder(priority, 2_000L)
                .setMinUpdateIntervalMillis(1_000L)
                .setMinUpdateDistanceMeters(1.5f)
                .build()

            runCatching {
                fusedLocationClient.requestLocationUpdates(
                    request,
                    locationCallback,
                    Looper.getMainLooper()
                )
                isLocationUpdatesActive = true
            }
        }
    }

    private fun stopLocationUpdates() {
        if (!isLocationUpdatesActive) return
        runCatching { fusedLocationClient.removeLocationUpdates(locationCallback) }
        isLocationUpdatesActive = false
    }

    private fun startSessionTimer() {
        sessionTimerJob?.cancel()
        sessionTimerJob = serviceScope.launch {
            while (isActive) {
                delay(1_000L)
                val current = _walkingSession.value
                if (current.status == WalkingSessionStatus.ACTIVE) {
                    _walkingSession.update { it.copy(activeDurationSeconds = it.activeDurationSeconds + 1L) }
                    lastKnownTodayRecord?.let { updateNotification(it) }
                }
            }
        }
    }

    private fun handleLocationFix(point: RoutePoint) {
        val signalQuality = GpsRouteFilter.classifySignal(true, point.accuracyMeters)
        val segment = gpsRouteFilter.processFix(point)
        val speedKmh = (segment.smoothedSpeedMps * 3.6).toDouble().coerceAtLeast(0.0)
        _liveWalkingSpeedKmh.value = speedKmh

        val stepDeltaForSegment = if (segment.accepted && segment.distanceDeltaMeters > 0.0) {
            val consumed = stepsSinceLastGpsSegment
            stepsSinceLastGpsSegment = 0L
            consumed
        } else {
            0L
        }

        serviceScope.launch {
            val settings = repository.getUserSettings()
            var newlyCalibratedStride: Float? = null

            _walkingSession.update { cur ->
                if (cur.status != WalkingSessionStatus.ACTIVE) return@update cur

                val nextGpsMeters = cur.gpsDistanceMeters + segment.distanceDeltaMeters
                val nextRoute = if (segment.accepted) {
                    if (cur.routePoints.size < MAX_ROUTE_POINTS) cur.routePoints + point else cur.routePoints
                } else {
                    cur.routePoints
                }

                val resolved = SmartDistanceResolver.resolveSessionDistance(
                    gpsDistanceMeters = nextGpsMeters,
                    sessionSteps = cur.sessionSteps,
                    strideLengthCm = settings.strideLengthCm,
                    isGpsAvailable = nextGpsMeters > 0.0
                )

                var nextCalBuffer = cur.calibrationBuffer
                var sessionCalStride = cur.calibratedStrideDuringSessionCm

                if (settings.autoStrideCalibrationEnabled &&
                    segment.accepted &&
                    segment.isCalibrationGrade &&
                    stepDeltaForSegment > 0L
                ) {
                    val calOutcome = StrideCalibrationEngine.accumulateReliableSegment(
                        buffer = cur.calibrationBuffer,
                        gpsSegmentMeters = segment.distanceDeltaMeters,
                        stepDelta = stepDeltaForSegment,
                        gpsAccuracyMeters = point.accuracyMeters,
                        walkingSpeedMps = segment.smoothedSpeedMps,
                        isUserActivelyWalking = true,
                        existingCalibratedStrideCm = settings.calibratedStrideCm
                    )
                    nextCalBuffer = calOutcome.updatedBuffer
                    if (calOutcome.newlyCalibratedStrideCm != null) {
                        newlyCalibratedStride = calOutcome.newlyCalibratedStrideCm
                        sessionCalStride = calOutcome.newlyCalibratedStrideCm
                    }
                }

                cur.copy(
                    gpsDistanceMeters = nextGpsMeters,
                    distanceSource = resolved.source,
                    currentSpeedKmh = speedKmh,
                    maxSpeedKmh = maxOf(cur.maxSpeedKmh, speedKmh),
                    gpsAccuracyMeters = point.accuracyMeters,
                    gpsSignalQuality = signalQuality,
                    routePoints = nextRoute,
                    calibrationBuffer = nextCalBuffer,
                    calibratedStrideDuringSessionCm = sessionCalStride
                )
            }

            newlyCalibratedStride?.let { strideCm ->
                repository.saveGpsCalibratedStride(
                    strideCm = strideCm,
                    sampleSteps = _walkingSession.value.calibrationBuffer.reliableSteps
                )
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun updateNotification(record: DailyStepEntity) {
        val notification = StepNotificationHelper.buildTrackingNotification(
            context = this,
            steps = record.steps,
            goal = record.goal,
            distanceKm = record.distanceKm,
            caloriesKcal = record.caloriesKcal,
            activeSession = _walkingSession.value
        )
        getSystemService(NotificationManager::class.java)
            ?.notify(StepNotificationHelper.TRACKING_NOTIFICATION_ID, notification)
    }

    private fun stopTrackingAndSelf() {
        unregisterResources()
        _isRunning.value = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun unregisterResources() {
        stopLocationUpdates()
        sessionTimerJob?.cancel()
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
        private const val HARDWARE_BATCH_LATENCY_US = 3_000_000
        private const val MAX_ROUTE_POINTS = 10_000

        const val ACTION_START = "com.example.action.START_STEP_TRACKING"
        const val ACTION_STOP = "com.example.action.STOP_STEP_TRACKING"
        const val ACTION_FLUSH = "com.example.action.FLUSH_STEP_SENSOR"
        const val ACTION_START_WALKING = "com.example.action.START_WALKING_SESSION"
        const val ACTION_PAUSE_WALKING = "com.example.action.PAUSE_WALKING_SESSION"
        const val ACTION_RESUME_WALKING = "com.example.action.RESUME_WALKING_SESSION"
        const val ACTION_STOP_WALKING = "com.example.action.STOP_WALKING_SESSION"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _activeSensorSource = MutableStateFlow(ActiveSensorSource.NONE)
        val activeSensorSource: StateFlow<ActiveSensorSource> = _activeSensorSource.asStateFlow()

        private val _walkingSession = MutableStateFlow(ActiveWalkingSessionState())
        val walkingSession: StateFlow<ActiveWalkingSessionState> = _walkingSession.asStateFlow()

        private val _liveWalkingSpeedKmh = MutableStateFlow(0.0)
        val liveWalkingSpeedKmh: StateFlow<Double> = _liveWalkingSpeedKmh.asStateFlow()

        fun start(context: Context): Boolean {
            val sensorInfo = StepSensorInfo.inspect(context)
            if (!sensorInfo.isAnyStepTrackingAvailable) return false
            if (sensorInfo.requiresActivityRecognitionPermission &&
                !StepPermissionHelper.hasActivityRecognitionPermission(context)
            ) {
                return false
            }

            val intent = Intent(context, StepTrackingService::class.java).apply {
                action = ACTION_START
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }

        fun startWalkingSession(context: Context): Boolean {
            val intent = Intent(context, StepTrackingService::class.java).apply {
                action = ACTION_START_WALKING
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }

        fun pauseWalkingSession(context: Context) {
            val intent = Intent(context, StepTrackingService::class.java).apply {
                action = ACTION_PAUSE_WALKING
            }
            runCatching { context.startService(intent) }
        }

        fun resumeWalkingSession(context: Context) {
            val intent = Intent(context, StepTrackingService::class.java).apply {
                action = ACTION_RESUME_WALKING
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stopWalkingSession(context: Context) {
            val intent = Intent(context, StepTrackingService::class.java).apply {
                action = ACTION_STOP_WALKING
            }
            runCatching { context.startService(intent) }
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
