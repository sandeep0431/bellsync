package io.github.bellsync.app.domain.timetable

import io.github.bellsync.app.data.backup.XlsxSheet
import io.github.bellsync.app.data.backup.XlsxWorkbookReader
import io.github.bellsync.app.data.backup.XlsxWorkbookWriter
import io.github.bellsync.app.data.local.entity.AttendanceStatus
import io.github.bellsync.app.domain.model.AttendanceRecordItem
import io.github.bellsync.app.domain.model.TimetableClassItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class XlsxSpreadsheetTest {

    @Test
    fun roundTripWorkbookWithTimetableAndAttendance() {
        val classes = listOf(
            TimetableClassItem(
                id = 1L,
                subjectId = 1L,
                subjectName = "DBMS",
                dayOfWeek = 1,
                startMinutesOfDay = 9 * 60,
                endMinutesOfDay = 10 * 60,
                room = "C-201",
                faculty = "Dr. Rao",
                reminderOffsetMinutes = -5,
                enabled = true,
                notes = "=FORMULA_TEST"
            )
        )
        val records = listOf(
            AttendanceRecordItem(
                id = 1L,
                timetableClassId = 1L,
                subjectId = 1L,
                subjectName = "DBMS",
                timeRange = "09:00 - 10:00",
                occurrenceDate = "2026-12-20",
                status = AttendanceStatus.PRESENT,
                respondedAtEpochMillis = null,
                manuallyEdited = false
            ),
            AttendanceRecordItem(
                id = 2L,
                timetableClassId = 1L,
                subjectId = 1L,
                subjectName = "DBMS",
                timeRange = "09:00 - 10:00",
                occurrenceDate = "2026-12-21",
                status = AttendanceStatus.ABSENT,
                respondedAtEpochMillis = null,
                manuallyEdited = false
            )
        )

        val exportSheets = SpreadsheetImportParser.buildExportSheets(classes, records, 75)
        assertEquals(3, exportSheets.size)
        val xlsxBytes = XlsxWorkbookWriter.write(exportSheets)
        assertTrue(XlsxWorkbookReader.isXlsxHeader(xlsxBytes))

        val workbook = XlsxWorkbookReader.read(xlsxBytes)
        assertEquals(3, workbook.sheets.size)
        // Formula injection neutralized on write
        assertEquals("'=FORMULA_TEST", workbook.sheets[0].rows[1][6])

        val imported = SpreadsheetImportParser.parseWorkbook(workbook, defaultOffsetMinutes = -5)
        assertEquals(1, imported.classes.size)
        assertEquals("DBMS", imported.classes[0].subjectName)
        assertEquals(1, imported.classes[0].dayOfWeek)
        assertEquals(540, imported.classes[0].startMinutesOfDay)
        assertEquals(600, imported.classes[0].endMinutesOfDay)

        // Prefers the exact Attendance log (2 rows) and ignores derived Attendance Summary on round-trip
        assertEquals(2, imported.attendanceRecords.size)
        assertEquals("2026-12-21", imported.attendanceRecords[0].occurrenceDate)
        assertEquals("ABSENT", imported.attendanceRecords[0].status)
        assertEquals("2026-12-20", imported.attendanceRecords[1].occurrenceDate)
        assertEquals("PRESENT", imported.attendanceRecords[1].status)
    }

    @Test
    fun parsesSharedStringsAndExcelSerialTimesAndDates() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun put(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            put(
                "xl/sharedStrings.xml",
                """<?xml version="1.0"?><sst><si><t>Subject</t></si><si><t>Day</t></si><si><t>Start</t></si><si><t>End</t></si><si><t>Operating Systems</t></si><si><t>Tue</t></si><si><t>Date</t></si><si><t>Status</t></si><si><t>P</t></si></sst>"""
            )
            put(
                "xl/workbook.xml",
                """<?xml version="1.0"?><workbook><sheets><sheet name="TT" sheetId="1" r:id="rId1"/><sheet name="Att" sheetId="2" r:id="rId2"/></sheets></workbook>"""
            )
            put(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0"?><Relationships><Relationship Id="rId1" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Target="worksheets/sheet2.xml"/></Relationships>"""
            )
            put(
                "xl/worksheets/sheet1.xml",
                """<?xml version="1.0"?><worksheet><sheetData>
                    <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c><c r="C1" t="s"><v>2</v></c><c r="D1" t="s"><v>3</v></c></row>
                    <row r="2"><c r="A2" t="s"><v>4</v></c><c r="B2" t="s"><v>5</v></c><c r="C2"><v>0.375</v></c><c r="D2"><v>0.4375</v></c></row>
                </sheetData></worksheet>"""
            )
            put(
                "xl/worksheets/sheet2.xml",
                """<?xml version="1.0"?><worksheet><sheetData>
                    <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>6</v></c><c r="C1" t="s"><v>7</v></c></row>
                    <row r="2"><c r="A2" t="s"><v>4</v></c><c r="B2"><v>45658</v></c><c r="C2" t="s"><v>8</v></c></row>
                </sheetData></worksheet>"""
            )
        }

        val workbook = XlsxWorkbookReader.read(baos.toByteArray())
        val parsed = SpreadsheetImportParser.parseWorkbook(workbook)
        assertEquals(1, parsed.classes.size)
        assertEquals("Operating Systems", parsed.classes[0].subjectName)
        assertEquals(2, parsed.classes[0].dayOfWeek)
        assertEquals(540, parsed.classes[0].startMinutesOfDay) // 0.375 -> 09:00
        assertEquals(630, parsed.classes[0].endMinutesOfDay)   // 0.4375 -> 10:30

        assertEquals(1, parsed.attendanceRecords.size)
        assertEquals("2025-01-01", parsed.attendanceRecords[0].occurrenceDate) // 45658 -> 2025-01-01
        assertEquals("PRESENT", parsed.attendanceRecords[0].status)
    }

    @Test
    fun parsesAttendanceSummarySheetAndCsv() {
        val summaryCsv = """
            Subject,Attended,Total,Target %
            DBMS,18,20,75
            CN,5,10,80
        """.trimIndent()

        val parsed = SpreadsheetImportParser.parseCsv(summaryCsv)
        assertEquals(2, parsed.subjects.size)
        assertEquals(75, parsed.subjects[0].attendanceTargetPercent)
        assertEquals(80, parsed.subjects[1].attendanceTargetPercent)
        assertEquals(30, parsed.attendanceRecords.size)
        val dbms = parsed.attendanceRecords.filter { it.subjectName == "DBMS" }
        assertEquals(18, dbms.count { it.status == "PRESENT" })
        assertEquals(2, dbms.count { it.status == "ABSENT" })
    }

    @Test
    fun columnIndexAndSecurityChecks() {
        assertEquals(0, XlsxWorkbookReader.columnIndexFromRef("A1"))
        assertEquals(2, XlsxWorkbookReader.columnIndexFromRef("C12"))
        assertEquals(26, XlsxWorkbookReader.columnIndexFromRef("AA5"))
        assertFalse(XlsxWorkbookReader.isXlsxHeader("Subject,Day,Start,End".toByteArray()))

        // Malicious XXE DTD payload must be rejected
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zos.write(
                """<?xml version="1.0"?><!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><worksheet>&xxe;</worksheet>"""
                    .toByteArray(Charsets.UTF_8)
            )
            zos.closeEntry()
        }
        val rejected = runCatching { XlsxWorkbookReader.read(baos.toByteArray()) }.isFailure
        assertTrue(rejected)
    }
}
