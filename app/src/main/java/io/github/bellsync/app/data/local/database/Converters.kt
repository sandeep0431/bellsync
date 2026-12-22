package io.github.bellsync.app.data.local.database

import androidx.room.TypeConverter
import io.github.bellsync.app.data.local.entity.AttendanceStatus

class Converters {
    @TypeConverter
    fun fromAttendanceStatus(status: AttendanceStatus): String = status.name

    @TypeConverter
    fun toAttendanceStatus(value: String): AttendanceStatus =
        runCatching { AttendanceStatus.valueOf(value) }.getOrDefault(AttendanceStatus.PENDING)
}
