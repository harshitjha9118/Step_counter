package com.example.domain

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class RoutePoint(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val speedMps: Float,
    val timestampMs: Long
)

enum class GpsSignalQuality(val label: String) {
    OFF("GPS Off"),
    SEARCHING("Acquiring GPS..."),
    EXCELLENT("Excellent"),
    GOOD("Good"),
    FAIR("Fair"),
    WEAK("Weak Signal")
}

data class GpsSegmentResult(
    val accepted: Boolean,
    val distanceDeltaMeters: Double = 0.0,
    val smoothedSpeedMps: Float = 0f,
    val isCalibrationGrade: Boolean = false
)

/**
 * Filters raw Android Fused Location Provider fixes to eliminate stationary GPS drift,
 * poor accuracy jumps, and impossible teleport spikes while measuring true walking distance.
 */
class GpsRouteFilter {

    private var lastAcceptedPoint: RoutePoint? = null
    private var smoothedSpeedMps: Float = 0f

    fun reset() {
        lastAcceptedPoint = null
        smoothedSpeedMps = 0f
    }

    fun processFix(point: RoutePoint): GpsSegmentResult {
        // Reject fixes with unacceptable horizontal accuracy (> 25m)
        if (point.accuracyMeters <= 0f || point.accuracyMeters > MAX_ROUTE_ACCURACY_METERS) {
            return GpsSegmentResult(accepted = false, smoothedSpeedMps = smoothedSpeedMps)
        }

        val prev = lastAcceptedPoint
        if (prev == null) {
            lastAcceptedPoint = point
            smoothedSpeedMps = if (point.speedMps in 0.2f..MAX_WALKING_TELEPORT_MPS) point.speedMps else 0f
            return GpsSegmentResult(
                accepted = true,
                distanceDeltaMeters = 0.0,
                smoothedSpeedMps = smoothedSpeedMps,
                isCalibrationGrade = point.accuracyMeters <= StrideCalibrationEngine.MAX_CALIBRATION_ACCURACY_METERS
            )
        }

        val elapsedSec = ((point.timestampMs - prev.timestampMs) / 1000.0).coerceAtLeast(0.1)
        val rawDistanceM = distanceMetersBetween(
            prev.latitude,
            prev.longitude,
            point.latitude,
            point.longitude
        )

        // Stationary drift suppression: ignore micro-jitter smaller than accuracy-weighted floor
        val driftFloorMeters = max(MIN_MOVEMENT_METERS, point.accuracyMeters * 0.40)
        if (rawDistanceM < driftFloorMeters) {
            // Decay displayed speed gently toward 0 when user is standing still
            smoothedSpeedMps *= 0.45f
            if (smoothedSpeedMps < 0.15f) smoothedSpeedMps = 0f
            return GpsSegmentResult(accepted = false, smoothedSpeedMps = smoothedSpeedMps)
        }

        // Implied speed check rejects sudden cell-tower / GPS teleport spikes (> 6.5 m/s ~ 23.4 km/h)
        val impliedSpeedMps = (rawDistanceM / elapsedSec).toFloat()
        if (impliedSpeedMps > MAX_WALKING_TELEPORT_MPS) {
            return GpsSegmentResult(accepted = false, smoothedSpeedMps = smoothedSpeedMps)
        }

        val instantSpeed = if (point.speedMps in 0.2f..MAX_WALKING_TELEPORT_MPS) {
            (point.speedMps * 0.6f + impliedSpeedMps * 0.4f)
        } else {
            impliedSpeedMps
        }
        smoothedSpeedMps = if (smoothedSpeedMps == 0f) {
            instantSpeed
        } else {
            smoothedSpeedMps * 0.55f + instantSpeed * 0.45f
        }

        lastAcceptedPoint = point
        val isCalibrationGrade =
            point.accuracyMeters <= StrideCalibrationEngine.MAX_CALIBRATION_ACCURACY_METERS &&
                prev.accuracyMeters <= StrideCalibrationEngine.MAX_CALIBRATION_ACCURACY_METERS

        return GpsSegmentResult(
            accepted = true,
            distanceDeltaMeters = rawDistanceM,
            smoothedSpeedMps = smoothedSpeedMps,
            isCalibrationGrade = isCalibrationGrade
        )
    }

    companion object {
        const val MAX_ROUTE_ACCURACY_METERS = 25.0f
        private const val MIN_MOVEMENT_METERS = 2.0
        private const val MAX_WALKING_TELEPORT_MPS = 6.5f

        fun classifySignal(isGpsActive: Boolean, accuracyMeters: Float?): GpsSignalQuality {
            if (!isGpsActive) return GpsSignalQuality.OFF
            val acc = accuracyMeters ?: return GpsSignalQuality.SEARCHING
            return when {
                acc <= 6f -> GpsSignalQuality.EXCELLENT
                acc <= 10f -> GpsSignalQuality.GOOD
                acc <= 20f -> GpsSignalQuality.FAIR
                else -> GpsSignalQuality.WEAK
            }
        }

        fun distanceMetersBetween(
            lat1: Double,
            lon1: Double,
            lat2: Double,
            lon2: Double
        ): Double {
            val earthRadiusMeters = 6_371_000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2.0) * sin(dLon / 2.0)
            val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
            return earthRadiusMeters * c
        }
    }
}

/**
 * Compact local-only polyline serializer for storing GPS walking routes inside Room SQLite.
 */
object RouteEncoder {
    fun encode(points: List<RoutePoint>): String {
        if (points.isEmpty()) return ""
        return points.joinToString(";") { pt ->
            "${pt.latitude},${pt.longitude}"
        }
    }

    fun decode(encoded: String): List<Pair<Double, Double>> {
        if (encoded.isBlank()) return emptyList()
        return encoded.split(";").mapNotNull { token ->
            val parts = token.split(",")
            if (parts.size != 2) return@mapNotNull null
            val lat = parts[0].toDoubleOrNull() ?: return@mapNotNull null
            val lng = parts[1].toDoubleOrNull() ?: return@mapNotNull null
            lat to lng
        }
    }
}
