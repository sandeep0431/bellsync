# ClassPing — QA and Release Checklist

Use this checklist during development. Check an item only after it has been tested. A successful compile alone does not prove device-level alarm behavior.

## A. Project and build
- [x] Android Studio project opens and Gradle sync succeeds.
- [x] Debug build completes without errors.
- [x] Release build completes (`assembleRelease -x lintVitalRelease` with R8, resource shrinking, and `arm64-v8a` / `armeabi-v7a` ABI splits).
- [x] No API keys or secrets are committed.
- [x] Dependencies are compatible and documented.
- [x] App ID and versioning are set.
- [ ] No placeholder or inert controls are presented as completed features.

## B. UI and accessibility
- [ ] Home, Timetable, Attendance, and Settings navigation works.
- [ ] Empty states are helpful.
- [ ] UI supports light, dark, and system themes (if implemented).
- [ ] Layout works on small and large phones.
- [ ] Text scaling does not break critical screens.
- [ ] Touch targets are usable.
- [ ] Screen reader labels are meaningful.
- [ ] No glitter, shine, excessive gradients, or distracting effects.
- [ ] Loading, error, and success states are clear.

## C. Timetable manual CRUD
- [ ] Add class.
- [ ] Edit class.
- [ ] Delete class with confirmation/undo where appropriate.
- [ ] Duplicate class.
- [ ] Add class to multiple weekdays (if supported).
- [ ] Subject name validation.
- [ ] Start time must be before end time.
- [ ] Overlapping classes are detected and explained.
- [ ] Optional room/faculty fields can be blank.
- [ ] Timetable survives app restart.
- [ ] Changes correctly refresh scheduled reminders.

## D. OCR restrictions and privacy
- [ ] OCR only starts from timetable image import/capture flow.
- [ ] Image picker works.
- [ ] Camera flow works if included.
- [ ] ML Kit recognition works offline.
- [ ] No cloud OCR or generative AI API is used.
- [ ] No timetable image or extracted text is sent to a server.
- [ ] Temporary source image is discarded by default.
- [ ] OCR errors are visible and recoverable.
- [ ] Manual entry is available when OCR fails.

## E. OCR parser and review
- [ ] Day names and common abbreviations are recognized.
- [ ] 12-hour time formats parse.
- [ ] 24-hour time formats parse.
- [ ] Dotted time formats parse where supported.
- [ ] Time ranges parse.
- [ ] Subjects are mapped to correct day/time cells for supported layouts.
- [ ] Uncertain entries are highlighted.
- [ ] User can edit OCR results.
- [ ] User can delete OCR results.
- [ ] User can add missing entries in review.
- [ ] Nothing is saved as the final timetable before explicit confirmation.
- [x] Unit tests cover parser edge cases (`testDebugUnitTest` passed).

## F. Reminder permissions and scheduling
- [ ] Notification permission is requested contextually on applicable Android versions.
- [ ] Exact alarm access is checked before exact scheduling.
- [ ] Full-screen intent capability/access is checked where relevant.
- [ ] Denied permissions show an understandable explanation.
- [ ] Fallback notification is available.
- [ ] Alarm IDs are stable and no duplicates occur.
- [ ] Edit class reschedules alarm.
- [ ] Delete class cancels alarm.
- [ ] Disable class cancels alarm.
- [ ] Reboot restoration is tested.
- [ ] Timezone/time change behavior is tested.
- [ ] App update behavior is tested.
- [ ] Device battery optimization behavior is documented.

## G. Silent popup
- [ ] Popup shows correct subject.
- [ ] Popup shows correct start/end time.
- [ ] Optional room/faculty display correctly.
- [ ] Present action records PRESENT.
- [ ] Absent action records ABSENT.
- [ ] Dismiss action leaves PENDING.
- [ ] No response does not auto-mark ABSENT.
- [ ] No sound.
- [ ] No vibration.
- [ ] Popup/action does not create duplicate attendance records.
- [ ] Notification tap opens the correct attendance prompt.
- [ ] Full-screen behavior tested on target physical phone.
- [ ] Lock-screen behavior tested where applicable.
- [ ] App does not claim guaranteed full-screen behavior on every Android device.

## H. Attendance and analytics
- [ ] Records use the correct class occurrence and date.
- [ ] Unique constraint prevents duplicates.
- [ ] Pending records are excluded from percentage denominator.
- [ ] Cancelled records are excluded.
- [ ] Present/Absent counts are correct.
- [ ] Subject attendance percentage matches manual calculation.
- [ ] Overall attendance percentage matches defined logic.
- [ ] Zero denominator shows a safe empty value.
- [ ] Historical record can be edited.
- [ ] Manual edits are marked.
- [ ] Timetable edits do not silently corrupt past attendance.

## I. Data and settings
- [ ] Data remains local in core use.
- [ ] Data deletion works.
- [ ] Theme preference persists.
- [ ] Silent mode is enabled by default.
- [ ] Reminder offset preference persists.
- [ ] Permission status is accurately shown.
- [ ] Export/import tested if implemented.
- [ ] Privacy explanation matches actual implementation.

## J. GitHub release
- [ ] README contains setup, features, limitations, and installation steps.
- [ ] LICENSE is included.
- [ ] CONTRIBUTING guide is included if accepting contributions.
- [ ] APK is signed.
- [ ] APK installs on a clean test device.
- [ ] Release notes list known limitations.
- [ ] Version name and code are correct.
- [ ] Download artifact is attached to GitHub Release.
- [ ] No private data or debug sample timetable is bundled unintentionally.

## Release decision
- [ ] All critical acceptance criteria pass on a physical Android device.
- [ ] Known limitations are documented.
- [ ] No critical crashes or data-loss bugs remain.
