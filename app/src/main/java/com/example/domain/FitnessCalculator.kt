package com.example.domain

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Scientifically grounded walking distance, calorie expenditure, and cadence calculations.
 */
object FitnessCalculator {

    private const val AVERAGE_WALKING_STEPS_PER_SECOND = 1.8 // ~108 steps/min brisk/moderate walk
    private const val CONTINUOUS_WALK_MAX_GAP_MS = 15_000L

    /**
     * Estimates stride length in centimeters from user height (standard anthropometric factor 0.415).
     */
    fun estimateStrideLengthCm(heightCm: Float): Float {
        return (heightCm.coerceIn(120f, 230f) * 0.415f).roundToInt().toFloat()
    }

    /**
     * Computes walking distance in kilometers from step count and stride length (cm).
     */
    fun calculateDistanceKm(steps: Long, strideLengthCm: Float): Double {
        if (steps <= 0L) return 0.0
        val meters = steps * (strideLengthCm.coerceIn(40f, 120f) / 100.0)
        return meters / 1000.0
    }

    /**
     * Computes estimated calories burned (kcal) while walking using body weight and distance.
     * Standard walking expenditure is ~0.75 kcal per kg of body weight per kilometer.
     */
    fun calculateCaloriesKcal(steps: Long, strideLengthCm: Float, weightKg: Float): Double {
        if (steps <= 0L) return 0.0
        val distanceKm = calculateDistanceKm(steps, strideLengthCm)
        return distanceKm * weightKg.coerceIn(30f, 200f) * 0.75
    }

    /**
     * Computes additional active walking duration in milliseconds for an observed step increment.
     * - If events arrive continuously (<= 15s apart), credits actual elapsed walking time.
     * - If the hardware sensor hub batched steps while the CPU slept (> 15s gap), estimates
     *   realistic active walking duration from the step delta capped by actual elapsed time.
     */
    fun calculateDurationIncrementMs(
        stepDelta: Long,
        lastEventTimestampMs: Long,
        nowMs: Long
    ): Long {
        if (stepDelta <= 0L) return 0L
        val estimatedFromCadenceMs = ((stepDelta / AVERAGE_WALKING_STEPS_PER_SECOND) * 1000.0).toLong()
            .coerceAtLeast(500L)

        if (lastEventTimestampMs <= 0L || nowMs <= lastEventTimestampMs) {
            return estimatedFromCadenceMs
        }

        val elapsedMs = nowMs - lastEventTimestampMs
        return if (elapsedMs <= CONTINUOUS_WALK_MAX_GAP_MS) {
            elapsedMs
        } else {
            min(elapsedMs, estimatedFromCadenceMs)
        }
    }

    /**
     * Computes average walking cadence in steps per minute when duration is available.
     */
    fun calculateAverageCadenceSpm(steps: Long, durationSeconds: Long): Int {
        if (steps <= 0L || durationSeconds < 10L) return 0
        return ((steps.toDouble() / durationSeconds) * 60.0).roundToInt()
    }
}
