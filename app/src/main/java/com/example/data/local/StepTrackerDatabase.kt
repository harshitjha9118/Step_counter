package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [DailyStepEntity::class],
    version = 1,
    exportSchema = false
)
abstract class StepTrackerDatabase : RoomDatabase() {
    abstract fun dailyStepDao(): DailyStepDao

    companion object {
        @Volatile
        private var INSTANCE: StepTrackerDatabase? = null

        fun getInstance(context: Context): StepTrackerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StepTrackerDatabase::class.java,
                    "harsh_step_tracker.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
