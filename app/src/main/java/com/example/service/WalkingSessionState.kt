package com.example.service

import com.example.domain.DistanceSource
import com.example.domain.GpsSignalQuality
import com.example.domain.RoutePoint
import com.example.domain.StrideCalibrationBuffer

enum class WalkingSessionStatus {
    IDLE,
    ACTIVE,
    PAUSED
}

data class ActiveWalkingSessionState(
    val status: WalkingSessionStatus = WalkingSessionStatus.IDLE,
    val startTimeMs: Long = 0L,
    val activeDurationSeconds: Long = 0L,
    val sessionSteps: Long = 0L,
    val gpsDistanceMeters: Double = 0.0,
    val estimatedDistanceMeters: Double = 0.0,
    val distanceSource: DistanceSource = DistanceSource.ESTIMATED,
    val currentSpeedKmh: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val gpsAccuracyMeters: Float? = null,
    val gpsSignalQuality: GpsSignalQuality = GpsSignalQuality.OFF,
    val routePoints: List<RoutePoint> = emptyList(),
    val calibrationBuffer: StrideCalibrationBuffer = StrideCalibrationBuffer(),
    val calibratedStrideDuringSessionCm: Float? = null
) {
    val isRunningOrPaused: Boolean
        get() = status != WalkingSessionStatus.IDLE

    val primaryDistanceMeters: Double
        get() = if (distanceSource == DistanceSource.GPS && gpsDistanceMeters > 0.0) {
            gpsDistanceMeters
        } else {
            estimatedDistanceMeters
        }

    val primaryDistanceKm: Double
        get() = primaryDistanceMeters / 1000.0
}
