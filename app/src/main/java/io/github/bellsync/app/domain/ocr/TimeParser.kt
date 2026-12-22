package io.github.bellsync.app.domain.ocr

data class ParsedTimeRange(
    val startMinutesOfDay: Int,
    val endMinutesOfDay: Int
)

object TimeParser {

    private val timeTokenPattern = Regex(
        """(?i)\b(\d{1,2})[:.](\d{2})\s*(am|pm)?\b"""
    )

    private val rangePattern = Regex(
        """(?i)\b(\d{1,2})[:.](\d{2})\s*(am|pm)?\s*(?:-|–|—|to)\s*(\d{1,2})[:.](\d{2})\s*(am|pm)?\b"""
    )

    fun parseSingleTime(input: String): Int? {
        val match = timeTokenPattern.find(input.trim()) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        val amPm = match.groupValues[3].lowercase().takeIf { it.isNotBlank() }
        return toMinutesOfDay(hour, minute, amPm)
    }

    fun parseTimeRange(input: String): ParsedTimeRange? {
        val match = rangePattern.find(input) ?: return null
        val startHour = match.groupValues[1].toIntOrNull() ?: return null
        val startMin = match.groupValues[2].toIntOrNull() ?: return null
        val startAmPmRaw = match.groupValues[3].lowercase().takeIf { it.isNotBlank() }

        val endHour = match.groupValues[4].toIntOrNull() ?: return null
        val endMin = match.groupValues[5].toIntOrNull() ?: return null
        val endAmPmRaw = match.groupValues[6].lowercase().takeIf { it.isNotBlank() }

        // Infer missing AM/PM on start when end specifies AM/PM (e.g., "1:00 - 2:00 PM" or "11:00 - 12:00 PM")
        val inferredStartAmPm = when {
            startAmPmRaw != null -> startAmPmRaw
            endAmPmRaw == "pm" && startHour in 1..11 && startHour <= endHour -> "pm"
            endAmPmRaw == "pm" && startHour == 11 && endHour == 12 -> "am"
            endAmPmRaw == "am" && startHour in 1..12 -> "am"
            else -> null
        }

        val startMinutes = toMinutesOfDay(startHour, startMin, inferredStartAmPm) ?: return null
        var endMinutes = toMinutesOfDay(endHour, endMin, endAmPmRaw) ?: return null

        // Handle common 12-hour college timetable ranges without AM/PM (e.g., "12:00 - 1:00", "1:00 - 2:00")
        if (startAmPmRaw == null && endAmPmRaw == null && endMinutes <= startMinutes && endHour in 1..7) {
            endMinutes = toMinutesOfDay(endHour + 12, endMin, null) ?: return null
        }

        if (startMinutes >= endMinutes) return null
        return ParsedTimeRange(startMinutes, endMinutes)
    }

    private fun toMinutesOfDay(hour: Int, minute: Int, amPm: String?): Int? {
        if (minute !in 0..59) return null
        val hour24 = when (amPm) {
            "am" -> {
                if (hour !in 1..12) return null
                if (hour == 12) 0 else hour
            }
            "pm" -> {
                if (hour !in 1..12) return null
                if (hour == 12) 12 else hour + 12
            }
            else -> {
                if (hour !in 0..23) return null
                hour
            }
        }
        return hour24 * 60 + minute
    }
}
