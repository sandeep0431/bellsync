# ClassPing

**Sync your timetable. Confirm your attendance.**

ClassPing is an open-source, offline-first Android attendance companion built with **Kotlin**, **Jetpack Compose**, and **Material 3**. It lets students scan or enter their weekly class timetable once, receive silent reminders at class time, and track attendance locally with zero accounts or cloud dependencies.

---

## Features

- **Weekly Timetable Management:** Add, edit, duplicate, enable/disable, and delete classes with automatic overlap detection.
- **On-Device Timetable OCR:** Import a timetable image via Android Photo Picker and extract classes locally using **Google ML Kit Text Recognition**. Review, edit, or add missing entries before saving.
- **Silent Class Reminders:** Uses a dedicated silent notification channel (no sound, no vibration) with `AlarmManager` scheduling, an optional full-screen attendance prompt when permitted by Android, and a notification-tap fallback.
- **Local Attendance Tracking:** Log **Present**, **Absent**, or **Dismiss (Pending)** per class occurrence, edit historical records (flagged as manually edited), view subject-wise percentages and projections, and export/import **JSON**, **Excel (`.xlsx`)**, or **CSV** files (supporting timetable sheets, attendance logs `Subject, Date, Status`, and college attendance summaries `Subject, Attended, Total`).
- **First-Open Permission Onboarding:** Guides users through granting Notifications (`POST_NOTIFICATIONS`), Exact Alarms (`SCHEDULE_EXACT_ALARM`), and Full-Screen Prompt (`USE_FULL_SCREEN_INTENT`) permissions on first launch.
- **Light, Dark & System Themes:** Adaptive Material 3 theming persisted via DataStore.

---

## Architecture & Data Flow

```mermaid
flowchart TD
    UI["Jetpack Compose UI (Home, Timetable, Attendance, Settings)"] --> VM["ClassPingViewModel"]
    VM --> REPO["ClassPingRepository"]
    REPO --> ROOM["Room Database (Subjects, Classes, Attendance)"]
    REPO --> DS["DataStore Preferences (Theme, Targets, Offsets)"]

    IMG["Photo Picker Timetable Image"] --> MLKIT["ML Kit On-Device Text Recognition"]
    MLKIT --> PARSER["TimetableOcrParser (Bounding Boxes + Time Heuristics)"]
    PARSER --> REVIEW["OcrReviewScreen (User Confirmation)"]
    REVIEW --> REPO

    REPO --> SCHED["AlarmScheduler (AlarmManager)"]
    SCHED --> RCV["ClassPingAlarmReceiver"]
    RCV --> NOTIF["NotificationHelper (Silent Channel)"]
    NOTIF --> PROMPT["AttendancePromptActivity (Present / Absent / Dismiss)"]
    PROMPT --> REPO
```

---

## Silent Reminder Workflow

```mermaid
sequenceDiagram
    participant User
    participant Alarm as AlarmManager
    participant Receiver as ClassPingAlarmReceiver
    participant Notif as NotificationHelper
    participant Prompt as AttendancePromptActivity
    participant DB as Room Database

    Alarm->>Receiver: Trigger at class start + offset
    Receiver->>Notif: Post silent notification (no sound/vibration)
    alt Full-screen intent permitted
        Notif->>Prompt: Launch AttendancePromptActivity
    else Restricted by OS
        User->>Notif: Tap notification
        Notif->>Prompt: Open AttendancePromptActivity
    end
    User->>Prompt: Tap Present / Absent / Dismiss
    Prompt->>DB: Save AttendanceRecord (unique per class & date)
```

---

## Privacy & Offline Design

- **100% Local Storage:** Timetable data, preferences, and attendance records stay on your device using Room and DataStore.
- **On-Device OCR:** Timetable images are processed locally via Google ML Kit Text Recognition and are never uploaded or stored by ClassPing.
- **No Cloud or Tracking:** No accounts, backend servers, analytics SDKs, ads, or network calls in core workflows.
- **Self-Reported Records:** ClassPing maintains your personal attendance log and does not connect to or automate any third-party college portal.

---

## Download (APK)

Pre-built signed APKs are available on **[GitHub Releases](https://github.com/sandeep0431/classping/releases)**:
- **`ClassPing-*-arm64-v8a-release.apk`** (~13.8 MiB) — Recommended for most modern Android phones.
- **`ClassPing-*-armeabi-v7a-release.apk`** (~9.7 MiB) — For older 32-bit ARM devices.

---

## Android Permissions & Known Limitations

- **Notifications (`POST_NOTIFICATIONS`):** Required on Android 13+ to display silent class reminder notifications.
- **Exact Alarms (`SCHEDULE_EXACT_ALARM`):** Checked at runtime before exact scheduling; falls back to inexact scheduling if denied.
- **Full-Screen Intent (`USE_FULL_SCREEN_INTENT`):** On Android 14+ or restricted OEMs, automatic full-screen launch may be limited by the OS; tapping the notification always opens the attendance prompt.
- **OEM Battery Optimization:** Aggressive background battery savers on some devices may delay alarms unless ClassPing is excluded in system battery settings.

---

## Build Requirements & Commands

- **minSdk:** 26 (Android 8.0)
- **compileSdk:** 35
- **targetSdk:** 34
- **JDK:** Java 17+
- **Release Optimization:** R8 minification, resource shrinking, `en` resource filtering, and ABI splits (`arm64-v8a`, `armeabi-v7a`).

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build R8-optimized ABI-specific release APKs
./gradlew assembleRelease -x lintVitalRelease
```
