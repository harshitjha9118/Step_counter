package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.StepTrackerApplication
import com.example.service.StepNotificationHelper
import com.example.service.StepPermissionHelper
import com.example.service.StepSensorInfo
import com.example.service.StepTrackingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Restores step counter hardware baselines after a device reboot and resumes background
 * step tracking if enabled and permitted.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_LOCKED_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                val app = appContext as? StepTrackerApplication ?: return@launch
                val repository = app.stepRepository

                if (action == Intent.ACTION_BOOT_COMPLETED ||
                    action == Intent.ACTION_LOCKED_BOOT_COMPLETED
                ) {
                    repository.handleDeviceReboot()
                }

                val settings = repository.getUserSettings()
                val sensorInfo = StepSensorInfo.inspect(appContext)
                val hasPerm = !sensorInfo.requiresActivityRecognitionPermission ||
                    StepPermissionHelper.hasActivityRecognitionPermission(appContext)

                if (settings.backgroundTrackingEnabled && sensorInfo.isAnyStepTrackingAvailable) {
                    if (hasPerm) {
                        StepTrackingService.start(appContext)
                    } else if (settings.permissionReminderEnabled) {
                        StepNotificationHelper.notifyPermissionMissing(appContext)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
