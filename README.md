# Step Tracker

**Version:** `1.1` (`versionCode = 2`)  
**Application ID:** `com.aistudio.harshsteptracker.qvmrkp`

Step Tracker is an offline-first Android step counter built with Kotlin, Jetpack Compose, Material 3, Room, and Jetpack DataStore. It uses the device's built-in low-power hardware `TYPE_STEP_COUNTER` sensor to accurately track real steps in the background without requiring an internet connection.

## Features
- **Hardware Step Counting:** Real-time step tracking using Android `Sensor.TYPE_STEP_COUNTER` with hardware FIFO batching for low battery usage.
- **Live Dashboard:** Animated circular progress indicator, customizable daily step goal (default 10,000 steps), walking distance (km), estimated calories burned (kcal), active walking duration, goal streak, and average cadence.
- **Background & Reboot Support:** Health Foreground Service (`foregroundServiceType="health"`) with automatic midnight rollover and `BOOT_COMPLETED` baseline recovery.
- **Walking History:** Offline Room SQLite storage with Daily, expandable Weekly, and Monthly views.
- **Statistics & Charts:** Interactive 7-day, 30-day, and 12-month step bar charts plus distance and calorie trend graphs.
- **Personalization:** Dark, Light, and System themes, custom step goals, height/weight/stride calibration, and hardware sensor diagnostics.

## Build Instructions

### Prerequisites
- JDK 17 (Temurin or equivalent)
- Gradle 9.3.1
- Android SDK (compileSdk 36, minSdk 24, targetSdk 36)

### Build Debug APK
```bash
gradle :app:assembleDebug --stacktrace --no-daemon
```
Output APK:
`app/build/outputs/apk/debug/app-debug.apk`

### Run Unit & Robolectric Tests
```bash
gradle :app:testDebugUnitTest
```

### Build Signed Release APK
Set your signing environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) for the `upload` key alias, then run:
```bash
gradle :app:assembleRelease --stacktrace --no-daemon
```
Output APK:
`app/build/outputs/apk/release/app-release.apk`

### Automated GitHub Actions Build & Release
Pushing to `main` (or triggering `workflow_dispatch`) runs `.github/workflows/build-apk.yml`, which builds `app-debug.apk`, uploads the `app-debug-apk` Actions artifact, and publishes a directly downloadable `.apk` to GitHub Releases.
