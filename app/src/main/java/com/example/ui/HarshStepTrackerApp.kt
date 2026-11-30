package com.example.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.domain.AccelerometerStepFilter
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WalkingScreen
import com.example.viewmodel.StepTrackerUiState
import com.example.viewmodel.StepTrackerViewModel

object StepRoutes {
    const val ROUTE_HOME = "home"
    const val ROUTE_WALKING = "walking"
    const val ROUTE_HISTORY = "history"
    const val ROUTE_SETTINGS = "settings"
}

private enum class TopDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME(
        route = StepRoutes.ROUTE_HOME,
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_item_home"
    ),
    WALKING(
        route = StepRoutes.ROUTE_WALKING,
        labelRes = R.string.nav_walking,
        selectedIcon = Icons.AutoMirrored.Rounded.DirectionsWalk,
        unselectedIcon = Icons.AutoMirrored.Outlined.DirectionsWalk,
        testTag = "nav_item_walking"
    ),
    HISTORY(
        route = StepRoutes.ROUTE_HISTORY,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_item_history"
    ),
    SETTINGS(
        route = StepRoutes.ROUTE_SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_item_settings"
    )
}

@Composable
fun HarshStepTrackerApp(
    uiState: StepTrackerUiState,
    viewModel: StepTrackerViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val foregroundAccelFilter = remember { AccelerometerStepFilter() }

    val activityPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshEnvironmentAndRollover()
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        viewModel.refreshEnvironmentAndRollover()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshEnvironmentAndRollover()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshEnvironmentAndRollover()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Foreground-only hybrid fallback when background service is paused by user
    val needForegroundFallback = uiState.sensorInfo.isAnyStepTrackingAvailable &&
        (!uiState.sensorInfo.requiresActivityRecognitionPermission || uiState.hasActivityPermission) &&
        !uiState.isServiceRunning

    DisposableEffect(needForegroundFallback, uiState.hasActivityPermission) {
        if (!needForegroundFallback) {
            onDispose { }
        } else {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val stepCounter = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
            val stepDetector = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
            val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

            val selectedSensor = when {
                stepCounter != null && uiState.hasActivityPermission -> stepCounter
                stepDetector != null && uiState.hasActivityPermission -> stepDetector
                else -> accel
            }

            foregroundAccelFilter.resetRhythmState()
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    if (event == null) return
                    when (event.sensor.type) {
                        Sensor.TYPE_STEP_COUNTER -> {
                            val raw = event.values.firstOrNull()?.toLong() ?: return
                            viewModel.onForegroundHardwareReading(raw)
                        }
                        Sensor.TYPE_STEP_DETECTOR -> {
                            viewModel.onForegroundFallbackStepDelta(1L)
                        }
                        Sensor.TYPE_ACCELEROMETER -> {
                            val detected = foregroundAccelFilter.processSample(
                                ax = event.values[0],
                                ay = event.values[1],
                                az = event.values[2],
                                timestampMs = System.currentTimeMillis()
                            )
                            if (detected > 0) {
                                viewModel.onForegroundFallbackStepDelta(detected.toLong())
                            }
                        }
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }

            if (sensorManager != null && selectedSensor != null) {
                val delay = if (selectedSensor.type == Sensor.TYPE_ACCELEROMETER) {
                    SensorManager.SENSOR_DELAY_GAME
                } else {
                    SensorManager.SENSOR_DELAY_UI
                }
                sensorManager.registerListener(listener, selectedSensor, delay)
            }
            onDispose {
                sensorManager?.unregisterListener(listener)
            }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: StepRoutes.ROUTE_HOME

    val requestActivityPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            activityPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        } else {
            viewModel.refreshEnvironmentAndRollover()
        }
    }

    val requestLocationPermission: () -> Unit = {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    val requestNotificationPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val openAppSettings: () -> Unit = {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    val openBatterySettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching { context.startActivity(intent) }.isSuccess
        if (!opened) openAppSettings()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        if (useNavigationRail) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        TopDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTopDestination(navController, dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }

                    StepNavHost(
                        navController = navController,
                        uiState = uiState,
                        viewModel = viewModel,
                        onRequestActivityPermission = requestActivityPermission,
                        onRequestLocationPermission = requestLocationPermission,
                        onRequestNotificationPermission = requestNotificationPermission,
                        onOpenAppSettings = openAppSettings,
                        onOpenBatterySettings = openBatterySettings,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp
                    ) {
                        TopDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTopDestination(navController, dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                StepNavHost(
                    navController = navController,
                    uiState = uiState,
                    viewModel = viewModel,
                    onRequestActivityPermission = requestActivityPermission,
                    onRequestLocationPermission = requestLocationPermission,
                    onRequestNotificationPermission = requestNotificationPermission,
                    onOpenAppSettings = openAppSettings,
                    onOpenBatterySettings = openBatterySettings,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }
    }
}

@Composable
private fun StepNavHost(
    navController: NavHostController,
    uiState: StepTrackerUiState,
    viewModel: StepTrackerViewModel,
    onRequestActivityPermission: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = StepRoutes.ROUTE_HOME,
        modifier = modifier
    ) {
        composable(StepRoutes.ROUTE_HOME) {
            HomeScreen(
                uiState = uiState,
                onRequestActivityPermission = onRequestActivityPermission,
                onRequestNotificationPermission = onRequestNotificationPermission,
                onOpenAppSettings = onOpenAppSettings,
                onToggleBackgroundTracking = viewModel::setBackgroundTrackingEnabled,
                onNavigateToWalking = {
                    navigateToTopDestination(navController, StepRoutes.ROUTE_WALKING)
                },
                onNavigateToHistory = {
                    navigateToTopDestination(navController, StepRoutes.ROUTE_HISTORY)
                },
                onNavigateToSettings = {
                    navigateToTopDestination(navController, StepRoutes.ROUTE_SETTINGS)
                }
            )
        }
        composable(StepRoutes.ROUTE_WALKING) {
            WalkingScreen(
                uiState = uiState,
                onRequestLocationPermission = onRequestLocationPermission,
                onOpenAppSettings = onOpenAppSettings,
                onStartWalking = viewModel::startWalkingSession,
                onPauseWalking = viewModel::pauseWalkingSession,
                onResumeWalking = viewModel::resumeWalkingSession,
                onStopWalking = viewModel::stopWalkingSession
            )
        }
        composable(StepRoutes.ROUTE_HISTORY) {
            HistoryScreen(uiState = uiState)
        }
        composable(StepRoutes.ROUTE_SETTINGS) {
            SettingsScreen(
                uiState = uiState,
                onUpdateUserName = viewModel::updateUserName,
                onUpdateDailyGoal = viewModel::updateDailyGoal,
                onUpdateBodyMetrics = viewModel::updateBodyMetrics,
                onSaveManualStride = viewModel::saveManualStride,
                onResetStrideCalibration = viewModel::resetStrideCalibration,
                onToggleAutoStrideCalibration = viewModel::setAutoStrideCalibrationEnabled,
                onUpdateThemeMode = viewModel::updateThemeMode,
                onToggleBackgroundTracking = viewModel::setBackgroundTrackingEnabled,
                onToggleGoalNotifications = viewModel::setGoalNotificationEnabled,
                onToggleSessionNotifications = viewModel::setSessionNotificationsEnabled,
                onTogglePermissionReminders = viewModel::setPermissionReminderEnabled,
                onToggleGpsHighAccuracy = viewModel::setGpsHighAccuracyEnabled,
                onRequestLocationPermission = onRequestLocationPermission,
                onOpenBatterySettings = onOpenBatterySettings,
                onClearAllHistory = viewModel::clearAllHistory
            )
        }
    }
}

private fun navigateToTopDestination(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
