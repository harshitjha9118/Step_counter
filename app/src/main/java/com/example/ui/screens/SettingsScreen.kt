package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.preferences.ThemeMode
import com.example.domain.StrideCalibrationEngine
import com.example.domain.StrideCalibrationSource
import com.example.ui.theme.LocalFitnessColors
import com.example.viewmodel.StepTrackerUiState
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: StepTrackerUiState,
    onUpdateUserName: (String) -> Unit,
    onUpdateDailyGoal: (Int) -> Unit,
    onUpdateBodyMetrics: (heightCm: Float, weightKg: Float) -> Unit,
    onSaveManualStride: (Float) -> Unit,
    onResetStrideCalibration: () -> Unit,
    onToggleAutoStrideCalibration: (Boolean) -> Unit,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    onToggleBackgroundTracking: (Boolean) -> Unit,
    onToggleGoalNotifications: (Boolean) -> Unit,
    onToggleSessionNotifications: (Boolean) -> Unit,
    onTogglePermissionReminders: (Boolean) -> Unit,
    onToggleGpsHighAccuracy: (Boolean) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onClearAllHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fitnessColors = LocalFitnessColors.current
    val settings = uiState.userSettings
    val numberFormat = NumberFormat.getIntegerInstance(Locale.getDefault())

    var sliderGoal by remember(settings.dailyStepGoal) {
        mutableFloatStateOf(settings.dailyStepGoal.toFloat())
    }
    var showNameDialog by rememberSaveable { mutableStateOf(false) }
    var showCustomGoalDialog by rememberSaveable { mutableStateOf(false) }
    var showBodyMetricsDialog by rememberSaveable { mutableStateOf(false) }
    var showManualStrideDialog by rememberSaveable { mutableStateOf(false) }
    var showClearDataDialog by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "PREFERENCES & CALIBRATION",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // Personalization: User Name
            item {
                SettingsSectionCard(
                    icon = Icons.Rounded.Person,
                    accent = fitnessColors.stepAccent,
                    title = "Personalization"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Display Name",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = settings.userName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("settings_user_name_value")
                            )
                            Text(
                                text = "Shown on dashboard as \"Hello, ${settings.userName}!\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showNameDialog = true },
                            modifier = Modifier.testTag("settings_edit_name_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Change display name",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Daily Step Goal Card
            item {
                SettingsSectionCard(
                    icon = Icons.Rounded.Flag,
                    accent = fitnessColors.stepAccent,
                    title = "Daily Step Goal"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${numberFormat.format(sliderGoal.roundToInt())} steps",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("settings_goal_value_text")
                        )
                        IconButton(
                            onClick = { showCustomGoalDialog = true },
                            modifier = Modifier.testTag("settings_custom_goal_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Enter custom step goal",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Slider(
                        value = sliderGoal.coerceIn(1_000f, 30_000f),
                        onValueChange = { raw ->
                            sliderGoal = ((raw / 500f).roundToInt() * 500).toFloat()
                        },
                        onValueChangeFinished = {
                            onUpdateDailyGoal(sliderGoal.roundToInt())
                        },
                        valueRange = 1_000f..30_000f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_goal_slider")
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(5_000, 8_000, 10_000, 12_000, 15_000).forEach { preset ->
                            FilterChip(
                                selected = settings.dailyStepGoal == preset,
                                onClick = {
                                    sliderGoal = preset.toFloat()
                                    onUpdateDailyGoal(preset)
                                },
                                label = { Text(numberFormat.format(preset)) },
                                modifier = Modifier.testTag("goal_preset_$preset")
                            )
                        }
                    }
                }
            }

            // Body & Automatic Stride Calibration Card
            item {
                SettingsSectionCard(
                    icon = Icons.Rounded.Straighten,
                    accent = fitnessColors.distanceAccent,
                    title = "Body & Stride Calibration"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        CalibrationValueBox(
                            label = "Height",
                            value = "${settings.heightCm.roundToInt()} cm",
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        CalibrationValueBox(
                            label = "Weight",
                            value = "${settings.weightKg.roundToInt()} kg",
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        CalibrationValueBox(
                            label = "Stride",
                            value = String.format(Locale.getDefault(), "%.1f cm", settings.strideLengthCm),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Active Source: ${settings.strideCalibrationSource.label}" +
                            if (settings.strideCalibrationSource == StrideCalibrationSource.AUTO_GPS && settings.calibrationSampleSteps > 0) {
                                " (${settings.calibrationSampleSteps} reliable GPS steps)"
                            } else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingSwitchRow(
                        title = "Automatic GPS Stride Calibration",
                        subtitle = "Auto-calculates stride (GPS m × 100 / steps) after ≥100 steps with GPS accuracy ≤10m",
                        checked = settings.autoStrideCalibrationEnabled,
                        onCheckedChange = onToggleAutoStrideCalibration,
                        testTag = "settings_auto_stride_switch"
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showBodyMetricsDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_edit_body_metrics_button")
                        ) {
                            Text("Height & Weight")
                        }
                        OutlinedButton(
                            onClick = { showManualStrideDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_manual_stride_button")
                        ) {
                            Text("Manual Stride")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = onResetStrideCalibration,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_reset_calibration_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset Stride Calibration")
                    }
                }
            }

            // Appearance / Theme Mode
            item {
                SettingsSectionCard(
                    icon = Icons.Rounded.Palette,
                    accent = fitnessColors.durationAccent,
                    title = "Appearance"
                ) {
                    SegmentedPeriodControl(
                        options = ThemeMode.entries.map { it.label },
                        selectedIndex = ThemeMode.entries.indexOf(settings.themeMode),
                        onSelect = { onUpdateThemeMode(ThemeMode.entries[it]) },
                        testTagPrefix = "theme_mode"
                    )
                }
            }

            // GPS Settings
            item {
                SettingsSectionCard(
                    icon = Icons.Rounded.GpsFixed,
                    accent = fitnessColors.distanceAccent,
                    title = "GPS Settings"
                ) {
                    SettingSwitchRow(
                        title = "High-Accuracy Outdoor GPS",
                        subtitle = "Activates Fused Location Provider only during active walking sessions",
                        checked = settings.gpsHighAccuracyEnabled,
                        onCheckedChange = onToggleGpsHighAccuracy,
                        testTag = "settings_gps_high_accuracy_switch"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    DiagnosticRow(
                        label = "Location Permission",
                        value = when {
                            uiState.hasFineLocationPermission -> "Precise Granted"
                            uiState.hasLocationPermission -> "Approximate Granted"
                            else -> "Not Granted"
                        }
                    )
                    DiagnosticRow("Calibration Requirement", "Accuracy ≤ 10m & ≥ 100 steps")
                    if (!uiState.hasFineLocationPermission) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onRequestLocationPermission,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Grant Precise Location Permission")
                        }
                    }
                }
            }

            // Notifications & Background Tracking
            item {
                SettingsSectionCard(
                    icon = Icons.Rounded.Notifications,
                    accent = fitnessColors.calorieAccent,
                    title = "Notifications & Background"
                ) {
                    SettingSwitchRow(
                        title = "Background Foreground Service",
                        subtitle = "Keep counting steps when screen is locked and after device reboot",
                        checked = settings.backgroundTrackingEnabled,
                        onCheckedChange = onToggleBackgroundTracking,
                        testTag = "settings_bg_tracking_switch"
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                    SettingSwitchRow(
                        title = "Daily Goal Completed Alert",
                        subtitle = "Celebrate when you reach your daily step goal",
                        checked = settings.goalNotificationEnabled,
                        onCheckedChange = onToggleGoalNotifications,
                        testTag = "settings_goal_alert_switch"
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                    SettingSwitchRow(
                        title = "Walking Session Notifications",
                        subtitle = "Show summary alert when a GPS walking session stops",
                        checked = settings.sessionNotificationsEnabled,
                        onCheckedChange = onToggleSessionNotifications,
                        testTag = "settings_session_notif_switch"
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                    SettingSwitchRow(
                        title = "Missing Permission Reminders",
                        subtitle = "Alert if step tracking permission is revoked or missing",
                        checked = settings.permissionReminderEnabled,
                        onCheckedChange = onTogglePermissionReminders,
                        testTag = "settings_perm_reminder_switch"
                    )
                }
            }

            // Hybrid Sensor Diagnostics & Battery
            item {
                SettingsSectionCard(
                    icon = Icons.Rounded.Memory,
                    accent = fitnessColors.stepAccent,
                    title = "Hybrid Sensors & Battery"
                ) {
                    DiagnosticRow("Active Source", uiState.activeSensorSource.displayName)
                    DiagnosticRow("TYPE_STEP_COUNTER", if (uiState.sensorInfo.hasStepCounter) "Available (Primary)" else "Unavailable")
                    DiagnosticRow("TYPE_STEP_DETECTOR", if (uiState.sensorInfo.hasStepDetector) "Available (Companion)" else "Unavailable")
                    DiagnosticRow("TYPE_ACCELEROMETER", if (uiState.sensorInfo.hasAccelerometer) "Available (Fallback)" else "Unavailable")
                    if (uiState.sensorInfo.isAnyStepTrackingAvailable) {
                        DiagnosticRow("Sensor Name", uiState.sensorInfo.sensorName)
                        DiagnosticRow(
                            "Power Draw",
                            String.format(Locale.getDefault(), "%.2f mA", uiState.sensorInfo.powerMa)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = onOpenBatterySettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_battery_optimization_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Battery Optimization Settings")
                    }
                }
            }

            // Offline Privacy & Data Reset
            item {
                SettingsSectionCard(
                    icon = Icons.Rounded.VerifiedUser,
                    accent = MaterialTheme.colorScheme.primary,
                    title = "Privacy & Data Reset"
                ) {
                    Text(
                        text = "All daily step logs, walking sessions, GPS routes, and stride calibrations are stored locally on your device using Room SQLite. Nothing is uploaded to external servers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedButton(
                        onClick = { showClearDataDialog = true },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_clear_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clear Local History & Sessions")
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showNameDialog) {
        EditUserNameDialog(
            currentName = settings.userName,
            onDismiss = { showNameDialog = false },
            onSave = { newName ->
                onUpdateUserName(newName)
                showNameDialog = false
            }
        )
    }

    if (showCustomGoalDialog) {
        CustomGoalDialog(
            currentGoal = settings.dailyStepGoal,
            onDismiss = { showCustomGoalDialog = false },
            onSave = { newGoal ->
                sliderGoal = newGoal.toFloat()
                onUpdateDailyGoal(newGoal)
                showCustomGoalDialog = false
            }
        )
    }

    if (showBodyMetricsDialog) {
        BodyMetricsDialog(
            initialHeight = settings.heightCm,
            initialWeight = settings.weightKg,
            onDismiss = { showBodyMetricsDialog = false },
            onSave = { h, w ->
                onUpdateBodyMetrics(h, w)
                showBodyMetricsDialog = false
            }
        )
    }

    if (showManualStrideDialog) {
        ManualStrideDialog(
            initialStrideCm = settings.strideLengthCm,
            onDismiss = { showManualStrideDialog = false },
            onSave = { stride ->
                onSaveManualStride(stride)
                showManualStrideDialog = false
            }
        )
    }

    if (showClearDataDialog) {
        AlertDialog(
            onDismissRequest = { showClearDataDialog = false },
            title = { Text("Clear all local history?") },
            text = {
                Text("This permanently deletes all saved daily records and GPS walking sessions stored locally on this device and resets today's step count to zero.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllHistory()
                        showClearDataDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Clear Data")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(accent.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun CalibrationValueBox(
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
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun EditUserNameDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var nameInput by rememberSaveable { mutableStateOf(currentName) }
    val valid = nameInput.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change Display Name") },
        text = {
            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it.take(30) },
                label = { Text("Your name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(nameInput.trim()) },
                enabled = valid
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CustomGoalDialog(
    currentGoal: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var inputText by rememberSaveable { mutableStateOf(currentGoal.toString()) }
    val parsed = inputText.toIntOrNull()
    val isValid = parsed != null && parsed in 1_000..50_000

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Daily Goal") },
        text = {
            Column {
                Text(
                    text = "Set any daily step target between 1,000 and 50,000 steps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it.filter(Char::isDigit).take(5) },
                    label = { Text("Steps per day") },
                    singleLine = true,
                    isError = !isValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_goal_input")
                )
            }
        },
        confirmButton = {
            Button(onClick = { parsed?.let(onSave) }, enabled = isValid) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun BodyMetricsDialog(
    initialHeight: Float,
    initialWeight: Float,
    onDismiss: () -> Unit,
    onSave: (Float, Float) -> Unit
) {
    var heightText by rememberSaveable { mutableStateOf(initialHeight.roundToInt().toString()) }
    var weightText by rememberSaveable { mutableStateOf(initialWeight.roundToInt().toString()) }

    val heightVal = heightText.toFloatOrNull()
    val weightVal = weightText.toFloatOrNull()
    val valid = heightVal != null && heightVal in 120f..230f &&
        weightVal != null && weightVal in 30f..200f

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Height & Weight") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = heightText,
                    onValueChange = { heightText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Height (cm, 120-230)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Weight (kg, 30-200)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (heightVal != null && weightVal != null) onSave(heightVal, weightVal) },
                enabled = valid
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ManualStrideDialog(
    initialStrideCm: Float,
    onDismiss: () -> Unit,
    onSave: (Float) -> Unit
) {
    var strideSlider by rememberSaveable { mutableFloatStateOf(initialStrideCm) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manual Stride Length") },
        text = {
            Column {
                Text(
                    text = String.format(Locale.getDefault(), "%.1f cm", strideSlider),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Slider(
                    value = strideSlider.coerceIn(
                        StrideCalibrationEngine.MIN_VALID_STRIDE_CM,
                        StrideCalibrationEngine.MAX_VALID_STRIDE_CM
                    ),
                    onValueChange = { strideSlider = (it * 2f).roundToInt() / 2f },
                    valueRange = StrideCalibrationEngine.MIN_VALID_STRIDE_CM..StrideCalibrationEngine.MAX_VALID_STRIDE_CM,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Typical walking stride ranges from 55 cm to 85 cm.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(strideSlider) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
