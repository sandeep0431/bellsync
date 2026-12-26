package io.github.bellsync.app.domain.timetable

import io.github.bellsync.app.data.backup.DaysScheduleConverter
import io.github.bellsync.app.data.backup.DaysScheduleTimetable
import io.github.bellsync.app.data.backup.XlsxWorkbookReader
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ImportBugRegressionTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun acceptsStringAndArrayDetailsAsShown() {
        val raw = """
            {
              "title": "Test",
              "days_schedule": {
                "MONDAY": [
                  {
                    "start": "11:00",
                    "end": "12:00",
                    "subject": "CGA",
                    "faculty": "SKB",
                    "room": "B-205",
                    "details_as_shown": "CGA (SKB)"
                  },
                  {
                    "start": "12:00",
                    "end": "13:00",
                    "subject": "CD",
                    "details_as_shown": ["CD (BN)", "B-205"]
                  },
                  {
                    "start": "14:00",
                    "end": "15:00",
                    "subject": "FREE"
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = json.decodeFromString<DaysScheduleTimetable>(raw)
        val converted = DaysScheduleConverter.convert(parsed)
        assertEquals(2, converted.classes.size)
        assertEquals(1, converted.skippedFreeSlots)
        assertEquals(0, converted.skippedInvalidSlots)
        assertEquals("CGA (SKB)", converted.classes[0].notes)
        assertEquals("CD (BN) | B-205", converted.classes[1].notes)
    }

    @Test
    fun skipsFreeRowsInSpreadsheetTimetable() {
        val rows = listOf(
            listOf("Day", "Start", "End", "Subject", "Faculty", "Room"),
            listOf("MONDAY", "09:00", "11:00", "FREE", "", ""),
            listOf("MONDAY", "11:00", "12:00", "CGA", "SKB", "B-205")
        )
        val res = TimetableCsvParser.parseRows(rows)
        assertEquals(1, res.classes.size)
        assertEquals("CGA", res.classes[0].subjectName)
        assertEquals(1, res.skippedRows)
    }

    @Test
    fun testsUserDownloadedCse6thSemFilesWhenPresent() {
        val jsonFile = File("C:/Users/kumar/Downloads/cse_6th_sem_timetable.json")
        if (jsonFile.exists()) {
            val schedule = json.decodeFromString<DaysScheduleTimetable>(jsonFile.readText(Charsets.UTF_8))
            val res = DaysScheduleConverter.convert(schedule)
            println("USER_JSON classes=${res.classes.size} free=${res.skippedFreeSlots} invalid=${res.skippedInvalidSlots}")
            assertTrue(res.classes.isNotEmpty())
            assertEquals(0, res.skippedInvalidSlots)
            assertFalse(res.classes.any { it.subjectName.equals("FREE", ignoreCase = true) })
        }

        val xlsxFile = File("C:/Users/kumar/Downloads/cse_6th_sem_timetable.xlsx")
        if (xlsxFile.exists()) {
            val wb = XlsxWorkbookReader.read(xlsxFile.readBytes())
            val res = SpreadsheetImportParser.parseWorkbook(wb)
            println("USER_XLSX sheets=${wb.sheets.map { it.name }} classes=${res.classes.size} att=${res.attendanceRecords.size} skipped=${res.skippedRows}")
            assertTrue(res.classes.isNotEmpty())
            assertFalse(res.classes.any { it.subjectName.equals("FREE", ignoreCase = true) })
        }
    }
}
