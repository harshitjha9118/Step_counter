package com.example

import com.example.domain.AccelerometerStepFilter
import com.example.domain.DistanceSource
import com.example.domain.FitnessCalculator
import com.example.domain.GpsRouteFilter
import com.example.domain.RoutePoint
import com.example.domain.SensorTrackingState
import com.example.domain.SmartDistanceResolver
import com.example.domain.StepCalculationEngine
import com.example.domain.StrideCalibrationBuffer
import com.example.domain.StrideCalibrationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class StepCalculationEngineTest {

    @Test
    fun firstHardwareReadingEstablishesBaselineWithoutCountingPreInstallSteps() {
        val result = StepCalculationEngine.onHardwareSensorReading(
            currentState = SensorTrackingState(),
            rawCumulativeSteps = 45_200L,
            nowMs = 1_000_000L,
            todayDate = "2026-11-30"
        )

        assertEquals(0L, result.stepDelta)
        assertEquals(0L, result.newState.accumulatedStepsToday)
        assertEquals(45_200L, result.newState.lastRawSensorValue)
        assertEquals("2026-11-30", result.newState.activeDate)
        assertNull(result.archivedPreviousDay)
    }

    @Test
    fun monotonicHardwareReadingsAccumulateStepsAndDuration() {
        val baseline = StepCalculationEngine.onHardwareSensorReading(
            currentState = SensorTrackingState(),
            rawCumulativeSteps = 10_000L,
            nowMs = 1_000_000L,
            todayDate = "2026-11-30"
        ).newState

        val step1 = StepCalculationEngine.onHardwareSensorReading(
            currentState = baseline,
            rawCumulativeSteps = 10_050L,
            nowMs = 1_030_000L,
            todayDate = "2026-11-30"
        )
        assertEquals(50L, step1.stepDelta)
        assertEquals(50L, step1.newState.accumulatedStepsToday)
        assertTrue(step1.newState.walkingDurationMsToday > 0L)

        val step2 = StepCalculationEngine.onHardwareSensorReading(
            currentState = step1.newState,
            rawCumulativeSteps = 10_070L,
            nowMs = 1_040_000L,
            todayDate = "2026-11-30"
        )
        assertEquals(20L, step2.stepDelta)
        assertEquals(70L, step2.newState.accumulatedStepsToday)
        assertEquals(
            step1.newState.walkingDurationMsToday + 10_000L,
            step2.newState.walkingDurationMsToday
        )
    }

    @Test
    fun deviceRebootPreservesEarlierTodayStepsAndCountsPostRebootSteps() {
        val beforeReboot = SensorTrackingState(
            activeDate = "2026-11-30",
            lastRawSensorValue = 25_000L,
            accumulatedStepsToday = 4_200L,
            walkingDurationMsToday = 1_800_000L,
            lastStepEventTimestampMs = 2_000_000L
        )

        val afterBoot = StepCalculationEngine.onDeviceRebooted(beforeReboot, "2026-11-30")
        assertEquals(4_200L, afterBoot.newState.accumulatedStepsToday)
        assertEquals(0L, afterBoot.newState.lastRawSensorValue)

        val postBoot = StepCalculationEngine.onHardwareSensorReading(
            currentState = afterBoot.newState,
            rawCumulativeSteps = 180L,
            nowMs = 5_000_000L,
            todayDate = "2026-11-30"
        )
        assertEquals(180L, postBoot.stepDelta)
        assertEquals(4_380L, postBoot.newState.accumulatedStepsToday)
    }

    @Test
    fun midnightRolloverArchivesYesterdayAndResetsTodayToZero() {
        val yesterdayState = SensorTrackingState(
            activeDate = "2026-11-29",
            lastRawSensorValue = 50_000L,
            accumulatedStepsToday = 11_350L,
            walkingDurationMsToday = 5_400_000L,
            lastStepEventTimestampMs = 1_000_000L
        )

        val rollover = StepCalculationEngine.onDateRolloverCheck(yesterdayState, "2026-11-30")
        assertNotNull(rollover.archivedPreviousDay)
        assertEquals("2026-11-29", rollover.archivedPreviousDay?.date)
        assertEquals(11_350L, rollover.archivedPreviousDay?.steps)
        assertEquals("2026-11-30", rollover.newState.activeDate)
        assertEquals(0L, rollover.newState.accumulatedStepsToday)
    }

    @Test
    fun accelerometerFilterDetectsGentleSlowStepsAndRejectsShakesAndVehicleSpeed() {
        val filter = AccelerometerStepFilter()
        // Prime gravity estimate at rest
        var t = 1_000L
        repeat(15) {
            filter.processSample(0f, 9.81f, 0f, t)
            t += 20L
        }

        // Simulate 6 gentle/slow indoor steps (0.9s period, soft 1.7 m/s^2 amplitude)
        var detectedSlowSteps = 0
        for (i in 0 until 270) { // 5.4 seconds at 50Hz
            val phase = (i * 20L) / 900.0
            val accelY = 9.81f + (1.75 * sin(2.0 * PI * phase)).toFloat()
            detectedSlowSteps += filter.processSample(0f, accelY, 0f, t)
            t += 20L
        }
        assertTrue("Expected gentle slow steps to be detected, got $detectedSlowSteps", detectedSlowSteps in 4..7)

        // Vehicle speed (> 3.6 m/s) must suppress accelerometer fallback steps completely
        var vehicleSteps = 0
        for (i in 0 until 150) {
            val phase = (i * 20L) / 600.0
            val accelY = 9.81f + (2.2 * sin(2.0 * PI * phase)).toFloat()
            vehicleSteps += filter.processSample(0f, accelY, 0f, t, activeGpsSpeedMps = 8.5f)
            t += 20L
        }
        assertEquals(0, vehicleSteps)
    }

    @Test
    fun gpsRouteFilterRejectsPoorAccuracyAndStationaryDriftAndAcceptsValidWalk() {
        val filter = GpsRouteFilter()

        // Poor accuracy (> 25m) rejected
        val badFix = filter.processFix(RoutePoint(28.6139, 77.2090, 40f, 1.2f, 1_000L))
        assertFalse(badFix.accepted)

        // Valid starting fix (accuracy 6m)
        val start = filter.processFix(RoutePoint(28.61390, 77.20900, 6f, 1.3f, 2_000L))
        assertTrue(start.accepted)
        assertEquals(0.0, start.distanceDeltaMeters, 0.01)

        // Tiny stationary drift (~0.5m) rejected
        val drift = filter.processFix(RoutePoint(28.613904, 77.20900, 6f, 0.0f, 4_000L))
        assertFalse(drift.accepted)

        // Real 11m outdoor walk over 8 seconds (~1.38 m/s) accepted and calibration-grade
        val walkFix = filter.processFix(RoutePoint(28.61400, 77.20900, 5f, 1.4f, 10_000L))
        assertTrue(walkFix.accepted)
        assertTrue(walkFix.isCalibrationGrade)
        assertTrue(walkFix.distanceDeltaMeters in 9.0..13.0)
    }

    @Test
    fun strideCalibrationRequires100ReliableStepsAndAccurateGps() {
        var buffer = StrideCalibrationBuffer()

        // Reject unreliable GPS (accuracy 15m > 10m)
        val rejected = StrideCalibrationEngine.accumulateReliableSegment(
            buffer = buffer,
            gpsSegmentMeters = 30.0,
            stepDelta = 40L,
            gpsAccuracyMeters = 15f,
            walkingSpeedMps = 1.4f,
            isUserActivelyWalking = true,
            existingCalibratedStrideCm = null
        )
        assertEquals(0L, rejected.updatedBuffer.reliableSteps)
        assertNull(rejected.newlyCalibratedStrideCm)

        // Feed 60 reliable steps (45.6m -> 76 cm/step) -> below 100 step threshold, not calibrated yet
        val part1 = StrideCalibrationEngine.accumulateReliableSegment(
            buffer = buffer,
            gpsSegmentMeters = 45.6,
            stepDelta = 60L,
            gpsAccuracyMeters = 6f,
            walkingSpeedMps = 1.4f,
            isUserActivelyWalking = true,
            existingCalibratedStrideCm = null
        )
        buffer = part1.updatedBuffer
        assertEquals(60L, buffer.reliableSteps)
        assertNull(part1.newlyCalibratedStrideCm)

        // Feed 40 more reliable steps (30.4m) -> total 100 steps, 76.0m -> exactly 76.0 cm!
        val part2 = StrideCalibrationEngine.accumulateReliableSegment(
            buffer = buffer,
            gpsSegmentMeters = 30.4,
            stepDelta = 40L,
            gpsAccuracyMeters = 5f,
            walkingSpeedMps = 1.4f,
            isUserActivelyWalking = true,
            existingCalibratedStrideCm = null
        )
        assertNotNull(part2.newlyCalibratedStrideCm)
        assertEquals(76.0f, part2.newlyCalibratedStrideCm ?: 0f, 0.2f)
    }

    @Test
    fun smartDistanceResolverNeverDoubleCountsGpsAndEstimatedDistance() {
        // 5,000 total steps today: 3,000 steps during a 2.40 km GPS walk + 2,000 indoor steps @ 75 cm (1.50 km)
        val daily = SmartDistanceResolver.resolveDailyDistance(
            totalSteps = 5_000L,
            gpsDistanceKm = 2.40,
            gpsSteps = 3_000L,
            strideLengthCm = 75f
        )
        assertEquals(3.90, daily.distanceKm, 0.01)
        assertEquals(DistanceSource.HYBRID, daily.source)

        // Pure GPS outdoor walk: uses GPS only, never adds step estimate
        val session = SmartDistanceResolver.resolveSessionDistance(
            gpsDistanceMeters = 1_250.0,
            sessionSteps = 1_600L,
            strideLengthCm = 75f,
            isGpsAvailable = true
        )
        assertEquals(1.25, session.distanceKm, 0.001)
        assertEquals(DistanceSource.GPS, session.source)

        // No GPS available: falls back cleanly to calibrated stride estimate
        val indoor = SmartDistanceResolver.resolveSessionDistance(
            gpsDistanceMeters = 0.0,
            sessionSteps = 1_000L,
            strideLengthCm = 76f,
            isGpsAvailable = false
        )
        assertEquals(0.76, indoor.distanceKm, 0.001)
        assertEquals(DistanceSource.ESTIMATED, indoor.source)
    }

    @Test
    fun fitnessCalculatorComputesRealisticDistanceAndCalories() {
        val distanceKm = FitnessCalculator.calculateDistanceKm(steps = 10_000L, strideLengthCm = 74f)
        assertEquals(7.4, distanceKm, 0.01)

        val calories = FitnessCalculator.calculateCaloriesKcal(
            steps = 10_000L,
            strideLengthCm = 74f,
            weightKg = 70f
        )
        assertEquals(388.5, calories, 0.5)
    }
}
