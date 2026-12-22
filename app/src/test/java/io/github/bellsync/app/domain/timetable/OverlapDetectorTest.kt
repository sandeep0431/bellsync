package io.github.bellsync.app.domain.timetable

import io.github.bellsync.app.domain.model.TimetableClassItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlapDetectorTest {

    private fun sampleClass(id: Long, day: Int, start: Int, end: Int) = TimetableClassItem(
        id = id,
        subjectId = 1L,
        subjectName = "Subject $id",
        dayOfWeek = day,
        startMinutesOfDay = start,
        endMinutesOfDay = end,
        room = null,
        faculty = null,
        reminderOffsetMinutes = 0,
        enabled = true,
        notes = null
    )

    @Test
    fun detectsOverlappingClassOnSameDay() {
        val existing = listOf(sampleClass(1L, 1, 540, 600))
        val overlaps = OverlapDetector.findOverlaps(existing, dayOfWeek = 1, startMinutes = 570, endMinutes = 630)
        assertEquals(1, overlaps.size)
    }

    @Test
    fun ignoresAdjacentNonOverlappingClasses() {
        val existing = listOf(sampleClass(1L, 1, 540, 600))
        val overlaps = OverlapDetector.findOverlaps(existing, dayOfWeek = 1, startMinutes = 600, endMinutes = 660)
        assertTrue(overlaps.isEmpty())
    }

    @Test
    fun excludesSelfWhenEditing() {
        val existing = listOf(sampleClass(1L, 1, 540, 600))
        val overlaps = OverlapDetector.findOverlaps(
            existingClasses = existing,
            dayOfWeek = 1,
            startMinutes = 540,
            endMinutes = 600,
            excludeClassId = 1L
        )
        assertTrue(overlaps.isEmpty())
    }
}
