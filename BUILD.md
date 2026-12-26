# ClassPing — Build Guide

## 1. Purpose
ClassPing is an offline-first Android attendance assistant. A student imports a timetable image, reviews OCR results, corrects or manually adds classes, and receives a silent attendance prompt at scheduled class times. Attendance is stored locally.

This guide is intended for an AI coding agent (Google Antigravity) and human developer. Build in small, verifiable phases. Do not claim features work until they compile and have been tested on a real Android device.

## 2. Non-negotiable product rules
- Native Android application; do not use React Native, Flutter, or a web wrapper.
- Kotlin, Jetpack Compose, Material 3.
- OCR is limited to timetable image import/capture. No general-purpose OCR screen, chatbot, generative AI, or cloud AI.
- OCR must run on-device. Do not upload timetable images or extracted data.
- No login, backend, analytics SDK, ads, or mandatory internet connection for core functionality.
- Silent reminder by default: no sound and no vibration.
- OCR results must be reviewed and confirmed before they become the active timetable.
- Users can manually add, edit, duplicate, disable, and delete timetable classes.
- Attendance records must be editable by the user.
- Do not attempt to mark attendance inside third-party college apps or portals. ClassPing maintains its own records.
- Respect Android permission gates and background-launch restrictions. Never bypass OS restrictions.

## 3. Technology stack
- Language: Kotlin
- UI: Jetpack Compose + Material 3
- Architecture: MVVM with repository pattern; keep domain logic independent of UI
- Dependency injection: Hilt (optional; use consistently if adopted)
- Database: Room (SQLite)
- Preferences: DataStore
- OCR: Google ML Kit Text Recognition, on-device
- Image selection: Android Photo Picker
- Camera capture: CameraX (optional; implement after gallery import)
- Reminder scheduling: AlarmManager for exact reminders when allowed
- Alarm entry point: BroadcastReceiver
- Reminder display: NotificationManager and a dedicated native/Compose Activity for attendance prompt, launched through the supported full-screen notification pathway where permitted
- Non-exact background work: WorkManager only where appropriate
- Build: Gradle Kotlin DSL
- Distribution: signed APK through GitHub Releases

Use current stable versions compatible with the selected Android Gradle Plugin and SDK. Check compatibility before adding dependencies. Avoid unnecessary libraries.

## 4. Build setup
1. Create a native Android Studio project with Kotlin and Compose.
2. Set a clear application ID, for example `io.github.<owner>.ClassPing`; do not invent the owner's GitHub identity.
3. Set `minSdk` based on chosen dependency/device support; document it.
4. Target a current Android SDK.
5. Configure Compose, Room, DataStore, ML Kit, and optional CameraX.
6. Ensure Gradle sync and a clean debug build before implementing features.
7. Keep secrets out of source control. The core app should not require API keys.

## 5. Implementation sequence

### Phase A — Foundation
- Create app theme, typography, color tokens, navigation, and app shell.
- Create Home, Timetable, Attendance, and Settings destinations.
- Set up Room entities, DAOs, database, and repository.
- Add basic empty states and sample data only in a debug/demo mode.

Acceptance:
- App compiles and launches.
- Navigation works.
- Local data persists across app restarts.

### Phase B — Timetable management
- Build weekly timetable screen.
- Implement manual add/edit/delete/duplicate.
- Fields: subject, weekday(s), start time, end time, room (optional), faculty (optional), reminder offset, enabled flag.
- Support recurring weekly classes.
- Validate start < end.
- Detect overlaps and show a clear warning; allow user to proceed if intentional.
- Allow class entry for multiple weekdays.

Acceptance:
- All CRUD actions work and persist.
- User can correct data at any time.
- Overlap detection is not silently ignored.

### Phase C — OCR import
- Use Android Photo Picker to choose timetable image.
- Optionally add CameraX capture after image picker is stable.
- Run ML Kit text recognition locally.
- Use OCR bounding boxes and deterministic timetable parsing heuristics; do not use generative AI or network APIs.
- Recognize day names/abbreviations and common time formats, including `10:00 AM`, `10:00-11:00`, `10.00–11.00`, and `10:00 to 11:00`.
- Provide a review screen where each parsed class can be edited/deleted and additional classes manually added.
- Show uncertain/unparsed cells for user review.
- Save only after explicit confirmation.
- Discard temporary image by default after processing.

Acceptance:
- OCR works without internet.
- Image remains on device.
- Parsed data is never finalized without user confirmation.
- OCR failure offers manual entry instead of a dead end.

### Phase D — Silent reminders and popup
- Implement a scheduling service/repository that calculates next occurrences.
- Use stable PendingIntent identities for each class occurrence.
- Schedule exact alarms only when permitted; gracefully handle permission denial.
- Alarm receiver must do minimal work: post a notification and route to the attendance prompt using supported Android mechanisms.
- Use a dedicated notification channel with sound disabled and vibration disabled.
- Build a clean custom attendance Activity/screen with subject, time, room/faculty if available, and Present / Absent / Dismiss actions.
- Full-screen notification access may not be granted or may be restricted by Android version/device. Always implement a notification-tap fallback.
- Do not use `SYSTEM_ALERT_WINDOW` as the default strategy.
- Do not claim guaranteed full-screen launch on all devices.
- Restore/recalculate alarms after reboot, time/timezone change, timetable edits, and app updates where appropriate.
- Reconcile scheduled alarms against database state to avoid duplicates.

Acceptance:
- A test class can trigger the prompt at the configured time on a physical device.
- Prompt is silent and non-vibrating by default.
- Present/Absent action records the right class and date.
- Denied special access produces an understandable fallback.
- Reboot and schedule changes are tested.

### Phase E — Attendance and insights
- Record status per class occurrence and date: PRESENT, ABSENT, PENDING, optionally CANCELLED.
- Unique constraint should prevent duplicate records for the same class occurrence/date.
- Provide attendance history and subject-wise summaries.
- Define calculation semantics clearly: pending classes are excluded from conducted/attended denominator until resolved; cancelled classes are excluded.
- Allow corrections and retain a manual-edit indicator.
- Provide target percentage setting and transparent projection calculations.

Acceptance:
- Percentages match hand-calculated test cases.
- Editing a record refreshes summary values.
- Pending/cancelled classes are handled consistently.

### Phase F — Settings, reliability, release
- Silent mode on by default.
- Reminder offset settings.
- Theme: light/dark/system.
- Permission status page with links to relevant Android settings when possible.
- Export/import backup in a documented local format (optional MVP; no cloud sync).
- Add privacy/about screen.
- Generate signed APK and document installation steps.
- Add GitHub Release notes and checksums if feasible.

Acceptance:
- Release build compiles.
- Data deletion works.
- APK installation is tested on a clean device.
- README explains limitations, permissions, privacy, and installation.

## 6. Android permissions and special access
Request permissions contextually, with a concise explanation. Likely considerations:
- `POST_NOTIFICATIONS` on Android 13+
- `SCHEDULE_EXACT_ALARM` or appropriate exact-alarm access depending on target SDK and use case
- `USE_FULL_SCREEN_INTENT` for the full-screen notification route, subject to Android version and access eligibility
- `RECEIVE_BOOT_COMPLETED` for alarm restoration
- `WAKE_LOCK` only if genuinely needed
- Camera permission only if CameraX capture is implemented
- `SYSTEM_ALERT_WINDOW` is not part of the default MVP

Do not assume manifest declaration equals permission grant. Validate access at runtime and handle revocation.

## 7. Suggested module/package layout
Keep a single app module initially, organized by packages:

```text
app/src/main/java/<package>/
  data/
    local/
      dao/
      entity/
      database/
    repository/
    preferences/
  domain/
    model/
    attendance/
    timetable/
    scheduling/
    ocr/
  platform/
    alarm/
    notification/
    receiver/
  ui/
    navigation/
    theme/
    home/
    timetable/
    scanner/
    attendance/
    settings/
  popup/
```

## 8. Agent working rules
- Before coding, inspect the repository and report existing state.
- Do not overwrite or delete existing files without inspecting them.
- Implement one phase at a time.
- After each phase: build, run tests, fix compile errors, summarize files changed and remaining issues.
- Prefer clear, maintainable code over clever abstractions.
- Avoid placeholder buttons and fake functionality. If a feature is not implemented, label it visibly.
- Add unit tests for time parsing, timetable parsing, overlap detection, attendance calculations, and schedule calculations.
- Add instrumentation/manual test steps for alarms and popup behavior.
- Do not state “fully complete” unless acceptance criteria are verified.
