<div align="center">

<img src="assets/classping-icon.svg" alt="ClassPing Logo" width="112" height="112" />

# ClassPing

**Sync your timetable. Confirm your attendance.**

An open-source, offline-first Android timetable & attendance companion built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, and **on-device ML Kit OCR**.

[![Latest Release](https://img.shields.io/badge/release-v1.3.0-5B5BF0?style=flat-square)](https://github.com/sandeep0431/classping/releases/tag/v1.3.0)
[![Total Downloads](https://img.shields.io/github/downloads/sandeep0431/classping/total?style=flat-square&color=2FE0A8)](https://github.com/sandeep0431/classping/releases)
[![Platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-2FE0A8?style=flat-square)](#build--test)
[![Offline First](https://img.shields.io/badge/mode-100%25%20offline%20core-2A1E8F?style=flat-square)](#privacy--security)
[![Tests](https://img.shields.io/badge/unit%20tests-36%2F36%20passed-2E7D32?style=flat-square)](#build--test)

</div>

---

## Direct APK Download (v1.3.0)

Skip the source archives—download the APK directly for your device:

| Architecture | File | Size | Best For |
| :--- | :--- | :---: | :--- |
| **`arm64-v8a`** *(Recommended)* | [**Download APK**](https://github.com/sandeep0431/classping/releases/download/v1.3.0/ClassPing-1.3.0-arm64-v8a-release.apk) | `13.87 MiB` | Most modern Android phones |
| **`armeabi-v7a`** | [**Download APK**](https://github.com/sandeep0431/classping/releases/download/v1.3.0/ClassPing-1.3.0-armeabi-v7a-release.apk) | `9.78 MiB` | Older 32-bit ARM devices |

> **First-time install note:** Because ClassPing is installed outside Google Play, Android 13+ may restrict *Display over other apps* behind **Restricted settings**. To unlock it: open **Phone Settings → Apps → ClassPing → ⋮ → Allow restricted settings**, then enable *Display over other apps*.
>
> **Upgrading from v1.0.14?** Install `v1.3.0` once from the links above (your timetable, attendance, and alarms are preserved). After that, ClassPing checks `sandeep0431/classping` automatically every 12 hours on app open.

---

## Key Features

- **Smart Auto-Detect Import (Timetable):** Tap the single top-bar **Import** icon in **Timetable** and upload **any** supported file—ClassPing detects and processes it automatically:
  - **Images (`JPG` / `PNG` / `WEBP`)** → On-device ML Kit OCR pipeline & review screen
  - **Excel (`.xlsx`)** → Zero-dependency offline parser (timetable, attendance logs, or college summaries)
  - **JSON** → ClassPing backup or `days_schedule` timetable schema
  - **CSV** → Timetable or attendance spreadsheets
  - **GitHub Presets** → Load curated shared timetables directly from `timetables/`
- **Offline Excel (`.xlsx`) & CSV Export:** Export a 3-sheet workbook (`Timetable`, `Attendance`, `Attendance Summary`) or a full JSON backup right from **Settings → Backup & export**.
- **Upgraded On-Device OCR Engine:** Image quality analysis, selective preprocessing (resize, deskew, contrast stretch, adaptive threshold), table grid detection, bounding-box cell mapping, hybrid parsing with reconciliation, deterministic subject correction, and manual review before saving—all 100% offline.
- **Silent Class Reminders & Follow-Ups:** Uses a silent notification channel (no sound, no vibration) scheduled via `AlarmManager.setAlarmClock(...)`. Defaults to **5 minutes after class starts**, opens a direct full-screen prompt when permitted, and auto re-prompts up to **3× every 5 minutes** while attendance remains pending.
- **Holiday Mode:** Quick *"Is today a holiday?"* banner on Home, extra holiday date picker in Settings, and a one-tap skip-all-today button on the prompt screen.
- **Home-Screen Attendance Widget:** Resizable `4×3` native widget (Light & Dark mode) showing overall attendance %, target, refresh button, and a scrollable list of all subjects with progress bars and *Can miss / Attend next* margins.
- **Past Attendance & Sample Templates:** Log past classes directly via **Attendance → History → `+`** (pick any subject, past date, and status) or tap **Save sample Excel template** inside **Timetable → Import**.
- **Minimal Settings & Auto Update Checker:** Streamlined 5-section Settings (**Reminders**, **Permissions**, **Attendance & theme**, **Holidays**, **Backup & export**) plus a 12-hour throttled GitHub Releases check that displays an inline update banner on **Home**.

---

## System Architecture

```mermaid
flowchart TD
    subgraph UI["Jetpack Compose UI (Material 3)"]
        HOME["Home Screen + Update Banner"]
        TT["Timetable + Smart Import Menu"]
        ATT["Attendance & History"]
        SET["Minimal Settings (5 Sections)"]
        PROMPT["Full-Screen Prompt Activity"]
    end

    subgraph CORE["State, Domain & Data"]
        VM["BellSyncViewModel"]
        REPO["BellSyncRepository"]
        DB["Room Database (Local)"]
        DS["DataStore Preferences"]
        WIDGET["Home-Screen Widget (RemoteViews)"]
    end

    subgraph PLAT["Android Platform Services"]
        SCHED["AlarmScheduler (setAlarmClock)"]
        RCV["AlarmReceiver + WakeLock"]
        NOTIF["NotificationHelper (Silent Channel)"]
        UPD["AppUpdateChecker (12h GitHub Check)"]
    end

    HOME & TT & ATT & SET --> VM
    VM --> REPO
    VM --> UPD
    REPO --> DB
    REPO --> DS
    DB --> WIDGET
    REPO --> SCHED
    SCHED --> RCV
    RCV --> NOTIF
    NOTIF --> PROMPT
    PROMPT --> REPO
```

---

## Smart Import & On-Device OCR Pipeline

```mermaid
flowchart LR
    PICK["Pick Any File in Timetable"] --> DETECT{"Detect File Type"}

    DETECT -->|"Image (JPG/PNG/WEBP)"| QA["Quality Analyzer"]
    QA --> PREP["Selective Preprocessor"]
    PREP --> MLKIT["Bundled ML Kit OCR"]
    MLKIT --> GRID["Table Grid & Cell Mapper"]
    GRID --> RECON["Hybrid Parser & Reconciler"]
    RECON --> FIX["Subject Correction Engine"]
    FIX --> REVIEW["Manual Review Screen"]

    DETECT -->|"Excel (.xlsx)"| XLSX["Zero-Dep OOXML Reader"]
    XLSX --> SHEET{"Sheet Auto-Detect"}
    SHEET -->|"Timetable"| SAVE["Deduplicating Import (Room)"]
    SHEET -->|"Attendance Log"| SAVE
    SHEET -->|"Summary Sheet"| SAVE

    DETECT -->|"JSON (Backup / days_schedule)"| JSON["Kotlinx Serialization"]
    DETECT -->|"CSV"| CSV["CSV / Attendance Parser"]
    JSON --> SAVE
    CSV --> SAVE
    REVIEW -->|"User Confirms"| SAVE
```

---

## Silent Reminder, Holiday & Auto Follow-Up Flow

```mermaid
sequenceDiagram
    participant Alarm as AlarmManager
    participant RCV as AlarmReceiver
    participant Prefs as DataStore (Holidays)
    participant DB as Room Database
    participant Notif as NotificationHelper
    participant Prompt as AttendancePromptActivity

    Alarm->>RCV: Trigger (default: 5 min after start)
    RCV->>Prefs: Check if today is a holiday
    alt Today is a holiday
        RCV->>Alarm: Skip today & schedule next week
    else Regular class day
        RCV->>DB: Ensure PENDING record exists
        RCV->>Notif: Post silent notification (no sound/vibration)
        Notif->>Prompt: Launch full-screen prompt (when permitted)
        alt User taps Present / Absent / Holiday
            Prompt->>DB: Record attendance & cancel follow-ups
        else No response
            RCV->>Alarm: Auto re-prompt every 5 min (up to 3x)
        end
    end
```

---

## Supported Excel (`.xlsx`) & CSV Formats

Headers are detected automatically (case-insensitive). Re-importing the same file never creates duplicate classes or double-counts attendance.

| Sheet Type | Required Columns | Optional Columns | Example Row |
| :--- | :--- | :--- | :--- |
| **Timetable** | `Subject`, `Day`, `Start`, `End` | `Room`, `Faculty`, `Notes`, `Offset` | `DBMS, Mon, 09:00, 10:00, C-201, Dr. Rao` |
| **Attendance Log** | `Subject`, `Date`, `Status` | `Time` | `DBMS, 2026-12-20, 09:00 - 10:00, Present` |
| **Attendance Summary** | `Subject`, `Attended`, `Total` | `Target %` | `DBMS, 18, 20, 75` |

> Accepts `Present`/`P`/`Yes`/`1`, `Absent`/`A`/`No`/`0`, `Cancelled`/`Holiday`, and `Pending`, plus Excel numeric times (`0.375` → `09:00`) and serial dates (`45658` → `2025-01-01`). When a workbook contains both an `Attendance` log and a derived `Attendance Summary` sheet (such as a ClassPing export), ClassPing imports the exact log sheet only so records are never double-counted.

---

## Privacy & Security

- **100% Local Core:** Timetables, attendance records, preferences, and OCR run entirely on-device—no accounts, backend servers, analytics, or ads.
- **Hardened File & Network Handling:**
  - `.xlsx` reader enforces a 2 MB raw file cap, zip-bomb limits (64 entries, 4 MB/entry, 10 MB total), and XXE-disabled XML parsing.
  - `.xlsx` / `.csv` exports neutralize Excel formula injection (`=`, `+`, `-`, `@`, `\t`, `\r`) and write cells as `inlineStr`.
  - GitHub preset fetches and update checks enforce **HTTPS**, strict host/path allowlists, disabled HTTP redirects (`instanceFollowRedirects = false`), and strict byte limits.
  - Deduplicating importer caps class counts, validates times (`0 ≤ start < end ≤ 1439`), and clamps reminder offsets (`-60..60`).

---

## Android Permissions & Notes

| Permission | Purpose |
| :--- | :--- |
| **`POST_NOTIFICATIONS`** | Display silent class reminders on Android 13+. |
| **`SCHEDULE_EXACT_ALARM`** | Deliver prompts at the exact scheduled minute via `setAlarmClock`. |
| **`SYSTEM_ALERT_WINDOW`** | Open the attendance screen directly over other apps when unlocked. |
| **`USE_FULL_SCREEN_INTENT`** | Optional OS-gated prompt display over the lock screen. |
| **`INTERNET`** | Used only when you check for app updates or load shared GitHub presets. |

> **Limitations:** Aggressive OEM battery savers may delay alarms unless ClassPing is exempted in battery settings. Release APKs are currently signed with the debug keystore until a private `.jks` signing key is configured.

---

## Build & Test

- **minSdk:** `26` (Android 8.0) · **compileSdk:** `35` · **targetSdk:** `34` · **JDK:** `17+`
- **APK Optimization:** R8 code shrinking, resource shrinking, `en` resource filtering, and ABI splits (`arm64-v8a` / `armeabi-v7a`)

```bash
# Run unit tests (36 tests across 12 suites)
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build R8-optimized ABI-specific release APKs
./gradlew assembleRelease -x lintVitalRelease
```

---

<div align="center">

Developed by **Sandeep** ❤️

</div>
