# BellSync

**Sync your timetable. Confirm your attendance.**

BellSync is an open-source, offline-first Android attendance companion built with Kotlin, Jetpack Compose, and Material 3.

## Features
- **Weekly timetable**: Add, edit, duplicate, enable/disable, and delete classes with overlap detection.
- **On-device timetable OCR**: Import a timetable image using the Android Photo Picker and Google ML Kit Text Recognition (on-device). Review and edit every extracted entry before saving.
- **Silent class reminders**: Dedicated silent notification channel (no sound, no vibration) with an optional full-screen prompt when permitted by Android and a notification-tap fallback.
- **Local attendance tracking**: Log Present / Absent / Dismiss (Pending), edit historical records (marked as manually edited), view subject-wise percentages, and export/import local JSON backups.

## Privacy & Data Handling
- All timetable data, preferences, and attendance records are stored locally on your device using Room and DataStore.
- Timetable OCR runs completely on-device via Google ML Kit Text Recognition. Source images are not uploaded or stored by BellSync.
- No accounts, cloud backend, analytics SDKs, ads, or network calls in the core workflow.
- BellSync tracks self-reported attendance only and does not connect to or automate any third-party college portal.

## Android Permissions & Known Limitations
- **Notifications (`POST_NOTIFICATIONS`)**: Required on Android 13+ to display reminder notifications.
- **Exact Alarms (`SCHEDULE_EXACT_ALARM`)**: Checked at runtime before exact scheduling. If denied, BellSync falls back to inexact scheduling, which Android may delay.
- **Full-Screen Intent (`USE_FULL_SCREEN_INTENT`)**: On Android 14+ or restricted OEMs, full-screen prompt launch may be limited by the OS; tapping the notification always opens the attendance prompt.
- **OEM Battery Optimization**: Some manufacturers aggressively restrict background alarms; users may need to exclude BellSync from battery optimization in system settings for timely reminders.

## Build Requirements
- **minSdk**: 26 (Android 8.0)
- **targetSdk / compileSdk**: 34 (Android 14)
- **JDK**: Java 17
- **Build**:
  ```bash
  ./gradlew testDebugUnitTest
  ./gradlew assembleDebug
  ```
