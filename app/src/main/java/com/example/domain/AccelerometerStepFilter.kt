package com.example.domain

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Signal-processed accelerometer step detector used strictly as a fallback when hardware
 * TYPE_STEP_COUNTER and TYPE_STEP_DETECTOR sensors are unavailable on the device.
 *
 * Tuned to capture gentle/small/slow indoor steps as well as normal outdoor walking while
 * rejecting random hand shakes, pocket jolts, and continuous vehicle vibrations.
 */
class AccelerometerStepFilter {

    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = 0f
    private var hasGravityEstimate = false

    private val smaWindow = FloatArray(SMA_WINDOW_SIZE)
    private var smaIndex = 0
    private var smaCount = 0

    private var prevFiltered = 0f
    private var prevPrevFiltered = 0f
    private var runningValley = 0f
    private var runningNoiseFloor = 0.25f

    private var lastAcceptedStepMs = 0L
    private var pendingFirstStepMs = 0L
    private var inWalkingRhythm = false

    // Ring buffer of recent oscillation peak timestamps for shake/vehicle vibration rejection
    private val recentPeakTimestamps = LongArray(VIBRATION_WINDOW_COUNT)
    private var peakRingIndex = 0
    private var peakRingCount = 0

    /**
     * Processes one raw accelerometer sample (m/s^2) at [timestampMs].
     *
     * @param activeGpsSpeedMps Optional live GPS speed in m/s; when > 3.6 m/s (~13 km/h),
     *                          accelerometer fallback suppresses counting to prevent vehicle false steps.
     * @return Number of newly confirmed genuine walking steps (0, 1, or 2 when rhythm first locks).
     */
    fun processSample(
        ax: Float,
        ay: Float,
        az: Float,
        timestampMs: Long,
        activeGpsSpeedMps: Float? = null
    ): Int {
        if (activeGpsSpeedMps != null && activeGpsSpeedMps > MAX_WALKING_SPEED_MPS) {
            resetRhythmState()
            return 0
        }

        if (!hasGravityEstimate) {
            gravityX = ax
            gravityY = ay
            gravityZ = az
            hasGravityEstimate = true
            return 0
        }

        // 1. Low-pass filter isolates gravity vector
        gravityX = GRAVITY_ALPHA * gravityX + (1f - GRAVITY_ALPHA) * ax
        gravityY = GRAVITY_ALPHA * gravityY + (1f - GRAVITY_ALPHA) * ay
        gravityZ = GRAVITY_ALPHA * gravityZ + (1f - GRAVITY_ALPHA) * az

        // 2. Linear acceleration projected onto gravity axis (bipedal vertical heel strike)
        val linX = ax - gravityX
        val linY = ay - gravityY
        val linZ = az - gravityZ
        val gravMag = sqrt(gravityX * gravityX + gravityY * gravityY + gravityZ * gravityZ)
            .coerceAtLeast(1f)
        val verticalAccel = (linX * gravityX + linY * gravityY + linZ * gravityZ) / gravMag
        val totalLinMag = sqrt(linX * linX + linY * linY + linZ * linZ)

        // Violent shake / drop spike rejection
        if (totalLinMag > MAX_HUMAN_STEP_ACCEL_MPS2) {
            resetRhythmState()
            return 0
        }

        // Combine vertical bounce (70%) + total linear magnitude (30%) so small/gentle steps
        // remain detectable regardless of phone orientation in pocket or hand.
        val signal = verticalAccel * 0.7f + (totalLinMag - 0.35f) * 0.3f

        // 3. 4-sample moving average cleans sensor jitter without flattening gentle steps
        smaWindow[smaIndex] = signal
        smaIndex = (smaIndex + 1) % SMA_WINDOW_SIZE
        if (smaCount < SMA_WINDOW_SIZE) smaCount++
        var sum = 0f
        for (i in 0 until smaCount) sum += smaWindow[i]
        val filtered = sum / smaCount

        if (filtered < runningValley) {
            runningValley = filtered
        }
        // Slowly adapt noise floor when signal is quiet
        if (abs(filtered) < 0.8f) {
            runningNoiseFloor = 0.96f * runningNoiseFloor + 0.04f * abs(filtered)
        }

        var confirmedSteps = 0

        // 4. Local peak detection: prevFiltered is strictly higher than neighbors
        val isLocalPeak = prevFiltered > prevPrevFiltered && prevFiltered >= filtered
        if (isLocalPeak) {
            val peakValue = prevFiltered
            val prominence = peakValue - runningValley
            val dynamicThreshold = (MIN_PEAK_THRESHOLD_MPS2 + runningNoiseFloor * 0.5f)
                .coerceIn(MIN_PEAK_THRESHOLD_MPS2, 2.2f)

            // Record every noticeable oscillation peak to detect high-frequency vehicle vibration / shaking
            if (peakValue > 0.65f) {
                recordOscillationPeak(timestampMs)
            }

            val isHighFreqVibration = isHighFrequencyChatter(timestampMs)
            val passesAmplitude = peakValue >= dynamicThreshold && prominence >= MIN_PROMINENCE_MPS2

            if (passesAmplitude && !isHighFreqVibration) {
                confirmedSteps = evaluateCadenceAndConfirm(timestampMs)
                runningValley = filtered
            } else if (isHighFreqVibration) {
                resetRhythmState()
            }
        }

        prevPrevFiltered = prevFiltered
        prevFiltered = filtered
        return confirmedSteps
    }

    private fun evaluateCadenceAndConfirm(timestampMs: Long): Int {
        // Expire stale walking rhythm if user stopped walking for > 1.8 seconds
        if (inWalkingRhythm && lastAcceptedStepMs > 0L && (timestampMs - lastAcceptedStepMs) > RHYTHM_TIMEOUT_MS) {
            inWalkingRhythm = false
            pendingFirstStepMs = 0L
        }

        if (inWalkingRhythm) {
            val deltaMs = timestampMs - lastAcceptedStepMs
            return if (deltaMs in MIN_STEP_INTERVAL_MS..MAX_STEP_INTERVAL_MS) {
                lastAcceptedStepMs = timestampMs
                1
            } else if (deltaMs > MAX_STEP_INTERVAL_MS) {
                // Slow pause then restart -> require fresh 2-step rhythm confirmation
                inWalkingRhythm = false
                pendingFirstStepMs = timestampMs
                0
            } else {
                // Too fast (< 280ms) -> bounce or shake harmonic, ignore
                0
            }
        }

        // Not yet in confirmed walking rhythm: buffer first candidate step
        if (pendingFirstStepMs == 0L) {
            pendingFirstStepMs = timestampMs
            return 0
        }

        val intervalFromFirst = timestampMs - pendingFirstStepMs
        return when {
            intervalFromFirst in MIN_STEP_INTERVAL_MS..MAX_STEP_INTERVAL_MS -> {
                // Two rhythmic bipedal steps confirmed -> credit both genuine steps!
                inWalkingRhythm = true
                lastAcceptedStepMs = timestampMs
                pendingFirstStepMs = 0L
                2
            }
            intervalFromFirst > MAX_STEP_INTERVAL_MS -> {
                // Previous candidate expired (was an isolated bump/pickup); treat current as new candidate
                pendingFirstStepMs = timestampMs
                0
            }
            else -> {
                // Too rapid (< 280ms) -> phone shake, reject
                0
            }
        }
    }

    private fun recordOscillationPeak(timestampMs: Long) {
        recentPeakTimestamps[peakRingIndex] = timestampMs
        peakRingIndex = (peakRingIndex + 1) % VIBRATION_WINDOW_COUNT
        if (peakRingCount < VIBRATION_WINDOW_COUNT) peakRingCount++
    }

    private fun isHighFrequencyChatter(nowMs: Long): Boolean {
        if (peakRingCount < VIBRATION_WINDOW_COUNT) return false
        var recentWithinOneSec = 0
        for (i in 0 until peakRingCount) {
            if (nowMs - recentPeakTimestamps[i] <= 1_000L) {
                recentWithinOneSec++
            }
        }
        // Walking produces at most ~3.5 steps/sec; >= 6 peaks/sec indicates shaking or vehicle vibration
        return recentWithinOneSec >= VIBRATION_WINDOW_COUNT
    }

    fun resetRhythmState() {
        inWalkingRhythm = false
        pendingFirstStepMs = 0L
        runningValley = 0f
    }

    companion object {
        private const val GRAVITY_ALPHA = 0.96f             // ~0.33 Hz cutoff at 50 Hz preserves slow/gentle steps
        private const val SMA_WINDOW_SIZE = 4
        private const val MIN_PEAK_THRESHOLD_MPS2 = 0.85f   // Sensitive enough for gentle/short indoor steps
        private const val MIN_PROMINENCE_MPS2 = 0.70f       // Clear peak-to-valley separation
        private const val MAX_HUMAN_STEP_ACCEL_MPS2 = 18.0f // Rejects violent hand shaking / phone drops
        private const val MIN_STEP_INTERVAL_MS = 280L       // ~214 spm brisk upper limit
        private const val MAX_STEP_INTERVAL_MS = 1_450L     // ~41 spm very slow/gentle walking lower limit
        private const val RHYTHM_TIMEOUT_MS = 1_850L
        private const val VIBRATION_WINDOW_COUNT = 6        // 6+ oscillations/sec -> shake or engine vibration
        private const val MAX_WALKING_SPEED_MPS = 3.6f      // ~13 km/h upper speed guard against vehicles
    }
}
