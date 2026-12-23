package io.github.bellsync.app.domain.timetable

import io.github.bellsync.app.domain.model.TimetableClassItem
import org.junit.Assert.assertEquals
import org.junit.Test

class TimetableCsvParserTest {

    @Test
    fun parsesCsvWithHeaderBomAndQuotedFields() {
        val raw = """
            Subject,Day,Start,End,Room,Faculty,Notes
            "Data Structures, Lab",Monday,09:00,11:00,Lab 2,Dr. Rao,"Bring laptop"
            DBMS,Wed,1:00 PM,2:00 PM,Room 204,,
            BadRow,InvalidDay,09:00,10:00,,,
        """.trimIndent().let { "\uFEFF$it" }

        val result = TimetableCsvParser.parse(raw, defaultOffsetMinutes = -5)
        assertEquals(2, result.classes.size)
        assertEquals(1, result.skippedRows)

        val first = result.classes[0]
        assertEquals("Data Structures, Lab", first.subjectName)
        assertEquals(1, first.dayOfWeek)
        assertEquals(9 * 60, first.startMinutesOfDay)
        assertEquals(11 * 60, first.endMinutesOfDay)
        assertEquals("Lab 2", first.roomOverride)
        assertEquals("Dr. Rao", first.facultyOverride)
        assertEquals("Bring laptop", first.notes)
        assertEquals(-5, first.reminderOffsetMinutes)

        val second = result.classes[1]
        assertEquals("DBMS", second.subjectName)
        assertEquals(3, second.dayOfWeek)
        assertEquals(13 * 60, second.startMinutesOfDay)
        assertEquals(14 * 60, second.endMinutesOfDay)
    }

    @Test
    fun exportAndReimportRoundTripsCleanly() {
        val classes = listOf(
            TimetableClassItem(1L, 1L, "DBMS", 1, 9 * 60, 10 * 60, "Room 204", "Dr. Sen", -5, true, "Core"),
            TimetableClassItem(2L, 2L, "OS, Lab", 2, 14 * 60, 16 * 60, "Lab 1", null, -5, true, null)
        )

        val csv = TimetableCsvParser.export(classes)
        val parsed = TimetableCsvParser.parse(csv)
        assertEquals(2, parsed.classes.size)
        assertEquals(0, parsed.skippedRows)
        assertEquals("OS, Lab", parsed.classes[1].subjectName)
        assertEquals(14 * 60, parsed.classes[1].startMinutesOfDay)
        assertEquals(16 * 60, parsed.classes[1].endMinutesOfDay)
    }
}
