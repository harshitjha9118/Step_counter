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
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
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
import com.example.domain.FitnessCalculator
import com.example.ui.theme.LocalFitnessColors
import com.example.viewmodel.StepTrackerUiState
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: StepTrackerUiState,
    onUpdateDailyGoal: (Int) -> Unit,
    onUpdateBodyMetrics: (heightCm: Float, weightKg: Float, strideLengthCm: Float, autoStride: Boolean) -> Unit,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    onToggleBackgroundTracking: (Boolean) -> Unit,
    onToggleGoalNotifications: (Boolean) -> Unit,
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
    var showCustomGoalDialog by rememberSaveable { mutableStateOf(false) }
    var showBodyMetricsDialog by rememberSaveable { mutableStateOf(false) }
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

            // Body & Stride Calibration Card
            item {
                SettingsSectionCard(
                    icon = Icons.Rounded.Straighten,
                    accent = fitnessColors.distanceAccent,
                    title = "Body & Stride Calibration"
                ) {
                    Text(
                        text = "Used offline to calculate accurate walking distance (km) and calories burned (kcal).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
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
                            value = "${settings.strideLengthCm.roundToInt()} cm",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { showBodyMetricsDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_edit_body_metrics_button")
                    ) {
                        Text("Edit Height, Weight & Stride")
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

            // Background Tracking & Notifications
            item {
                SettingsSectionCard(
                    icon = Icons.Rounded.Notifications,
                    accent = fitnessColors.calorieAccent,
                    title = "Tracking & Notifications"
                ) {
                    SettingSwitchRow(
                        title = "Background Foreground Service",
                        subtitle = "Keep counting steps seamlessly when the screen is off or after reboot",
                        checked = settings.backgroundTrackingEnabled,
                        onCheckedChange = onToggleBackgroundTracking,
                        testTag = "settings_bg_tracking_switch"
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                    SettingSwitchRow(
                        title = "Daily Goal Achievement Alert",
                        subtitle = "Send a congratulatory notification when you reach your daily target",
                        checked = settings.goalNotificationEnabled,
                        onCheckedChange = onToggleGoalNotifications,
                        testTag = "settings_goal_alert_switch"
                    )
                }
            }

            // Hardware Sensor & Battery Optimization Diagnostics
            item {
                SettingsSectionCard(
                    icon = Icons.Rounded.Memory,
                    accent = fitnessColors.stepAccent,
                    title = "Hardware Sensor & Battery"
                ) {
                    DiagnosticRow("Sensor Type", "Android TYPE_STEP_COUNTER")
                    DiagnosticRow("Hardware Status", if (uiState.sensorInfo.isHardwareAvailable) "Available" else "Not Detected")
                    if (uiState.sensorInfo.isHardwareAvailable) {
                        DiagnosticRow("Chipset / Name", uiState.sensorInfo.sensorName)
                        DiagnosticRow("Vendor", uiState.sensorInfo.vendor)
                        DiagnosticRow(
                            "Power Draw",
                            String.format(Locale.getDefault(), "%.2f mA (Low-Power Hub)", uiState.sensorInfo.powerMa)
                        )
                        DiagnosticRow("Hardware FIFO Buffer", "${uiState.sensorInfo.fifoMaxEventCount} events")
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
                        Text("Check Battery Optimization Settings")
                    }
                }
            }

            // Local Offline Privacy & Data Reset
            item {
                SettingsSectionCard(
                    icon = Icons.Rounded.VerifiedUser,
                    accent = MaterialTheme.colorScheme.primary,
                    title = "Offline Privacy & Data"
                ) {
                    Text(
                        text = "Harsh Step Tracker works 100% offline with zero internet permissions. All walking history is saved exclusively on your device using Room SQLite.",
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
                        Text("Clear Local Walking History")
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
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
            initialStride = settings.strideLengthCm,
            initialAutoStride = settings.autoCalculateStride,
            onDismiss = { showBodyMetricsDialog = false },
            onSave = { h, w, s, auto ->
                onUpdateBodyMetrics(h, w, s, auto)
                showBodyMetricsDialog = false
            }
        )
    }

    if (showClearDataDialog) {
        AlertDialog(
            onDismissRequest = { showClearDataDialog = false },
            title = { Text("Clear all step history?") },
            text = {
                Text("This permanently deletes all saved daily, weekly, and monthly records stored locally on this device and resets today's step counter to zero.")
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
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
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
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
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
            Button(
                onClick = { parsed?.let(onSave) },
                enabled = isValid
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun BodyMetricsDialog(
    initialHeight: Float,
    initialWeight: Float,
    initialStride: Float,
    initialAutoStride: Boolean,
    onDismiss: () -> Unit,
    onSave: (Float, Float, Float, Boolean) -> Unit
) {
    var heightText by rememberSaveable { mutableStateOf(initialHeight.roundToInt().toString()) }
    var weightText by rememberSaveable { mutableStateOf(initialWeight.roundToInt().toString()) }
    var autoStride by rememberSaveable { mutableStateOf(initialAutoStride) }
    var strideText by rememberSaveable { mutableStateOf(initialStride.roundToInt().toString()) }

    val heightVal = heightText.toFloatOrNull()
    val weightVal = weightText.toFloatOrNull()
    val estimatedStride = heightVal?.let { FitnessCalculator.estimateStrideLengthCm(it) } ?: initialStride
    val strideVal = if (autoStride) estimatedStride else strideText.toFloatOrNull()

    val valid = heightVal != null && heightVal in 120f..230f &&
        weightVal != null && weightVal in 30f..200f &&
        strideVal != null && strideVal in 40f..120f

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Body & Stride Calibration") },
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Auto-estimate stride (${estimatedStride.roundToInt()} cm)",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Switch(
                        checked = autoStride,
                        onCheckedChange = { autoStride = it }
                    )
                }
                if (!autoStride) {
                    OutlinedTextField(
                        value = strideText,
                        onValueChange = { strideText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Stride Length (cm, 40-120)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (heightVal != null && weightVal != null && strideVal != null) {
                        onSave(heightVal, weightVal, strideVal, autoStride)
                    }
                },
                enabled = valid
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
