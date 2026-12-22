package io.github.bellsync.app.domain.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetableOcrParserTest {

    @Test
    fun parsesLineBasedSchedule() {
        val elements = listOf(
            OcrTextElement("Monday", null),
            OcrTextElement("09:00 - 10:00 Data Structures Room 204", null),
            OcrTextElement("Tuesday 10:30 to 11:30 Operating Systems", null)
        )

        val result = TimetableOcrParser.parse(elements)
        assertEquals(2, result.drafts.size)

        assertEquals(1, result.drafts[0].dayOfWeek)
        assertEquals("Data Structures", result.drafts[0].subjectName)
        assertEquals("204", result.drafts[0].room)
        assertEquals(540, result.drafts[0].startMinutesOfDay)
        assertEquals(600, result.drafts[0].endMinutesOfDay)

        assertEquals(2, result.drafts[1].dayOfWeek)
        assertEquals("Operating Systems", result.drafts[1].subjectName)
        assertEquals(630, result.drafts[1].startMinutesOfDay)
        assertEquals(690, result.drafts[1].endMinutesOfDay)
    }

    @Test
    fun parsesGridWithDayColumnsAndTimeRows() {
        val elements = listOf(
            OcrTextElement("Mon", OcrBoundingBox(200, 10, 300, 50)),
            OcrTextElement("Tue", OcrBoundingBox(350, 10, 450, 50)),
            OcrTextElement("09:00-10:00", OcrBoundingBox(10, 100, 150, 150)),
            OcrTextElement("10:00-11:00", OcrBoundingBox(10, 200, 150, 250)),
            OcrTextElement("Algorithms", OcrBoundingBox(200, 100, 300, 150)),
            OcrTextElement("Databases", OcrBoundingBox(350, 200, 450, 250))
        )

        val result = TimetableOcrParser.parse(elements)
        assertEquals(2, result.drafts.size)

        val algo = result.drafts.first { it.subjectName == "Algorithms" }
        assertEquals(1, algo.dayOfWeek)
        assertEquals(540, algo.startMinutesOfDay)
        assertEquals(600, algo.endMinutesOfDay)

        val db = result.drafts.first { it.subjectName == "Databases" }
        assertEquals(2, db.dayOfWeek)
        assertEquals(600, db.startMinutesOfDay)
        assertEquals(660, db.endMinutesOfDay)
    }

    @Test
    fun marksEntryUncertainWhenNoDaySeenInLineMode() {
        val elements = listOf(
            OcrTextElement("10:00 - 11:00 Physics", null)
        )
        val result = TimetableOcrParser.parse(elements)
        assertEquals(1, result.drafts.size)
        assertTrue(result.drafts[0].needsReview)
    }
}
