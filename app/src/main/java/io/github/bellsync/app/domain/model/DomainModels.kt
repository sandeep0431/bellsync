package io.github.bellsync.app.domain.model

import io.github.bellsync.app.data.local.entity.AttendanceStatus

data class TimetableClassItem(
    val id: Long,
    val subjectId: Long,
    val subjectName: String,
    val dayOfWeek: Int,
    val startMinutesOfDay: Int,
    val endMinutesOfDay: Int,
    val room: String?,
    val faculty: String?,
    val reminderOffsetMinutes: Int,
    val enabled: Boolean,
    val notes: String?
)

data class AttendanceRecordItem(
    val id: Long,
    val timetableClassId: Long?,
    val subjectId: Long?,
    val subjectName: String,
    val timeRange: String,
    val occurrenceDate: String,
    val status: AttendanceStatus,
    val respondedAtEpochMillis: Long?,
    val manuallyEdited: Boolean
)

data class SubjectSummary(
    val subjectId: Long,
    val subjectName: String,
    val faculty: String?,
    val room: String?,
    val targetPercent: Int,
    val presentCount: Int,
    val absentCount: Int,
    val pendingCount: Int,
    val cancelledCount: Int,
    val conductedCount: Int,
    val percentage: Double?,
    val projection: AttendanceProjection
)

data class AttendanceProjection(
    val isAboveOrAtTarget: Boolean?,
    val classesSafeToMiss: Int,
    val classesNeededToReachTarget: Int,
    val explanation: String
)

data class ClassOverlap(
    val existingClass: TimetableClassItem,
    val message: String
)
