package io.github.bellsync.app.domain.timetable

import io.github.bellsync.app.domain.model.ClassOverlap
import io.github.bellsync.app.domain.model.TimetableClassItem

object OverlapDetector {

    /**
     * Returns any classes on [dayOfWeek] whose [start, end) interval overlaps [startMinutes, endMinutes).
     * Excludes [excludeClassId] when editing an existing class.
     */
    fun findOverlaps(
        existingClasses: List<TimetableClassItem>,
        dayOfWeek: Int,
        startMinutes: Int,
        endMinutes: Int,
        excludeClassId: Long? = null
    ): List<ClassOverlap> {
        if (startMinutes >= endMinutes) return emptyList()
        return existingClasses
            .filter { item ->
                item.dayOfWeek == dayOfWeek &&
                    item.id != excludeClassId &&
                    startMinutes < item.endMinutesOfDay &&
                    endMinutes > item.startMinutesOfDay
            }
            .map { item ->
                val timeRange = TimeFormatters.formatTimeRange(item.startMinutesOfDay, item.endMinutesOfDay)
                ClassOverlap(
                    existingClass = item,
                    message = "Overlaps with ${item.subjectName} ($timeRange) on ${TimeFormatters.dayShortName(dayOfWeek)}"
                )
            }
    }
}
