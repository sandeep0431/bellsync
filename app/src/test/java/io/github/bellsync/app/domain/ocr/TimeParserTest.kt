package io.github.bellsync.app.domain.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimeParserTest {

    @Test
    fun parses12HourFormats() {
        assertEquals(10 * 60, TimeParser.parseSingleTime("10:00 AM"))
        assertEquals(14 * 60 + 30, TimeParser.parseSingleTime("2:30 pm"))
        assertEquals(0, TimeParser.parseSingleTime("12:00 AM"))
        assertEquals(12 * 60, TimeParser.parseSingleTime("12:00 PM"))
    }

    @Test
    fun parses24HourAndDottedFormats() {
        assertEquals(14 * 60 + 15, TimeParser.parseSingleTime("14:15"))
        assertEquals(9 * 60 + 5, TimeParser.parseSingleTime("09.05"))
        assertEquals(10 * 60 + 30, TimeParser.parseSingleTime("10.30 AM"))
    }

    @Test
    fun parsesSupportedTimeRanges() {
        val r1 = TimeParser.parseTimeRange("10:00-11:00")
        assertEquals(ParsedTimeRange(600, 660), r1)

        val r2 = TimeParser.parseTimeRange("10.00–11.00")
        assertEquals(ParsedTimeRange(600, 660), r2)

        val r3 = TimeParser.parseTimeRange("10:00 to 11:30")
        assertEquals(ParsedTimeRange(600, 690), r3)

        val r4 = TimeParser.parseTimeRange("1:00 - 2:00 PM")
        assertEquals(ParsedTimeRange(13 * 60, 14 * 60), r4)
    }

    @Test
    fun rejectsInvalidRangeWhereStartAfterEnd() {
        assertNull(TimeParser.parseTimeRange("15:00 - 14:00"))
    }
}
