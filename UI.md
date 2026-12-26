# ClassPing — UI and Visual Design Specification

## 1. Design direction
Create a clean, polished, calm, student-focused interface. It should feel like a carefully designed productivity app—not a flashy AI demo.

**Visual keywords:** minimal, refined, legible, calm, functional, modern, friendly.

### Explicitly avoid
- Glitter, sparkles, shine, glossy surfaces, glassmorphism.
- Neon gradients or glowing borders.
- Excessive animations or parallax.
- Decorative 3D objects.
- AI-generated-looking visual clutter.
- Huge rounded cards everywhere.
- Too many accent colors.
- Overuse of icons when labels are clearer.

Prefer solid surfaces, subtle tonal contrast, restrained shadows (or no shadow), consistent spacing, and purposeful motion.

## 2. Design system
Use Material 3 as a base, but customize it to create a distinct identity.

### Color
Use a neutral base with one restrained accent color. Suggested palette:
- Light background: warm off-white, e.g. `#F7F7F5`
- Light surface: `#FFFFFF`
- Primary text: `#1C1C1C`
- Secondary text: `#6B7280`
- Divider/border: `#E5E7EB`
- Accent: muted forest green, e.g. `#2F6B57`
- Success: `#2E7D32`
- Warning: `#B7791F`
- Error/Absent: `#B42318`

Dark theme:
- Background: `#111312`
- Surface: `#1B1E1C`
- Elevated surface: `#232725`
- Primary text: `#F3F4F3`
- Secondary text: `#A7ADA9`
- Divider: `#303633`
- Accent: soft desaturated green, e.g. `#8CC7A8`

These are starting tokens; keep contrast accessible and verify in implementation. Avoid using color alone to communicate status.

## 3. Typography
- Use a clean sans-serif, preferably the default Android/Roboto or a carefully chosen system-compatible typeface.
- Strong hierarchy: screen title, section heading, body, metadata.
- Avoid excessive bold text.
- Keep time and attendance numbers easy to scan.
- Use tabular numerals for percentages and time if available.

Suggested hierarchy:
- Screen title: 24–28sp, semibold
- Section heading: 18–20sp, medium
- Body: 14–16sp, regular
- Metadata: 12–13sp, medium
- Button label: 14–16sp, medium

## 4. Layout and spacing
- Use an 8dp spacing rhythm, with 4dp adjustments where necessary.
- Screen horizontal padding: typically 20dp.
- Content sections: 20–24dp vertical separation.
- List rows: comfortable 56–72dp height depending on content.
- Prefer structured lists over many cards.
- Use cards only to group genuinely related information.
- Corner radii: restrained and consistent (8–16dp; larger only for prominent surfaces).
- Buttons and input fields should have consistent heights and shape.

## 5. Navigation
Use a bottom navigation bar with four destinations:
1. Home
2. Timetable
3. Attendance
4. Settings

Use simple line icons with labels. Current destination should be clearly indicated without glow or animated flourish. Keep secondary flows in normal navigation.

## 6. Screen specifications

### A. Onboarding
- One concise welcome screen.
- Explain: timetable image is processed on-device; no account needed.
- Primary CTA: “Set up timetable”.
- Secondary action: “Add classes manually”.
- Avoid multi-page onboarding unless genuinely needed.
- Permission requests should not appear all at once; request contextually.

### B. Home dashboard
Content hierarchy:
1. Greeting/date (small, understated).
2. Next class block: subject, time range, room, countdown.
3. Today's schedule as a compact chronological list.
4. Attendance summary (overall percentage and present/absent count).
5. Clear actions: “Scan timetable” and “Add class”.

Do not overload the dashboard with graphs. Use a compact progress indicator only when it adds clarity. Show an empty state when no timetable exists.

### C. Weekly timetable
- Weekday selector or horizontal day tabs.
- Class rows in time order.
- Each row: time range, subject, optional room/faculty, reminder status.
- Clear add button.
- Overflow menu for edit, duplicate, disable, delete.
- Display overlap warning in a restrained banner or dialog.
- Support accessible color labels, but don't rely only on color.

### D. OCR scanner/import
- Simple page title “Import timetable”.
- Main action: choose image.
- Optional camera action.
- Provide short privacy line: “Image is processed on this device.”
- Show processing state with a small progress indicator and text; no flashy scanning animation.
- OCR error state must offer retry or manual setup.

### E. OCR review
- Screen title: “Review timetable”.
- Present extracted classes in editable rows or a compact table.
- Show a subtle “Check this” label for uncertain entries.
- Every entry offers edit/delete.
- Add missing class action.
- Bottom primary action: “Confirm timetable”.
- Secondary action: “Scan again”.
- Never save silently before confirmation.

### F. Add/edit class form
Fields:
- Subject (required)
- Day(s) (required)
- Start time (required)
- End time (required)
- Room (optional)
- Faculty (optional)
- Reminder offset
- Enabled toggle

Use native Material fields, time pickers, and day chips. Errors should be inline and specific. Keep the Save action visible without covering keyboard input.

### G. Attendance prompt Activity
This screen is the central interaction. It must be clean, instantly readable, and distraction-free.

Content:
- Small app label “ClassPing”
- Subject name as primary title
- Time range
- Optional room/faculty metadata
- Question: “Are you attending this class?”
- Two clear actions: “Present” and “Absent”
- A quiet “Dismiss” or close action

Design notes:
- Use a solid background and one accent color.
- No shine, glitter, glow, glassmorphism, confetti, sound, or vibration.
- Make buttons large enough for quick tapping.
- Distinguish Present and Absent with label and icon, not color alone.
- Avoid unnecessary motion. If any transition is used, keep it short and subtle.
- If system launches it over lock screen, follow platform security behavior and avoid exposing sensitive extra data.
- Provide a notification tap fallback when full-screen display is unavailable.

### H. Attendance overview
- Overall attendance percentage prominently but not oversized.
- Subject list with percentage, attended/conducted count, and simple progress.
- Filters for current semester/date range if implemented.
- Avoid dense charts in MVP.

### I. Subject attendance details
- Subject name and target percentage.
- Present/absent totals.
- Simple progress bar.
- History list by date/status.
- Edit record action.

### J. Attendance history
- Chronological list or month calendar.
- Clear status text: Present, Absent, Pending, Cancelled.
- Filters by subject and status.
- Use date and subject as primary content.

### K. Settings
Sections:
- Reminders: enable, silent mode, offset.
- Permissions: notification, exact alarm, full-screen intent availability.
- Appearance: Light / Dark / System.
- Data: export, delete all.
- About: version, privacy, GitHub repository.

Permission rows should show Granted / Needed / Restricted accurately, with an explanatory action. Do not imply ClassPing can force a permission.

## 7. Interaction principles
- Actions should have clear labels.
- Use confirmation for destructive actions.
- Prefer undo snackbar for deletion where practical.
- Use inline validation.
- Keep transitions modest and optional.
- Provide visible feedback after Present/Absent is saved.
- Ensure the popup response is idempotent: repeated taps must not create duplicate records.
- Maintain state when rotating/recreating screens.
- Handle loading, error, empty, and success states.

## 8. Accessibility
- Follow WCAG-inspired contrast targets for text and controls.
- Support Android font scaling.
- Minimum touch target approximately 48dp.
- Add semantic labels to icons and controls.
- Do not use color as the only status indicator.
- Respect system animation preferences where possible.
- Test with TalkBack.

## 9. UI implementation instructions for Antigravity
- Build reusable Compose components: `ClassPingTopBar`, `ClassRow`, `AttendanceStatusChip`, `PrimaryButton`, `EmptyState`, `PermissionStatusRow`, `AttendanceSummary`.
- Centralize colors, typography, dimensions, and shapes in the theme.
- Do not hardcode styling independently across every screen.
- Avoid decorative placeholders and fake data in release builds.
- Use preview/sample data only for Compose previews or debug builds.
- Screens must be functional and connected to repositories, not just static mockups.
- Match this specification consistently across light and dark themes.
