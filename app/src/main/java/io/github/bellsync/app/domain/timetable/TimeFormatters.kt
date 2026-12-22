package io.github.bellsync.app.domain.timetable

import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

object TimeFormatters {
    fun formatMinutesOfDay(minutesOfDay: Int): String {
        val clamped = minutesOfDay.coerceIn(0, 23 * 60 + 59)
        val hour24 = clamped / 60
        val minute = clamped % 60
        val amPm = if (hour24 < 12) "AM" else "PM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%d:%02d %s", hour12, minute, amPm)
    }

    fun formatTimeRange(startMinutes: Int, endMinutes: Int): String =
        "${formatMinutesOfDay(startMinutes)} – ${formatMinutesOfDay(endMinutes)}"

    fun dayShortName(dayOfWeek: Int): String =
        DayOfWeek.of(dayOfWeek.coerceIn(1, 7)).getDisplayName(TextStyle.SHORT, Locale.getDefault())

    fun dayFullName(dayOfWeek: Int): String =
        DayOfWeek.of(dayOfWeek.coerceIn(1, 7)).getDisplayName(TextStyle.FULL, Locale.getDefault())

    val REMINDER_OFFSET_OPTIONS = listOf(-5, 0, 5, 10, 15)

    fun formatReminderOffset(offsetMinutes: Int): String = when {
        offsetMinutes < 0 -> "${-offsetMinutes}m after"
        offsetMinutes == 0 -> "At class time"
        else -> "${offsetMinutes}m before"
    }
}
