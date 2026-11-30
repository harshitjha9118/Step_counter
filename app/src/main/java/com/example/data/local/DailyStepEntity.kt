package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_steps")
data class DailyStepEntity(
    @PrimaryKey
    val date: String, // ISO yyyy-MM-dd
    val steps: Long,
    val goal: Int,
    val distanceKm: Double,
    val caloriesKcal: Double,
    val durationSeconds: Long,
    val updatedAtMs: Long
)
