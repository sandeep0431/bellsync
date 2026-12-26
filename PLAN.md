# ClassPing — Product and Technical Plan

## 1. Product vision
**ClassPing** is an open-source, offline-first Android attendance companion. Students add a weekly timetable once, then receive a silent visual prompt at class time to record whether they are attending.

Tagline: **“Sync your timetable. Confirm your attendance.”**

ClassPing records self-reported attendance locally. It does not integrate with or automate a college's third-party attendance portal.

## 2. Goals
- Reduce friction of remembering to record attendance.
- Make timetable setup easy through image OCR plus manual editing.
- Give students control over class entries and attendance history.
- Keep user data private and on-device.
- Distribute APKs from GitHub Releases without Play Store publication.

## 3. Non-goals
- No college portal integration or attendance bypass.
- No account, cloud backend, social features, ads, or tracking.
- No generative AI or general-purpose OCR.
- No guaranteed screen launch against Android restrictions.
- No automatic proof that a student is physically present; Present/Absent is user-reported.

## 4. User journeys

### First launch
1. Welcome and short privacy explanation.
2. User chooses “Scan timetable” or “Create manually”.
3. If scanning: select image → OCR → review/edit → confirm.
4. User checks reminder preferences.
5. App explains and requests notification/exact-alarm/full-screen-related access only as needed.
6. Dashboard shows today's schedule.

### Scan timetable
1. Open Timetable → Import image.
2. Select/capture timetable image.
3. On-device ML Kit recognizes text.
4. Deterministic parser maps day/time/subject based on text and bounding boxes.
5. Review list/table shows extracted entries and confidence/uncertainty cues.
6. User edits, deletes, or adds classes.
7. Confirm → save to Room → schedule reminders.

### Manually add class
- Subject name required.
- Day or multiple weekdays required.
- Start/end time required and validated.
- Room/faculty optional.
- Reminder offset and enabled toggle.
- Save returns to timetable.

### Class reminder
1. Alarm event occurs.
2. App posts a silent notification.
3. Where Android permits and user has granted relevant access, a full-screen attendance prompt may be presented.
4. Prompt offers Present, Absent, and Dismiss.
5. Action saves attendance for the correct class/date.
6. If full-screen presentation is unavailable, user can tap notification to open prompt.

### Attendance correction
- User opens Attendance → History or subject details.
- Selects a record and changes status.
- Record is marked manually edited.
- Analytics refresh.

## 5. MVP scope (v1.0)
1. Onboarding and privacy disclosure.
2. Home dashboard.
3. Weekly timetable.
4. OCR image import using on-device ML Kit.
5. OCR review/edit/confirm flow.
6. Manual add/edit/delete/duplicate.
7. Silent reminder scheduling.
8. Attendance prompt with Present/Absent/Dismiss.
9. Local attendance records.
10. Subject-wise and overall attendance summaries.
11. Settings and permission guidance.
12. GitHub APK release.

## 6. Later enhancements (not MVP blockers)
- CSV/JSON export and import.
- Semester profiles.
- Holiday and class-cancellation management.
- Home-screen widget.
- More timetable layout templates.
- Optional local image retention.
- Accessibility refinements and localization.
- Backup file encryption.
- Additional themes.

## 7. Information architecture
Bottom navigation:
- **Home** — next class, today overview, attendance snapshot.
- **Timetable** — weekly schedule, scan/import, manual add.
- **Attendance** — overview, subjects, history/calendar.
- **Settings** — reminders, permissions, appearance, privacy, backup.

Secondary screens:
- Onboarding
- OCR image selection
- OCR review
- Add/edit class
- Subject details
- Attendance record edit
- Permission guide
- About/privacy

## 8. Data model (conceptual)
### Subject
- `id` (primary key)
- `name`
- `facultyName` (nullable)
- `room` (nullable)
- `attendanceTargetPercent` (default app setting or subject override)

### TimetableClass
- `id`
- `subjectId` (foreign key)
- `dayOfWeek` (ISO or documented convention)
- `startMinutesOfDay`
- `endMinutesOfDay`
- `reminderOffsetMinutes`
- `enabled`
- optional notes

### AttendanceRecord
- `id`
- `timetableClassId`
- `occurrenceDate`
- `status`: PRESENT / ABSENT / PENDING / CANCELLED
- `respondedAt` (nullable)
- `manuallyEdited`
- unique key for class occurrence and date

### AppPreferences
- theme mode
- silent reminder setting
- default offset
- popup preference
- target attendance percentage
- optional onboarding completed flag

## 9. Attendance calculation
For a subject:
- Conducted/resolved count = PRESENT + ABSENT
- Attendance percentage = PRESENT / (PRESENT + ABSENT) × 100
- PENDING and CANCELLED excluded.
- If denominator is zero, display “—” or “No records yet”.
- Clearly label projections as estimates, not guarantees.
- Explain any “classes safe to miss/need to attend” calculation.

## 10. Reminder design
- Reminder schedule derived from timetable class and chosen offset.
- Prefer scheduling the next occurrence per class, then reschedule after handling or app changes.
- Exact alarm permission/access is Android-version and device dependent.
- Handle notification permission separately.
- Full-screen notification pathway may be restricted; implement tap-to-open fallback.
- Silent notification channel: no sound, no vibration.
- Dismiss/no response remains pending; do not auto-mark absent.
- Stable alarm IDs and cancellation logic prevent duplicate schedules.
- Reschedule after reboot/time/timezone change, app update, and timetable modification where relevant.

## 11. Privacy and security
- Local Room database.
- On-device OCR.
- No network calls in core workflow.
- No analytics, ads, or tracking SDK.
- Do not persist source image unless user chooses to.
- Provide clear data deletion.
- Export files remain under user control.
- GitHub README must state data handling plainly.

## 12. Release plan
- `v0.1`: UI shell + database + manual timetable.
- `v0.2`: OCR import/review.
- `v0.3`: alarm/notification prototype.
- `v0.4`: attendance records and analytics.
- `v0.5`: settings, permission UX, reliability fixes.
- `v1.0`: signed APK, docs, tested release.

## 13. Key risks
- Android background Activity launch restrictions.
- Exact alarm access varies by Android version and user settings.
- OEM battery optimization can delay alarms.
- OCR table layouts are varied and parsing may need user correction.
- Screen-on/full-screen display behavior differs by device.
- User-reported attendance is not verified physical attendance.

Mitigation: prototype reminder pathway early on a physical device; keep notification tap fallback; make OCR review mandatory; disclose limits.
