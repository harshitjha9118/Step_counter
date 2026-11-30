package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DailyStepEntity::class, WalkingSessionEntity::class],
    version = 2,
    exportSchema = false
)
abstract class StepTrackerDatabase : RoomDatabase() {
    abstract fun dailyStepDao(): DailyStepDao
    abstract fun walkingSessionDao(): WalkingSessionDao

    companion object {
        @Volatile
        private var INSTANCE: StepTrackerDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE daily_steps ADD COLUMN gpsDistanceKm REAL NOT NULL DEFAULT 0.0"
                )
                db.execSQL(
                    "ALTER TABLE daily_steps ADD COLUMN gpsSteps INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS walking_sessions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        date TEXT NOT NULL,
                        startTimeMs INTEGER NOT NULL,
                        endTimeMs INTEGER NOT NULL,
                        durationSeconds INTEGER NOT NULL,
                        steps INTEGER NOT NULL,
                        gpsDistanceMeters REAL NOT NULL,
                        estimatedDistanceMeters REAL NOT NULL,
                        usedGpsDistance INTEGER NOT NULL,
                        averageSpeedKmh REAL NOT NULL,
                        maxSpeedKmh REAL NOT NULL,
                        caloriesKcal REAL NOT NULL,
                        calibratedStrideCm REAL,
                        routePointsEncoded TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): StepTrackerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StepTrackerDatabase::class.java,
                    "harsh_step_tracker.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
