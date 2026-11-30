# Smart Step Counter

**Version:** `2.0` (`versionCode = 3`)  
**Application ID:** `com.aistudio.harshsteptracker.qvmrkp`

Smart Step Counter is an offline-first hybrid Android step counter and GPS walking tracker personalized for Harsh, built with Kotlin, Jetpack Compose, Material 3, Room (v2 with non-destructive migration), Jetpack DataStore, and Android Fused Location Provider.

## Features
- **Personalized Dashboard:** Greets `"Hello, Harsh!"` (customizable in Settings), animated circular progress gauge, daily step goal (default 10,000), smart distance (`GPS` / `Estimated` / `GPS + Est.`), calories burned, active time, live walking speed, current stride length, goal streak, and live Sensor/GPS status badges.
- **Hybrid Step Detection:** Uses `Sensor.TYPE_STEP_COUNTER` as primary authoritative source, `Sensor.TYPE_STEP_DETECTOR` for low-latency companion cadence without double counting, and a signal-processed `TYPE_ACCELEROMETER` fallback tuned for gentle/small/slow indoor steps with shake and vehicle-vibration rejection.
- **GPS Walking Tracker:** Activates Android Fused Location Provider strictly during active walking sessions with Start / Pause / Resume / Stop controls, live distance (meters & km), live speed, GPS accuracy HUD, and an offline Compose Canvas route map.
- **Automatic Stride Calibration:** Calibrates stride length using `GPS Distance (m) × 100 / Total Steps` once ≥100 genuine walking steps are recorded at GPS accuracy ≤10m, plus manual adjustment and Reset Calibration.
- **Smart Distance Priority:** Uses reliable GPS distance during outdoor sessions and calibrated stride estimates when GPS is unavailable without double-counting overlapping steps.
- **Walking History & Sessions:** Local Room database storing daily, weekly, monthly stats, interactive step charts, and saved GPS walking sessions with route map previews.
- **Background & Notifications:** Health & Location Foreground Service (`health|location`), reboot baseline recovery (`BOOT_COMPLETED`), automatic midnight rollover, and notifications for daily goal completion, active/stopped walking sessions, and missing permissions.

## Build Instructions

### Prerequisites
- Temurin JDK 17
- Gradle 9.3.1
- Android SDK (compileSdk 36, minSdk 24, targetSdk 36)

### Build Debug APK
```bash
gradle :app:assembleDebug --stacktrace --no-daemon
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### Run Unit & Robolectric Tests
```bash
gradle :app:testDebugUnitTest
```

### Automated GitHub Actions Build & Release
Pushing to `main` (or triggering `workflow_dispatch`) executes `.github/workflows/build-apk.yml`, which builds `app/build/outputs/apk/debug/app-debug.apk`, uploads the `app-debug-apk` artifact, and publishes the directly downloadable `.apk` to GitHub Releases.
