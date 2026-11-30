package com.example

import android.app.Application
import com.example.data.local.StepTrackerDatabase
import com.example.data.preferences.StepPreferencesStore
import com.example.data.repository.StepRepository
import com.example.service.StepNotificationHelper

class StepTrackerApplication : Application() {

    val database: StepTrackerDatabase by lazy {
        StepTrackerDatabase.getInstance(this)
    }

    val preferencesStore: StepPreferencesStore by lazy {
        StepPreferencesStore(this)
    }

    val stepRepository: StepRepository by lazy {
        StepRepository(
            dailyStepDao = database.dailyStepDao(),
            walkingSessionDao = database.walkingSessionDao(),
            preferencesStore = preferencesStore
        )
    }

    override fun onCreate() {
        super.onCreate()
        StepNotificationHelper.ensureChannels(this)
    }
}
