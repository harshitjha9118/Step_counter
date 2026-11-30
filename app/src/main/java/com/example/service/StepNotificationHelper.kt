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
import java.text.NumberFormat
import java.util.Locale

object StepNotificationHelper {
    const val TRACKING_CHANNEL_ID = "harsh_step_tracking_channel"
    const val GOAL_CHANNEL_ID = "harsh_step_goal_channel"
    const val TRACKING_NOTIFICATION_ID = 1001
    const val GOAL_NOTIFICATION_ID = 1002

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return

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

    fun buildTrackingNotification(
        context: Context,
        steps: Long,
        goal: Int,
        distanceKm: Double,
        caloriesKcal: Double
    ): Notification {
        ensureChannels(context)
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val numberFormatter = NumberFormat.getIntegerInstance(Locale.getDefault())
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
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setProgress(goal.coerceAtLeast(1), steps.toInt().coerceAtMost(goal.coerceAtLeast(1)), false)
            .build()
    }

    fun notifyGoalReached(context: Context, steps: Long, goal: Int) {
        if (!StepPermissionHelper.hasNotificationPermission(context)) return
        ensureChannels(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            1,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val formatter = NumberFormat.getIntegerInstance(Locale.getDefault())
        val notification = NotificationCompat.Builder(context, GOAL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_steps)
            .setContentTitle(context.getString(R.string.notification_goal_reached_title))
            .setContentText(
                "You reached ${formatter.format(steps)} steps and completed your ${formatter.format(goal)} step goal!"
            )
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.notify(GOAL_NOTIFICATION_ID, notification)
    }
}
