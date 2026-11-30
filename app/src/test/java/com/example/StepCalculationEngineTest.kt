package com.example

import com.example.domain.FitnessCalculator
import com.example.domain.SensorTrackingState
import com.example.domain.StepCalculationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StepCalculationEngineTest {

    @Test
    fun firstHardwareReadingEstablishesBaselineWithoutCountingPreInstallSteps() {
        val initial = SensorTrackingState()
        val result = StepCalculationEngine.onHardwareSensorReading(
            currentState = initial,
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
            nowMs = 1_040_000L, // 10 seconds continuous walking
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

        // Explicit boot receiver callback
        val afterBoot = StepCalculationEngine.onDeviceRebooted(
            currentState = beforeReboot,
            todayDate = "2026-11-30"
        )
        assertEquals(4_200L, afterBoot.newState.accumulatedStepsToday)
        assertEquals(0L, afterBoot.newState.lastRawSensorValue)

        // First post-reboot hardware sensor reading reports 180 steps since boot
        val postBootReading = StepCalculationEngine.onHardwareSensorReading(
            currentState = afterBoot.newState,
            rawCumulativeSteps = 180L,
            nowMs = 5_000_000L,
            todayDate = "2026-11-30"
        )
        assertEquals(180L, postBootReading.stepDelta)
        assertEquals(4_380L, postBootReading.newState.accumulatedStepsToday)
        assertEquals(180L, postBootReading.newState.lastRawSensorValue)
    }

    @Test
    fun implicitRebootDetectedWhenHardwareCounterDrops() {
        val beforeReboot = SensorTrackingState(
            activeDate = "2026-11-30",
            lastRawSensorValue = 30_000L,
            accumulatedStepsToday = 6_000L,
            walkingDurationMsToday = 2_400_000L,
            lastStepEventTimestampMs = 2_000_000L
        )

        val reading = StepCalculationEngine.onHardwareSensorReading(
            currentState = beforeReboot,
            rawCumulativeSteps = 125L,
            nowMs = 6_000_000L,
            todayDate = "2026-11-30"
        )
        assertEquals(125L, reading.stepDelta)
        assertEquals(6_125L, reading.newState.accumulatedStepsToday)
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

        val rollover = StepCalculationEngine.onDateRolloverCheck(
            currentState = yesterdayState,
            todayDate = "2026-11-30"
        )

        assertNotNull(rollover.archivedPreviousDay)
        assertEquals("2026-11-29", rollover.archivedPreviousDay?.date)
        assertEquals(11_350L, rollover.archivedPreviousDay?.steps)
        assertEquals(5_400L, rollover.archivedPreviousDay?.durationSeconds)

        assertEquals("2026-11-30", rollover.newState.activeDate)
        assertEquals(0L, rollover.newState.accumulatedStepsToday)
        assertEquals(50_000L, rollover.newState.lastRawSensorValue)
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
