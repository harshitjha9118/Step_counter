package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.DateUtils
import com.example.domain.DistanceSource
import com.example.domain.StrideCalibrationEngine
import com.example.service.WalkingSessionStatus
import com.example.ui.components.GpsRouteMapCanvas
import com.example.ui.theme.LocalFitnessColors
import com.example.viewmodel.StepTrackerUiState
import java.text.NumberFormat
import java.util.Locale

@Composable
fun WalkingScreen(
    uiState: StepTrackerUiState,
    onRequestLocationPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onStartWalking: () -> Unit,
    onPauseWalking: () -> Unit,
    onResumeWalking: () -> Unit,
    onStopWalking: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fitnessColors = LocalFitnessColors.current
    val session = uiState.activeWalkingSession
    val numberFormat = NumberFormat.getIntegerInstance(Locale.getDefault())

    val routeCoords = session.routePoints.map { it.latitude to it.longitude }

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
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "GPS WALKING TRACKER",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = when (session.status) {
                                WalkingSessionStatus.IDLE -> "Ready to Walk"
                                WalkingSessionStatus.ACTIVE -> "Walking Active"
                                WalkingSessionStatus.PAUSED -> "Session Paused"
                            },
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.testTag("walking_status_title")
                        )
                    }

                    // Distance Source Badge (GPS vs Estimated)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (session.distanceSource == DistanceSource.GPS) {
                            fitnessColors.stepContainer
                        } else {
                            fitnessColors.distanceContainer
                        },
                        modifier = Modifier.testTag("walking_distance_source_badge")
                    ) {
                        Text(
                            text = if (session.distanceSource == DistanceSource.GPS) {
                                "GPS Distance"
                            } else {
                                "Estimated Distance"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (session.distanceSource == DistanceSource.GPS) {
                                fitnessColors.stepAccent
                            } else {
                                fitnessColors.distanceAccent
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // Location Permission Rationale Banner
            item {
                AnimatedVisibility(visible = !uiState.hasLocationPermission) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("location_permission_banner"),
                        shape = MaterialTheme.shapes.large,
                        color = fitnessColors.distanceContainer.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, fitnessColors.distanceAccent.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = fitnessColors.distanceAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.perm_location_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.perm_location_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onRequestLocationPermission,
                                    modifier = Modifier.testTag("grant_location_permission_button")
                                ) {
                                    Text(stringResource(R.string.perm_grant_button))
                                }
                                OutlinedButton(onClick = onOpenAppSettings) {
                                    Text(stringResource(R.string.perm_open_settings))
                                }
                            }
                        }
                    }
                }
            }

            // Live Offline GPS Route Map
            item {
                GpsRouteMapCanvas(
                    coordinates = routeCoords,
                    isLiveSession = session.status == WalkingSessionStatus.ACTIVE,
                    signalQuality = session.gpsSignalQuality,
                    accuracyMeters = session.gpsAccuracyMeters,
                    modifier = Modifier.height(250.dp)
                )
            }

            // Primary Distance & Speed Hero Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(
                                    text = "SESSION DISTANCE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = String.format(Locale.getDefault(), "%.2f km", session.primaryDistanceKm),
                                    style = MaterialTheme.typography.displayMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("walking_distance_km_text")
                                )
                                Text(
                                    text = String.format(
                                        Locale.getDefault(),
                                        "%.0f meters • %s",
                                        session.primaryDistanceMeters,
                                        session.distanceSource.badgeLabel
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "DURATION",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = DateUtils.formatDurationDetailed(session.activeDurationSeconds),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("walking_duration_text")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // 3-Column Live Telemetry: Speed, Real Steps, GPS Accuracy
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SessionStatTile(
                                icon = Icons.Rounded.Speed,
                                tint = fitnessColors.distanceAccent,
                                label = "Speed",
                                value = String.format(Locale.getDefault(), "%.1f km/h", session.currentSpeedKmh),
                                modifier = Modifier.weight(1f)
                            )
                            SessionStatTile(
                                icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                                tint = fitnessColors.stepAccent,
                                label = "Real Steps",
                                value = numberFormat.format(session.sessionSteps),
                                modifier = Modifier.weight(1f)
                            )
                            SessionStatTile(
                                icon = Icons.Rounded.GpsFixed,
                                tint = if ((session.gpsAccuracyMeters ?: 99f) <= 10f) {
                                    fitnessColors.stepAccent
                                } else {
                                    fitnessColors.calorieAccent
                                },
                                label = "Accuracy",
                                value = session.gpsAccuracyMeters?.let { "±${it.toInt()} m" } ?: "—",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Session Action Controls: Start / Pause / Resume / Stop
            item {
                when (session.status) {
                    WalkingSessionStatus.IDLE -> {
                        Button(
                            onClick = {
                                if (!uiState.hasLocationPermission) {
                                    onRequestLocationPermission()
                                }
                                onStartWalking()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("start_walking_button"),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Start Walking",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    WalkingSessionStatus.ACTIVE -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = onPauseWalking,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("pause_walking_button"),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(Icons.Rounded.Pause, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pause Walking")
                            }
                            Button(
                                onClick = onStopWalking,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("stop_walking_button"),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop Walking", color = Color.White)
                            }
                        }
                    }

                    WalkingSessionStatus.PAUSED -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = onResumeWalking,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("resume_walking_button"),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Resume Walking")
                            }
                            Button(
                                onClick = onStopWalking,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("stop_walking_button"),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop Walking", color = Color.White)
                            }
                        }
                    }
                }
            }

            // Automatic Stride Calibration Live Status Card
            item {
                val calBuf = session.calibrationBuffer
                val calibratedNow = session.calibratedStrideDuringSessionCm != null
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stride_calibration_status_card"),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (calibratedNow) Icons.Rounded.CheckCircle else Icons.Rounded.AutoFixHigh,
                                    contentDescription = null,
                                    tint = if (calibratedNow) fitnessColors.goldAccent else fitnessColors.stepAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Auto Stride Calibration",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = String.format(
                                    Locale.getDefault(),
                                    "%.1f cm",
                                    uiState.userSettings.strideLengthCm
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = when {
                                !uiState.userSettings.autoStrideCalibrationEnabled ->
                                    "Automatic calibration is turned off in Settings (${uiState.userSettings.strideCalibrationSource.label})."
                                calibratedNow ->
                                    "Stride calibrated from ${calBuf.reliableSteps} reliable GPS steps (accuracy ≤ 10m)!"
                                session.status == WalkingSessionStatus.ACTIVE ->
                                    "Collecting reliable GPS samples (≤ 10m accuracy): ${calBuf.reliableSteps} / ${StrideCalibrationEngine.MIN_CALIBRATION_STEPS} steps"
                                else ->
                                    "Walk outdoors with GPS accuracy ≤ 10m for at least 100 steps to calibrate your exact stride automatically."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (uiState.userSettings.autoStrideCalibrationEnabled && session.isRunningOrPaused) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { calBuf.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = if (calibratedNow) fitnessColors.goldAccent else fitnessColors.stepAccent,
                                trackColor = fitnessColors.ringTrack,
                                strokeCap = StrokeCap.Round
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SessionStatTile(
    icon: ImageVector,
    tint: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
