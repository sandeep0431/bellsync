package io.github.bellsync.app.domain.timetable

import io.github.bellsync.app.data.backup.DaysScheduleConverter
import io.github.bellsync.app.data.backup.DaysScheduleTimetable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DaysScheduleImportTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parsesCseB5thSemTimetableJsonAndSkipsFreeSlots() {
        val file = File("C:/Users/kumar/Downloads/cse_b_5th_sem_timetable.json")
        if (!file.exists()) return // Skip gracefully on CI without local Downloads file

        val schedule = json.decodeFromString<DaysScheduleTimetable>(file.readText())
        val converted = DaysScheduleConverter.convert(schedule, defaultOffsetMinutes = -5)

        // Mon: 4 (skip 9-10, 14-15 FREE), Tue: 4 (skip 14-15 FREE), Wed: 5,
        // Thu: 3 (skip 9-11 FREE), Fri: 6, Sat: 0 (skip FREE), Sun: 0 (skip FREE) -> 22 classes, 6 FREE skipped
        assertEquals(22, converted.classes.size)
        assertEquals(6, converted.skippedFreeSlots)
        assertEquals(0, converted.skippedInvalidSlots)

        // Never imports plain FREE slots
        assertFalse(converted.classes.any { it.subjectName.equals("FREE", ignoreCase = true) })
        // Preserves room, faculty, and ambiguous cell notes
        val monAiml = converted.classes.first { it.dayOfWeek == 1 && it.subjectName == "AI&ML" }
        assertEquals(10 * 60, monAiml.startMinutesOfDay)
        assertEquals(11 * 60, monAiml.endMinutesOfDay)
        assertEquals("B-205", monAiml.roomOverride)
        assertEquals("GFb", monAiml.facultyOverride)

        val monSeminar = converted.classes.first { it.dayOfWeek == 1 && it.subjectName == "FREE / Seminar" }
        assertEquals(15 * 60, monSeminar.startMinutesOfDay)
        assertEquals(17 * 60, monSeminar.endMinutesOfDay)
        assertTrue(monSeminar.notes!!.contains("SPS-CS208"))
    }
}
