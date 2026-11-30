package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "walking_sessions")
data class WalkingSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val date: String, // ISO yyyy-MM-dd
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationSeconds: Long,
    val steps: Long,
    val gpsDistanceMeters: Double,
    val estimatedDistanceMeters: Double,
    val usedGpsDistance: Boolean,
    val averageSpeedKmh: Double,
    val maxSpeedKmh: Double,
    val caloriesKcal: Double,
    val calibratedStrideCm: Float?,
    val routePointsEncoded: String
) {
    val primaryDistanceMeters: Double
        get() = if (usedGpsDistance && gpsDistanceMeters > 0.0) {
            gpsDistanceMeters
        } else {
            estimatedDistanceMeters
        }

    val primaryDistanceKm: Double
        get() = primaryDistanceMeters / 1000.0
}
