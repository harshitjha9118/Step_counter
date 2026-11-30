package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.DateUtils
import java.text.NumberFormat
import java.util.Locale

object StepNotificationHelper {
    const val TRACKING_CHANNEL_ID = "step_tracking_channel"
    const val GOAL_CHANNEL_ID = "step_goal_channel"
    const val TRACKING_NOTIFICATION_ID = 1001
    const val GOAL_NOTIFICATION_ID = 1002
    const val SESSION_STOPPED_NOTIFICATION_ID = 1003
    const val PERMISSION_MISSING_NOTIFICATION_ID = 1004

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return

            manager.deleteNotificationChannel("harsh_step_tracking_channel")
            manager.deleteNotificationChannel("harsh_step_goal_channel")

            val trackingChannel = NotificationChannel(
                TRACKING_CHANNEL_ID,
                context.getString(R.string.notification_channel_tracking_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_tracking_desc)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }

            val goalChannel = NotificationChannel(
                GOAL_CHANNEL_ID,
                context.getString(R.string.notification_channel_goal_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_goal_desc)
            }

            manager.createNotificationChannel(trackingChannel)
            manager.createNotificationChannel(goalChannel)
        }
    }

    private fun openAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun buildTrackingNotification(
        context: Context,
        steps: Long,
        goal: Int,
        distanceKm: Double,
        caloriesKcal: Double,
        activeSession: ActiveWalkingSessionState? = null
    ): Notification {
        ensureChannels(context)
        val numberFormatter = NumberFormat.getIntegerInstance(Locale.getDefault())

        if (activeSession != null && activeSession.isRunningOrPaused) {
            val statusLabel = if (activeSession.status == WalkingSessionStatus.PAUSED) {
                "Walking Paused"
            } else {
                "Walking Session Active"
            }
            val distText = if (activeSession.primaryDistanceMeters < 1000.0) {
                String.format(Locale.getDefault(), "%.0f m", activeSession.primaryDistanceMeters)
            } else {
                String.format(Locale.getDefault(), "%.2f km", activeSession.primaryDistanceKm)
            }
            val detail = String.format(
                Locale.getDefault(),
                "%s (%s) • %s steps • %.1f km/h • %s",
                distText,
                activeSession.distanceSource.badgeLabel,
                numberFormatter.format(activeSession.sessionSteps),
                activeSession.currentSpeedKmh,
                DateUtils.formatDurationDetailed(activeSession.activeDurationSeconds)
            )

            return NotificationCompat.Builder(context, TRACKING_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_steps)
                .setContentTitle(statusLabel)
                .setContentText(detail)
                .setContentIntent(openAppPendingIntent(context, 10))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_WORKOUT)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .build()
        }

        val formattedSteps = numberFormatter.format(steps)
        val formattedGoal = numberFormatter.format(goal)
        val progressPercent = if (goal > 0) ((steps * 100) / goal).toInt().coerceIn(0, 100) else 0
        val summaryLine = String.format(
            Locale.getDefault(),
            "Goal %s (%d%%) • %.2f km • %.0f kcal",
            formattedGoal,
            progressPercent,
            distanceKm,
            caloriesKcal
        )

        return NotificationCompat.Builder(context, TRACKING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_steps)
            .setContentTitle("$formattedSteps steps today")
            .setContentText(summaryLine)
            .setContentIntent(openAppPendingIntent(context, 0))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setProgress(goal.coerceAtLeast(1), steps.toInt().coerceAtMost(goal.coerceAtLeast(1)), false)
            .build()
    }

    fun notifyGoalReached(context: Context, userName: String, steps: Long, goal: Int) {
        if (!StepPermissionHelper.hasNotificationPermission(context)) return
        ensureChannels(context)

        val formatter = NumberFormat.getIntegerInstance(Locale.getDefault())
        val notification = NotificationCompat.Builder(context, GOAL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_steps)
            .setContentTitle(context.getString(R.string.notification_goal_reached_title))
            .setContentText(
                "Awesome work, $userName! You hit ${formatter.format(steps)} steps and completed your ${formatter.format(goal)} daily goal."
            )
            .setContentIntent(openAppPendingIntent(context, 1))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        context.getSystemService(NotificationManager::class.java)
            ?.notify(GOAL_NOTIFICATION_ID, notification)
    }

    fun notifySessionStopped(
        context: Context,
        steps: Long,
        distanceMeters: Double,
        durationSeconds: Long,
        calibratedStrideCm: Float?
    ) {
        if (!StepPermissionHelper.hasNotificationPermission(context)) return
        ensureChannels(context)

        val formatter = NumberFormat.getIntegerInstance(Locale.getDefault())
        val distStr = if (distanceMeters < 1000.0) {
            String.format(Locale.getDefault(), "%.0f m", distanceMeters)
        } else {
            String.format(Locale.getDefault(), "%.2f km", distanceMeters / 1000.0)
        }
        val calSuffix = calibratedStrideCm?.let {
            String.format(Locale.getDefault(), " • Stride calibrated: %.1f cm", it)
        }.orEmpty()

        val notification = NotificationCompat.Builder(context, GOAL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_steps)
            .setContentTitle(context.getString(R.string.notification_session_stopped_title))
            .setContentText(
                "$distStr • ${formatter.format(steps)} steps • ${DateUtils.formatDurationDetailed(durationSeconds)}$calSuffix"
            )
            .setContentIntent(openAppPendingIntent(context, 2))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        context.getSystemService(NotificationManager::class.java)
            ?.notify(SESSION_STOPPED_NOTIFICATION_ID, notification)
    }

    fun notifyPermissionMissing(context: Context) {
        if (!StepPermissionHelper.hasNotificationPermission(context)) return
        ensureChannels(context)

        val notification = NotificationCompat.Builder(context, GOAL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_steps)
            .setContentTitle(context.getString(R.string.notification_permission_missing_title))
            .setContentText(context.getString(R.string.notification_permission_missing_body))
            .setContentIntent(openAppPendingIntent(context, 3))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        context.getSystemService(NotificationManager::class.java)
            ?.notify(PERMISSION_MISSING_NOTIFICATION_ID, notification)
    }
}
