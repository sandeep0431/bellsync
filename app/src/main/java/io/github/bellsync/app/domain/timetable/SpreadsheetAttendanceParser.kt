package io.github.bellsync.app.domain.timetable

import io.github.bellsync.app.data.backup.BackupAttendanceRecord
import io.github.bellsync.app.data.backup.BackupSubject
import io.github.bellsync.app.data.backup.BackupTimetableClass
import io.github.bellsync.app.data.backup.XlsxSheet
import io.github.bellsync.app.data.backup.XlsxWorkbook
import io.github.bellsync.app.data.backup.XlsxWorkbookReader
import io.github.bellsync.app.data.local.entity.AttendanceStatus
import io.github.bellsync.app.domain.attendance.AttendanceCalculator
import io.github.bellsync.app.domain.model.AttendanceRecordItem
import io.github.bellsync.app.domain.model.TimetableClassItem
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SpreadsheetImportData(
    val subjects: List<BackupSubject> = emptyList(),
    val classes: List<BackupTimetableClass> = emptyList(),
    val attendanceRecords: List<BackupAttendanceRecord> = emptyList(),
    val skippedRows: Int = 0
)

/**
 * Parses timetable and attendance sheets from either Excel `.xlsx` workbooks or CSV rows.
 *
 * Supported sheet layouts (auto-detected from header names):
 * 1. **Timetable sheet**: `Subject, Day, Start, End, Room (opt), Faculty (opt), Notes (opt), Reminder Offset (opt)`
 * 2. **Attendance log sheet**: `Subject, Date, Time (opt), Status (Present/Absent/Cancelled/Pending)`
 * 3. **Attendance summary sheet**: `Subject, Attended (or Present), Total (or Held / Conducted), Target % (opt)`
 */
object SpreadsheetImportParser {

    private const val MAX_ATTENDANCE_ROWS = 1000
    private val DATE_FORMATTERS = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("d/M/uuuu", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d-M-uuuu", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("M/d/uuuu", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd MMM uuuu", Locale.ENGLISH)
    )

    fun parseWorkbook(
        workbook: XlsxWorkbook,
        defaultOffsetMinutes: Int = -5
    ): SpreadsheetImportData {
        val subjects = mutableListOf<BackupSubject>()
        val classes = mutableListOf<BackupTimetableClass>()
        val detailedRecords = mutableListOf<BackupAttendanceRecord>()
        val summarySubjects = mutableListOf<BackupSubject>()
        val summaryRecords = mutableListOf<BackupAttendanceRecord>()
        var skipped = 0

        for (sheet in workbook.sheets) {
            val isSummary = isSummarySheet(sheet.rows)
            val part = parseRows(sheet.rows, defaultOffsetMinutes)
            subjects += if (isSummary) emptyList() else part.subjects
            classes += part.classes
            if (isSummary) {
                summarySubjects += part.subjects
                summaryRecords += part.attendanceRecords
            } else {
                detailedRecords += part.attendanceRecords
            }
            skipped += part.skippedRows
        }

        // Prefer exact attendance log rows over derived summary rows so re-importing
        // a ClassPing-exported workbook never double-counts records.
        val useDetailed = detailedRecords.isNotEmpty()
        return SpreadsheetImportData(
            subjects = if (useDetailed) subjects else subjects + summarySubjects,
            classes = classes,
            attendanceRecords = (if (useDetailed) detailedRecords else summaryRecords).take(MAX_ATTENDANCE_ROWS),
            skippedRows = skipped
        )
    }

    private fun isSummarySheet(rows: List<List<String>>): Boolean {
        val nonEmpty = rows.firstOrNull { row -> row.any { it.isNotBlank() } } ?: return false
        val header = nonEmpty.map { it.trim().lowercase(Locale.ENGLISH) }
        val hasSubject = header.any { it.contains("subject") || it.contains("course") }
        val hasStatus = header.any { it.contains("status") || it == "attendance" || it.contains("result") }
        val hasAttended = header.any { it.contains("attended") || it == "present" || it.contains("classes attended") }
        val hasTotal = header.any {
            it.contains("total") || it.contains("held") || it.contains("conducted") || it == "classes"
        }
        return hasSubject && hasAttended && hasTotal && !hasStatus
    }

    fun parseCsv(rawCsv: String, defaultOffsetMinutes: Int = -5): SpreadsheetImportData {
        val rows = rawCsv
            .removePrefix("\uFEFF")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .take(505)
            .map { TimetableCsvParser.splitCsvLine(it) }
            .toList()
        return parseRows(rows, defaultOffsetMinutes)
    }

    fun parseRows(rows: List<List<String>>, defaultOffsetMinutes: Int = -5): SpreadsheetImportData {
        val nonEmpty = rows.filter { row -> row.any { it.isNotBlank() } }
        if (nonEmpty.isEmpty()) return SpreadsheetImportData()

        val header = nonEmpty.first().map { it.trim().lowercase(Locale.ENGLISH) }
        val hasSubject = header.any { it.contains("subject") || it.contains("course") }
        val hasDay = header.any { it.contains("day") }
        val hasStartOrEnd = header.any { it.contains("start") || it.contains("end") }
        val hasStatus = header.any { it.contains("status") || it == "attendance" || it.contains("result") }
        val hasDate = header.any { it.contains("date") }
        val hasAttended = header.any { it.contains("attended") || it == "present" || it.contains("classes attended") }
        val hasTotal = header.any {
            it.contains("total") || it.contains("held") || it.contains("conducted") || it == "classes"
        }

        return when {
            hasSubject && hasAttended && hasTotal && !hasStatus -> parseAttendanceSummaryRows(nonEmpty, header)
            hasSubject && (hasStatus || (hasDate && !hasDay && !hasStartOrEnd)) -> parseAttendanceLogRows(nonEmpty, header)
            hasSubject && (hasDay || hasStartOrEnd) -> {
                val res = TimetableCsvParser.parseRows(nonEmpty, defaultOffsetMinutes)
                SpreadsheetImportData(classes = res.classes, skippedRows = res.skippedRows)
            }
            // Headerless fallback: try timetable first, then attendance log
            else -> {
                val tt = TimetableCsvParser.parseRows(nonEmpty, defaultOffsetMinutes)
                if (tt.classes.isNotEmpty()) {
                    SpreadsheetImportData(classes = tt.classes, skippedRows = tt.skippedRows)
                } else {
                    parseAttendanceLogRows(nonEmpty, emptyList())
                }
            }
        }
    }

    private fun parseAttendanceLogRows(
        rows: List<List<String>>,
        header: List<String>
    ): SpreadsheetImportData {
        val hasHeader = header.isNotEmpty()
        val dataRows = if (hasHeader) rows.drop(1) else rows

        val subjectIdx = if (hasHeader) header.indexOfFirst { it.contains("subject") || it.contains("course") }.takeIf { it >= 0 } ?: 0 else 0
        val dateIdx = if (hasHeader) header.indexOfFirst { it.contains("date") }.takeIf { it >= 0 } ?: 1 else 1
        val timeIdx = if (hasHeader) header.indexOfFirst { it.contains("time") || it.contains("slot") } else -1
        val statusIdx = if (hasHeader) {
            header.indexOfFirst { it.contains("status") || it == "attendance" || it.contains("result") }.takeIf { it >= 0 } ?: 2
        } else 2

        val parsed = mutableListOf<BackupAttendanceRecord>()
        var skipped = 0

        for (row in dataRows.take(MAX_ATTENDANCE_ROWS)) {
            val subject = row.getOrNull(subjectIdx)?.trim()?.take(120).orEmpty()
            val rawDate = row.getOrNull(dateIdx)?.trim().orEmpty()
            val rawStatus = row.getOrNull(statusIdx)?.trim().orEmpty()
            val rawTime = if (timeIdx >= 0) row.getOrNull(timeIdx)?.trim().orEmpty() else ""

            val normalizedDate = normalizeDate(rawDate)
            val status = parseStatus(rawStatus)

            if (subject.isBlank() || normalizedDate == null || status == null) {
                skipped++
                continue
            }

            parsed += BackupAttendanceRecord(
                subjectName = subject,
                timeRangeSnapshot = rawTime.take(60).ifBlank { "Imported" },
                occurrenceDate = normalizedDate,
                status = status.name,
                respondedAtEpochMillis = null,
                manuallyEdited = true
            )
        }

        return SpreadsheetImportData(attendanceRecords = parsed, skippedRows = skipped)
    }

    private fun parseAttendanceSummaryRows(
        rows: List<List<String>>,
        header: List<String>
    ): SpreadsheetImportData {
        val subjectIdx = header.indexOfFirst { it.contains("subject") || it.contains("course") }.takeIf { it >= 0 } ?: 0
        val attendedIdx = header.indexOfFirst { it.contains("attended") || it == "present" }.takeIf { it >= 0 } ?: 1
        val totalIdx = header.indexOfFirst {
            it.contains("total") || it.contains("held") || it.contains("conducted") || it == "classes"
        }.takeIf { it >= 0 } ?: 2
        val targetIdx = header.indexOfFirst { it.contains("target") || it.contains("required") }

        val subjects = mutableListOf<BackupSubject>()
        val records = mutableListOf<BackupAttendanceRecord>()
        var skipped = 0
        val anchorDate = LocalDate.now()

        for (row in rows.drop(1)) {
            val subject = row.getOrNull(subjectIdx)?.trim()?.take(120).orEmpty()
            val attended = parseWholeNumber(row.getOrNull(attendedIdx))
            val total = parseWholeNumber(row.getOrNull(totalIdx))
            val target = if (targetIdx >= 0) {
                parseWholeNumber(row.getOrNull(targetIdx)?.replace("%", ""))?.coerceIn(1, 100)
            } else null

            if (subject.isBlank() || attended == null || total == null || attended < 0 || total < 0 || attended > total) {
                skipped++
                continue
            }

            subjects += BackupSubject(
                name = subject,
                attendanceTargetPercent = target
            )

            // Expand summary totals into deterministic dated records capped for safety
            val remainingBudget = MAX_ATTENDANCE_ROWS - records.size
            if (remainingBudget <= 0) {
                skipped++
                continue
            }
            val safeTotal = minOf(total, remainingBudget)
            val safeAttended = minOf(attended, safeTotal)

            for (i in 0 until safeTotal) {
                val status = if (i < safeAttended) AttendanceStatus.PRESENT else AttendanceStatus.ABSENT
                val date = anchorDate.minusDays((i % 365).toLong()).toString()
                records += BackupAttendanceRecord(
                    subjectName = subject,
                    timeRangeSnapshot = "Excel summary #${i + 1}",
                    occurrenceDate = date,
                    status = status.name,
                    respondedAtEpochMillis = null,
                    manuallyEdited = true
                )
            }
        }

        return SpreadsheetImportData(
            subjects = subjects,
            attendanceRecords = records,
            skippedRows = skipped
        )
    }

    fun buildExportSheets(
        classes: List<TimetableClassItem>,
        attendanceRecords: List<AttendanceRecordItem>,
        defaultTargetPercent: Int
    ): List<XlsxSheet> {
        val timetableRows = buildList<List<String>> {
            add(listOf("Subject", "Day", "Start", "End", "Room", "Faculty", "Notes"))
            classes.sortedWith(compareBy({ it.dayOfWeek }, { it.startMinutesOfDay }, { it.subjectName }))
                .forEach { c ->
                    add(
                        listOf(
                            c.subjectName,
                            TimeFormatters.dayShortName(c.dayOfWeek),
                            "%02d:%02d".format(c.startMinutesOfDay / 60, c.startMinutesOfDay % 60),
                            "%02d:%02d".format(c.endMinutesOfDay / 60, c.endMinutesOfDay % 60),
                            c.room.orEmpty(),
                            c.faculty.orEmpty(),
                            c.notes.orEmpty()
                        )
                    )
                }
        }

        val attendanceLogRows = buildList<List<String>> {
            add(listOf("Subject", "Date", "Time", "Status"))
            attendanceRecords
                .sortedWith(compareByDescending<AttendanceRecordItem> { it.occurrenceDate }.thenBy { it.subjectName })
                .forEach { rec ->
                    add(
                        listOf(
                            rec.subjectName,
                            rec.occurrenceDate,
                            rec.timeRange,
                            rec.status.name.lowercase().replaceFirstChar { it.uppercase() }
                        )
                    )
                }
        }

        val summaryRows = buildList<List<String>> {
            add(listOf("Subject", "Attended", "Total", "Percentage", "Target %"))
            val bySubject = attendanceRecords.groupBy { it.subjectName }
            bySubject.keys.sorted().forEach { subjectName ->
                val list = bySubject[subjectName].orEmpty()
                val counts = AttendanceCalculator.calculateCounts(list)
                val pct = counts.percentage?.let { String.format(Locale.ENGLISH, "%.1f%%", it) } ?: "-"
                add(
                    listOf(
                        subjectName,
                        counts.present.toString(),
                        counts.conducted.toString(),
                        pct,
                        defaultTargetPercent.toString()
                    )
                )
            }
        }

        return listOf(
            XlsxSheet(name = "Timetable", rows = timetableRows),
            XlsxSheet(name = "Attendance", rows = attendanceLogRows),
            XlsxSheet(name = "Attendance Summary", rows = summaryRows)
        )
    }

    fun buildSampleTemplateSheets(): List<XlsxSheet> = listOf(
        XlsxSheet(
            name = "Timetable",
            rows = listOf(
                listOf("Subject", "Day", "Start", "End", "Room", "Faculty", "Notes"),
                listOf("DBMS", "Mon", "09:00", "10:00", "C-201", "Dr. Rao", "Example row - replace with your classes")
            )
        ),
        XlsxSheet(
            name = "Attendance",
            rows = listOf(
                listOf("Subject", "Date", "Time", "Status"),
                listOf("DBMS", LocalDate.now().toString(), "09:00 - 10:00", "Present")
            )
        ),
        XlsxSheet(
            name = "Attendance Summary",
            rows = listOf(
                listOf("Subject", "Attended", "Total", "Target %"),
                listOf("DBMS", "18", "20", "75")
            )
        )
    )

    internal fun parseStatus(raw: String): AttendanceStatus? {
        return when (raw.trim().lowercase(Locale.ENGLISH)) {
            "present", "p", "yes", "y", "attended", "1" -> AttendanceStatus.PRESENT
            "absent", "a", "no", "n", "missed", "0" -> AttendanceStatus.ABSENT
            "cancelled", "canceled", "c", "holiday", "off" -> AttendanceStatus.CANCELLED
            "pending", "unmarked" -> AttendanceStatus.PENDING
            else -> null
        }
    }

    internal fun normalizeDate(raw: String): String? {
        val fromSerial = XlsxWorkbookReader.excelSerialToDate(raw) ?: raw
        val cleaned = fromSerial.trim()
        if (cleaned.isBlank()) return null
        for (fmt in DATE_FORMATTERS) {
            val parsed = runCatching { LocalDate.parse(cleaned, fmt) }.getOrNull()
            if (parsed != null) return parsed.toString()
        }
        return null
    }

    private fun parseWholeNumber(raw: String?): Int? {
        val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return trimmed.toIntOrNull() ?: trimmed.toDoubleOrNull()?.toInt()
    }
}
