package io.github.bellsync.app.data.backup

import io.github.bellsync.app.domain.ocr.TimeParser
import io.github.bellsync.app.domain.ocr.TimetableOcrParser
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BellSyncBackup(
    val version: Int = 1,
    val exportedAtEpochMillis: Long,
    val subjects: List<BackupSubject>,
    val classes: List<BackupTimetableClass>,
    val attendanceRecords: List<BackupAttendanceRecord>
)

@Serializable
data class BackupSubject(
    val name: String,
    val facultyName: String? = null,
    val room: String? = null,
    val attendanceTargetPercent: Int? = null
)

@Serializable
data class BackupTimetableClass(
    val subjectName: String,
    val dayOfWeek: Int,
    val startMinutesOfDay: Int,
    val endMinutesOfDay: Int,
    val roomOverride: String? = null,
    val facultyOverride: String? = null,
    val reminderOffsetMinutes: Int = 0,
    val enabled: Boolean = true,
    val notes: String? = null
)

@Serializable
data class BackupAttendanceRecord(
    val subjectName: String,
    val timeRangeSnapshot: String,
    val occurrenceDate: String,
    val status: String,
    val respondedAtEpochMillis: Long? = null,
    val manuallyEdited: Boolean = false
)

/**
 * Alternate human-friendly timetable JSON schema keyed by weekday name
 * (e.g., `days_schedule: { "Monday": [{ "start": "09:00", "end": "10:00", "subject": "DBMS" }] }`).
 */
@Serializable
data class DaysScheduleTimetable(
    val title: String? = null,
    @SerialName("days_schedule")
    val daysSchedule: Map<String, List<DaysScheduleEntry>> = emptyMap()
)

@Serializable
data class DaysScheduleEntry(
    val start: String,
    val end: String,
    val subject: String,
    val faculty: String? = null,
    val room: String? = null,
    val note: String? = null,
    @SerialName("details_as_shown")
    val detailsAsShown: List<String> = emptyList()
)

data class DaysScheduleConversionResult(
    val classes: List<BackupTimetableClass>,
    val skippedFreeSlots: Int,
    val skippedInvalidSlots: Int
)

object DaysScheduleConverter {
    fun convert(
        schedule: DaysScheduleTimetable,
        defaultOffsetMinutes: Int = -5
    ): DaysScheduleConversionResult {
        val result = mutableListOf<BackupTimetableClass>()
        var skippedFree = 0
        var skippedInvalid = 0

        for ((dayName, entries) in schedule.daysSchedule) {
            val dayOfWeek = TimetableOcrParser.parseDayOfWeek(dayName)
            if (dayOfWeek == null) {
                skippedInvalid += entries.size
                continue
            }

            for (entry in entries) {
                val subject = entry.subject.trim()
                if (subject.equals("FREE", ignoreCase = true) || subject.isBlank()) {
                    skippedFree++
                    continue
                }

                val startMin = TimeParser.parseSingleTime(entry.start)
                val endMin = TimeParser.parseSingleTime(entry.end)
                if (startMin == null || endMin == null || startMin >= endMin) {
                    skippedInvalid++
                    continue
                }

                val combinedNotes = buildList {
                    if (entry.detailsAsShown.isNotEmpty()) {
                        add(entry.detailsAsShown.joinToString(" | "))
                    }
                    entry.note?.takeIf { it.isNotBlank() }?.let { add(it.trim()) }
                }.joinToString("\n").takeIf { it.isNotBlank() }

                result += BackupTimetableClass(
                    subjectName = subject,
                    dayOfWeek = dayOfWeek,
                    startMinutesOfDay = startMin,
                    endMinutesOfDay = endMin,
                    roomOverride = entry.room?.trim()?.takeIf { it.isNotBlank() },
                    facultyOverride = entry.faculty?.trim()?.takeIf { it.isNotBlank() },
                    reminderOffsetMinutes = defaultOffsetMinutes,
                    enabled = true,
                    notes = combinedNotes
                )
            }
        }

        return DaysScheduleConversionResult(
            classes = result.sortedWith(compareBy({ it.dayOfWeek }, { it.startMinutesOfDay }, { it.subjectName })),
            skippedFreeSlots = skippedFree,
            skippedInvalidSlots = skippedInvalid
        )
    }
}
