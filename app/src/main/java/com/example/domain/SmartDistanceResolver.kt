package com.example.domain

enum class DistanceSource(val badgeLabel: String) {
    GPS("GPS"),
    ESTIMATED("Estimated"),
    HYBRID("GPS + Est.")
}

data class SmartDistanceResult(
    val distanceKm: Double,
    val source: DistanceSource
) {
    val distanceMeters: Double get() = distanceKm * 1000.0
}

/**
 * Enforces strict single-source distance attribution so GPS distance and step-estimated distance
 * are NEVER double-counted for the same steps.
 */
object SmartDistanceResolver {

    /**
     * Resolves distance for an active or completed walking session.
     * Priority:
     * 1. Reliable GPS distance when available (> 0 meters).
     * 2. Calibrated stride length * actual session steps when GPS is unavailable.
     */
    fun resolveSessionDistance(
        gpsDistanceMeters: Double,
        sessionSteps: Long,
        strideLengthCm: Float,
        isGpsAvailable: Boolean
    ): SmartDistanceResult {
        if (isGpsAvailable && gpsDistanceMeters > 0.0) {
            return SmartDistanceResult(
                distanceKm = gpsDistanceMeters / 1000.0,
                source = DistanceSource.GPS
            )
        }
        return SmartDistanceResult(
            distanceKm = FitnessCalculator.calculateDistanceKm(sessionSteps, strideLengthCm),
            source = DistanceSource.ESTIMATED
        )
    }

    /**
     * Resolves today's total walking distance without ever adding GPS distance and step-estimated
     * distance together for overlapping steps.
     *
     * Formula:
     *   nonGpsSteps = max(0, totalSteps - gpsSteps)
     *   totalDistanceKm = gpsDistanceKm + estimate(nonGpsSteps, strideLengthCm)
     */
    fun resolveDailyDistance(
        totalSteps: Long,
        gpsDistanceKm: Double,
        gpsSteps: Long,
        strideLengthCm: Float,
        isActiveGpsSessionRunning: Boolean = false
    ): SmartDistanceResult {
        val safeGpsKm = gpsDistanceKm.coerceAtLeast(0.0)
        val safeGpsSteps = gpsSteps.coerceIn(0L, totalSteps.coerceAtLeast(0L))
        val nonGpsSteps = (totalSteps - safeGpsSteps).coerceAtLeast(0L)
        val nonGpsKm = FitnessCalculator.calculateDistanceKm(nonGpsSteps, strideLengthCm)
        val combinedKm = safeGpsKm + nonGpsKm

        val source = when {
            safeGpsKm > 0.0 && nonGpsSteps == 0L -> DistanceSource.GPS
            safeGpsKm > 0.0 && isActiveGpsSessionRunning -> DistanceSource.GPS
            safeGpsKm > 0.0 && nonGpsSteps > 0L -> DistanceSource.HYBRID
            else -> DistanceSource.ESTIMATED
        }

        return SmartDistanceResult(
            distanceKm = combinedKm,
            source = source
        )
    }
}
