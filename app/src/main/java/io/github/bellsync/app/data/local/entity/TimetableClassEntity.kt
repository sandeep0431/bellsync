package io.github.bellsync.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Represents a recurring weekly class slot.
 * [dayOfWeek] follows ISO-8601: 1 = Monday .. 7 = Sunday.
 */
@Entity(
    tableName = "timetable_classes",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["subjectId"]), Index(value = ["dayOfWeek", "startMinutesOfDay"])]
)
data class TimetableClassEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val subjectId: Long,
    val dayOfWeek: Int,
    val startMinutesOfDay: Int,
    val endMinutesOfDay: Int,
    val roomOverride: String? = null,
    val facultyOverride: String? = null,
    val reminderOffsetMinutes: Int = 0,
    val enabled: Boolean = true,
    val notes: String? = null
)
