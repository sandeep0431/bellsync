package io.github.bellsync.app.data.backup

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
