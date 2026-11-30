package com.example.domain

import kotlin.math.roundToInt

enum class StrideCalibrationSource(val label: String) {
    HEIGHT_ESTIMATE("Height Estimate"),
    AUTO_GPS("GPS Auto-Calibrated"),
    MANUAL("Manual")
}

data class StrideCalibrationBuffer(
    val reliableGpsMeters: Double = 0.0,
    val reliableSteps: Long = 0L,
    val lastCalibratedStrideCm: Float? = null
) {
    val progressFraction: Float
        get() = (reliableSteps.toFloat() / StrideCalibrationEngine.MIN_CALIBRATION_STEPS.toFloat())
            .coerceIn(0f, 1f)

    val isReadyToCalibrate: Boolean
        get() = reliableSteps >= StrideCalibrationEngine.MIN_CALIBRATION_STEPS &&
            reliableGpsMeters >= StrideCalibrationEngine.MIN_CALIBRATION_DISTANCE_METERS
}

data class CalibrationUpdateOutcome(
    val updatedBuffer: StrideCalibrationBuffer,
    val newlyCalibratedStrideCm: Float? = null
)

/**
 * Automatic stride length calibration engine driven strictly by reliable GPS distance
 * and genuine hardware step counts.
 *
 * Formula: Stride Length (cm) = GPS Distance (meters) * 100 / Total Steps
 */
object StrideCalibrationEngine {

    const val MIN_CALIBRATION_STEPS = 100L
    const val MIN_CALIBRATION_DISTANCE_METERS = 35.0
    const val MAX_CALIBRATION_ACCURACY_METERS = 10.0f

    private const val MIN_WALKING_SPEED_MPS = 0.45f     // ~1.6 km/h (excludes stationary drift)
    private const val MAX_WALKING_SPEED_MPS = 2.65f     // ~9.5 km/h (excludes cycling/driving)
    private const val MIN_SEGMENT_IMPLIED_STRIDE_CM = 35.0
    private const val MAX_SEGMENT_IMPLIED_STRIDE_CM = 125.0
    const val MIN_VALID_STRIDE_CM = 40f
    const val MAX_VALID_STRIDE_CM = 115f

    /**
     * Feeds a high-precision GPS segment and matching genuine step delta into the calibration buffer.
     * Rejects unreliable GPS fixes, stationary drift, vehicle speed, or mismatched step/distance noise.
     */
    fun accumulateReliableSegment(
        buffer: StrideCalibrationBuffer,
        gpsSegmentMeters: Double,
        stepDelta: Long,
        gpsAccuracyMeters: Float,
        walkingSpeedMps: Float,
        isUserActivelyWalking: Boolean,
        existingCalibratedStrideCm: Float?
    ): CalibrationUpdateOutcome {
        if (!isUserActivelyWalking) {
            return CalibrationUpdateOutcome(buffer)
        }
        if (gpsAccuracyMeters <= 0f || gpsAccuracyMeters > MAX_CALIBRATION_ACCURACY_METERS) {
            return CalibrationUpdateOutcome(buffer)
        }
        if (walkingSpeedMps !in MIN_WALKING_SPEED_MPS..MAX_WALKING_SPEED_MPS) {
            return CalibrationUpdateOutcome(buffer)
        }
        if (gpsSegmentMeters <= 0.0 || stepDelta <= 0L) {
            return CalibrationUpdateOutcome(buffer)
        }

        // Guard against GPS multipath jumps or sensor glitches on an individual segment
        val segmentImpliedStrideCm = (gpsSegmentMeters * 100.0) / stepDelta.toDouble()
        if (segmentImpliedStrideCm !in MIN_SEGMENT_IMPLIED_STRIDE_CM..MAX_SEGMENT_IMPLIED_STRIDE_CM) {
            return CalibrationUpdateOutcome(buffer)
        }

        val nextBuffer = buffer.copy(
            reliableGpsMeters = buffer.reliableGpsMeters + gpsSegmentMeters,
            reliableSteps = buffer.reliableSteps + stepDelta
        )

        if (!nextBuffer.isReadyToCalibrate) {
            return CalibrationUpdateOutcome(nextBuffer)
        }

        val rawMeasuredStrideCm = ((nextBuffer.reliableGpsMeters * 100.0) / nextBuffer.reliableSteps.toDouble())
            .toFloat()
            .coerceIn(MIN_VALID_STRIDE_CM, MAX_VALID_STRIDE_CM)

        val blendedStrideCm = if (existingCalibratedStrideCm != null &&
            existingCalibratedStrideCm in MIN_VALID_STRIDE_CM..MAX_VALID_STRIDE_CM
        ) {
            // Smooth exponential update to prevent sudden jumps across walks
            ((existingCalibratedStrideCm * 0.65f) + (rawMeasuredStrideCm * 0.35f))
                .coerceIn(MIN_VALID_STRIDE_CM, MAX_VALID_STRIDE_CM)
        } else {
            rawMeasuredStrideCm
        }

        val roundedStride = (blendedStrideCm * 10f).roundToInt() / 10f

        return CalibrationUpdateOutcome(
            updatedBuffer = nextBuffer.copy(lastCalibratedStrideCm = roundedStride),
            newlyCalibratedStrideCm = roundedStride
        )
    }
}
