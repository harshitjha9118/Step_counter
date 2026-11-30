package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.SensorsOff
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.DateUtils
import com.example.domain.DistanceSource
import com.example.domain.GpsSignalQuality
import com.example.service.ActiveSensorSource
import com.example.service.WalkingSessionStatus
import com.example.ui.components.CircularStepGauge
import com.example.ui.components.MiniWeeklySparkBars
import com.example.ui.theme.LocalFitnessColors
import com.example.viewmodel.StepTrackerUiState
import java.text.NumberFormat
import java.util.Locale

@Composable
fun HomeScreen(
    uiState: StepTrackerUiState,
    onRequestActivityPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onToggleBackgroundTracking: (Boolean) -> Unit,
    onNavigateToWalking: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fitnessColors = LocalFitnessColors.current
    val numberFormat = NumberFormat.getIntegerInstance(Locale.getDefault())
    val userName = uiState.userSettings.userName
    val session = uiState.activeWalkingSession

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Personalized Editorial Header: "Hello, Harsh!" + "Harsh's Smart Step Counter"
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = DateUtils.formatFullHeaderDate(uiState.todayIso).uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Hello, $userName!",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("home_greeting_text")
                    )
                    Text(
                        text = "${userName}'s Smart Step Counter",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("home_subtitle_text")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Live Sensor Status + GPS Status Pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SensorStatusBadge(
                            activeSource = uiState.activeSensorSource,
                            requiresPermission = uiState.sensorInfo.requiresActivityRecognitionPermission,
                            hasPermission = uiState.hasActivityPermission,
                            isServiceRunning = uiState.isServiceRunning
                        )
                        GpsStatusBadge(
                            sessionStatus = session.status,
                            signalQuality = session.gpsSignalQuality,
                            accuracyMeters = session.gpsAccuracyMeters,
                            hasLocationPermission = uiState.hasLocationPermission
                        )
                    }
                }
            }

            // Sensor Unavailable Card (only when zero sensors exist on device)
            item {
                AnimatedVisibility(visible = !uiState.sensorInfo.isAnyStepTrackingAvailable) {
                    DiagnosticAlertCard(
                        icon = Icons.Rounded.SensorsOff,
                        accentColor = MaterialTheme.colorScheme.error,
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        title = stringResource(R.string.sensor_missing_title),
                        description = stringResource(R.string.sensor_missing_desc),
                        primaryActionLabel = null,
                        onPrimaryAction = null,
                        secondaryActionLabel = null,
                        onSecondaryAction = null,
                        testTag = "sensor_unavailable_banner"
                    )
                }
            }

            // Activity Recognition Permission Card (Android 10+)
            item {
                AnimatedVisibility(
                    visible = uiState.sensorInfo.requiresActivityRecognitionPermission && !uiState.hasActivityPermission
                ) {
                    DiagnosticAlertCard(
                        icon = Icons.Rounded.Shield,
                        accentColor = fitnessColors.calorieAccent,
                        containerColor = fitnessColors.calorieContainer.copy(alpha = 0.75f),
                        title = stringResource(R.string.perm_activity_title),
                        description = stringResource(R.string.perm_activity_desc),
                        primaryActionLabel = stringResource(R.string.perm_grant_button),
                        onPrimaryAction = onRequestActivityPermission,
                        secondaryActionLabel = stringResource(R.string.perm_open_settings),
                        onSecondaryAction = onOpenAppSettings,
                        testTag = "activity_permission_banner"
                    )
                }
            }

            // Notification Permission Hint (Android 13+)
            item {
                AnimatedVisibility(
                    visible = uiState.hasActivityPermission && !uiState.hasNotificationPermission
                ) {
                    DiagnosticAlertCard(
                        icon = Icons.Rounded.NotificationsActive,
                        accentColor = fitnessColors.distanceAccent,
                        containerColor = fitnessColors.distanceContainer.copy(alpha = 0.65f),
                        title = stringResource(R.string.perm_notification_title),
                        description = stringResource(R.string.perm_notification_desc),
                        primaryActionLabel = stringResource(R.string.perm_grant_button),
                        onPrimaryAction = onRequestNotificationPermission,
                        secondaryActionLabel = null,
                        onSecondaryAction = null,
                        testTag = "notification_permission_banner"
                    )
                }
            }

            // Hero Circular Step Progress Gauge
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                        Color.Transparent
                                    )
                                )
                            )
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                shape = MaterialTheme.shapes.extraLarge
                            )
                            .padding(vertical = 22.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularStepGauge(
                                steps = uiState.todayRecord.steps,
                                goal = uiState.todayRecord.goal,
                                progressFraction = uiState.progressFraction,
                                isGoalReached = uiState.isGoalReached
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onNavigateToSettings)
                                    .testTag("home_adjust_goal_chip"),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Daily Goal: ${numberFormat.format(uiState.userSettings.dailyStepGoal)} steps",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = "Edit daily goal",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick GPS Walking Session Action Banner
            item {
                val isWalking = session.isRunningOrPaused
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .clickable(onClick = onNavigateToWalking)
                        .testTag("home_walking_session_cta"),
                    shape = MaterialTheme.shapes.large,
                    color = if (isWalking) {
                        fitnessColors.stepContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isWalking) fitnessColors.stepAccent.copy(alpha = 0.6f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(
                                        if (isWalking) fitnessColors.stepAccent
                                        else fitnessColors.stepContainer,
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isWalking) Icons.AutoMirrored.Rounded.DirectionsWalk else Icons.Rounded.PlayArrow,
                                    contentDescription = "Walking tracker",
                                    tint = if (isWalking) MaterialTheme.colorScheme.onPrimary else fitnessColors.stepAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (isWalking) {
                                        if (session.status == WalkingSessionStatus.PAUSED) {
                                            "Walking Session Paused"
                                        } else {
                                            "Live GPS Walking Session"
                                        }
                                    } else {
                                        "Start GPS Walking Session"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isWalking) {
                                        String.format(
                                            Locale.getDefault(),
                                            "%.2f km (%s) • %.1f km/h • %s",
                                            session.primaryDistanceKm,
                                            session.distanceSource.badgeLabel,
                                            session.currentSpeedKmh,
                                            DateUtils.formatDurationDetailed(session.activeDurationSeconds)
                                        )
                                    } else {
                                        "Track live route, speed & auto-calibrate stride length"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Open Walking Tracker",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // 3-Column Bento Metrics: Smart Distance (with GPS/Est badge), Calories, Active Time
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricBentoCard(
                        icon = Icons.Rounded.Route,
                        label = stringResource(R.string.metric_distance),
                        value = String.format(Locale.getDefault(), "%.2f", uiState.todayDistanceKm),
                        unit = "km",
                        badgeText = uiState.todayDistanceSource.badgeLabel,
                        badgeColor = if (uiState.todayDistanceSource == DistanceSource.GPS) {
                            fitnessColors.stepAccent
                        } else {
                            fitnessColors.distanceAccent
                        },
                        accentColor = fitnessColors.distanceAccent,
                        containerTint = fitnessColors.distanceContainer,
                        testTag = "metric_distance_card",
                        modifier = Modifier.weight(1f)
                    )
                    MetricBentoCard(
                        icon = Icons.Rounded.LocalFireDepartment,
                        label = stringResource(R.string.metric_calories),
                        value = String.format(Locale.getDefault(), "%.0f", uiState.todayRecord.caloriesKcal),
                        unit = "kcal",
                        badgeText = null,
                        badgeColor = fitnessColors.calorieAccent,
                        accentColor = fitnessColors.calorieAccent,
                        containerTint = fitnessColors.calorieContainer,
                        testTag = "metric_calories_card",
                        modifier = Modifier.weight(1f)
                    )
                    MetricBentoCard(
                        icon = Icons.Rounded.Timer,
                        label = stringResource(R.string.metric_duration),
                        value = DateUtils.formatDuration(uiState.todayRecord.durationSeconds),
                        unit = "active",
                        badgeText = null,
                        badgeColor = fitnessColors.durationAccent,
                        accentColor = fitnessColors.durationAccent,
                        containerTint = fitnessColors.durationContainer,
                        testTag = "metric_duration_card",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Walking Speed + Current Stride Length Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    InsightSmallCard(
                        icon = Icons.Rounded.Speed,
                        accent = fitnessColors.distanceAccent,
                        title = "Walking Speed",
                        value = String.format(Locale.getDefault(), "%.1f km/h", uiState.currentWalkingSpeedKmh),
                        subtitle = if (uiState.averageCadenceSpm > 0) "${uiState.averageCadenceSpm} spm avg" else "Cadence ready",
                        testTag = "metric_speed_card",
                        modifier = Modifier.weight(1f)
                    )
                    InsightSmallCard(
                        icon = Icons.Rounded.Straighten,
                        accent = fitnessColors.stepAccent,
                        title = "Stride Length",
                        value = String.format(Locale.getDefault(), "%.1f cm", uiState.userSettings.strideLengthCm),
                        subtitle = uiState.userSettings.strideCalibrationSource.label,
                        testTag = "metric_stride_card",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Streak + Background Tracking Control Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    InsightSmallCard(
                        icon = Icons.Rounded.Whatshot,
                        accent = fitnessColors.goldAccent,
                        title = "Goal Streak",
                        value = "${uiState.currentStreakDays} ${if (uiState.currentStreakDays == 1) "day" else "days"}",
                        subtitle = "Best: ${uiState.longestStreakDays}d",
                        testTag = "metric_streak_card",
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Background",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (uiState.isServiceRunning) "Running" else "Paused",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Screen-off",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.userSettings.backgroundTrackingEnabled,
                                onCheckedChange = onToggleBackgroundTracking,
                                modifier = Modifier.testTag("home_background_tracking_switch")
                            )
                        }
                    }
                }
            }

            // 7-Day Activity Snapshot Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .clickable(onClick = onNavigateToHistory)
                        .testTag("home_weekly_preview_card"),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Last 7 Days",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${numberFormat.format(uiState.last7DaysStats.totalSteps)} total steps",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "History",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Open History",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        MiniWeeklySparkBars(points = uiState.last7DaysStats.points)
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SensorStatusBadge(
    activeSource: ActiveSensorSource,
    requiresPermission: Boolean,
    hasPermission: Boolean,
    isServiceRunning: Boolean
) {
    val fitnessColors = LocalFitnessColors.current
    val isLive = activeSource != ActiveSensorSource.NONE && (!requiresPermission || hasPermission)
    val (label, dotColor, bgColor, icon) = when {
        activeSource == ActiveSensorSource.NONE -> BadgeStyle(
            "No Sensor",
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.errorContainer,
            Icons.Rounded.SensorsOff
        )
        requiresPermission && !hasPermission -> BadgeStyle(
            "Sensor Permission",
            fitnessColors.calorieAccent,
            fitnessColors.calorieContainer,
            Icons.Rounded.Shield
        )
        else -> BadgeStyle(
            if (isServiceRunning) activeSource.shortLabel else "${activeSource.shortLabel} (FG)",
            fitnessColors.stepAccent,
            fitnessColors.stepContainer,
            Icons.Rounded.Sensors
        )
    }

    val pulseAlpha = if (isLive) {
        val transition = rememberInfiniteTransition(label = "sensor_pulse")
        val alpha by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
            label = "sensor_dot"
        )
        alpha
    } else 1f

    Surface(
        shape = RoundedCornerShape(50),
        color = bgColor.copy(alpha = 0.85f),
        modifier = Modifier.testTag("sensor_status_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .alpha(pulseAlpha)
                    .background(dotColor, CircleShape)
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = dotColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = dotColor
            )
        }
    }
}

@Composable
private fun GpsStatusBadge(
    sessionStatus: WalkingSessionStatus,
    signalQuality: GpsSignalQuality,
    accuracyMeters: Float?,
    hasLocationPermission: Boolean
) {
    val fitnessColors = LocalFitnessColors.current
    val (label, tint, bg, icon) = when {
        sessionStatus == WalkingSessionStatus.ACTIVE && accuracyMeters != null -> BadgeStyle(
            "GPS ±${accuracyMeters.toInt()}m",
            if (accuracyMeters <= 10f) fitnessColors.stepAccent else fitnessColors.calorieAccent,
            if (accuracyMeters <= 10f) fitnessColors.stepContainer else fitnessColors.calorieContainer,
            Icons.Rounded.GpsFixed
        )
        sessionStatus == WalkingSessionStatus.ACTIVE -> BadgeStyle(
            signalQuality.label,
            fitnessColors.distanceAccent,
            fitnessColors.distanceContainer,
            Icons.Rounded.GpsFixed
        )
        hasLocationPermission -> BadgeStyle(
            "GPS Standby",
            fitnessColors.distanceAccent,
            fitnessColors.distanceContainer.copy(alpha = 0.7f),
            Icons.Rounded.GpsFixed
        )
        else -> BadgeStyle(
            "GPS Off",
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceContainer,
            Icons.Rounded.GpsOff
        )
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        modifier = Modifier.testTag("gps_status_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = tint
            )
        }
    }
}

private data class BadgeStyle(
    val label: String,
    val tint: Color,
    val bg: Color,
    val icon: ImageVector
)

@Composable
private fun MetricBentoCard(
    icon: ImageVector,
    label: String,
    value: String,
    unit: String,
    badgeText: String?,
    badgeColor: Color,
    accentColor: Color,
    containerTint: Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.testTag(testTag),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    shape = MaterialTheme.shapes.large
                )
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(containerTint, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = accentColor,
                        modifier = Modifier.size(17.dp)
                    )
                }
                if (badgeText != null) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "$label ($unit)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InsightSmallCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    value: String,
    subtitle: String,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.testTag(testTag),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    shape = MaterialTheme.shapes.large
                )
                .padding(13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(accent.copy(alpha = 0.14f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DiagnosticAlertCard(
    icon: ImageVector,
    accentColor: Color,
    containerColor: Color,
    title: String,
    description: String,
    primaryActionLabel: String?,
    onPrimaryAction: (() -> Unit)?,
    secondaryActionLabel: String?,
    onSecondaryAction: (() -> Unit)?,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = MaterialTheme.shapes.large,
        color = containerColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = accentColor.copy(alpha = 0.35f),
                    shape = MaterialTheme.shapes.large
                )
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
            )
            if (primaryActionLabel != null && onPrimaryAction != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onPrimaryAction,
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        modifier = Modifier.testTag("${testTag}_primary_button")
                    ) {
                        Text(text = primaryActionLabel, color = Color.White)
                    }
                    if (secondaryActionLabel != null && onSecondaryAction != null) {
                        OutlinedButton(onClick = onSecondaryAction) {
                            Text(text = secondaryActionLabel)
                        }
                    }
                }
            }
        }
    }
}
