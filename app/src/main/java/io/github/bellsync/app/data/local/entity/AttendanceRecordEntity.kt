package io.github.bellsync.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class AttendanceStatus {
    PRESENT,
    ABSENT,
    PENDING,
    CANCELLED
}

/**
 * Stores attendance for a specific class occurrence on [occurrenceDate] (ISO yyyy-MM-dd).
 * Snapshots [subjectNameSnapshot] and [timeRangeSnapshot] so past records remain readable
 * even if the timetable is later edited or the class is deleted.
 */
@Entity(
    tableName = "attendance_records",
    foreignKeys = [
        ForeignKey(
            entity = TimetableClassEntity::class,
            parentColumns = ["id"],
            childColumns = ["timetableClassId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["timetableClassId", "occurrenceDate"], unique = true),
        Index(value = ["subjectId"]),
        Index(value = ["occurrenceDate"])
    ]
)
data class AttendanceRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val timetableClassId: Long?,
    val subjectId: Long?,
    val subjectNameSnapshot: String,
    val timeRangeSnapshot: String,
    val occurrenceDate: String,
    val status: AttendanceStatus,
    val respondedAtEpochMillis: Long? = null,
    val manuallyEdited: Boolean = false
)
