package io.github.bellsync.app.domain.timetable

import io.github.bellsync.app.data.backup.BackupTimetableClass
import io.github.bellsync.app.domain.model.TimetableClassItem
import io.github.bellsync.app.domain.ocr.TimeParser
import io.github.bellsync.app.domain.ocr.TimetableOcrParser

data class CsvParseResult(
    val classes: List<BackupTimetableClass>,
    val skippedRows: Int
)

/**
 * Pure Kotlin CSV / Excel-exported CSV parser and exporter for sharing timetables offline.
 * Expected columns (header optional): Subject, Day, Start, End, Room (opt), Faculty (opt), Notes (opt).
 */
object TimetableCsvParser {

    private const val MAX_CSV_ROWS = 500

    fun parse(rawCsv: String, defaultOffsetMinutes: Int = -5): CsvParseResult {
        val rows = rawCsv
            .removePrefix("\uFEFF") // Strip UTF-8 BOM from Excel exports
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .take(MAX_CSV_ROWS + 1)
            .map { splitCsvLine(it) }
            .toList()
        return parseRows(rows, defaultOffsetMinutes)
    }

    fun parseRows(rows: List<List<String>>, defaultOffsetMinutes: Int = -5): CsvParseResult {
        val nonEmpty = rows.filter { row -> row.any { it.isNotBlank() } }.take(MAX_CSV_ROWS + 1)
        if (nonEmpty.isEmpty()) return CsvParseResult(emptyList(), 0)

        val firstCols = nonEmpty.first().map { it.lowercase().trim() }
        val hasHeader = firstCols.any { it.contains("subject") || it.contains("course") } &&
            firstCols.any { it.contains("day") }

        val dataRows = if (hasHeader) nonEmpty.drop(1) else nonEmpty

        val subjectIdx = if (hasHeader) {
            firstCols.indexOfFirst { it.contains("subject") || it.contains("course") }.takeIf { it >= 0 } ?: 0
        } else 0
        val dayIdx = if (hasHeader) {
            firstCols.indexOfFirst { it.contains("day") }.takeIf { it >= 0 } ?: 1
        } else 1
        val startIdx = if (hasHeader) {
            firstCols.indexOfFirst { it.contains("start") }.takeIf { it >= 0 } ?: 2
        } else 2
        val endIdx = if (hasHeader) {
            firstCols.indexOfFirst { it.contains("end") }.takeIf { it >= 0 } ?: 3
        } else 3
        val roomIdx = if (hasHeader) {
            firstCols.indexOfFirst { it.contains("room") || it.contains("hall") || it.contains("lab") }
        } else 4
        val facultyIdx = if (hasHeader) {
            firstCols.indexOfFirst { it.contains("faculty") || it.contains("teacher") || it.contains("prof") }
        } else 5
        val notesIdx = if (hasHeader) {
            firstCols.indexOfFirst { it.contains("note") }
        } else 6
        val offsetIdx = if (hasHeader) {
            firstCols.indexOfFirst { it.contains("offset") || it.contains("reminder") }
        } else -1

        val parsed = mutableListOf<BackupTimetableClass>()
        var skipped = 0

        for (cols in dataRows) {
            val subject = cols.getOrNull(subjectIdx)?.trim().orEmpty()
            val dayRaw = cols.getOrNull(dayIdx)?.trim().orEmpty()
            val startRaw = cols.getOrNull(startIdx)?.trim().orEmpty()
            val endRaw = cols.getOrNull(endIdx)?.trim().orEmpty()

            val day = dayRaw.toIntOrNull()?.takeIf { it in 1..7 }
                ?: TimetableOcrParser.parseDayOfWeek(dayRaw)
            val startNormalized = io.github.bellsync.app.data.backup.XlsxWorkbookReader.excelSerialToTime(startRaw) ?: startRaw
            val endNormalized = io.github.bellsync.app.data.backup.XlsxWorkbookReader.excelSerialToTime(endRaw) ?: endRaw
            val startMin = TimeParser.parseSingleTime(startNormalized)
            val endMin = TimeParser.parseSingleTime(endNormalized)

            if (subject.isBlank() ||
                subject.equals("FREE", ignoreCase = true) ||
                day == null || startMin == null || endMin == null || startMin >= endMin
            ) {
                skipped++
                continue
            }

            val room = if (roomIdx >= 0) cols.getOrNull(roomIdx)?.trim()?.takeIf { it.isNotBlank() } else null
            val faculty = if (facultyIdx >= 0) cols.getOrNull(facultyIdx)?.trim()?.takeIf { it.isNotBlank() } else null
            val notes = if (notesIdx >= 0) cols.getOrNull(notesIdx)?.trim()?.takeIf { it.isNotBlank() } else null
            val offset = if (offsetIdx >= 0) {
                cols.getOrNull(offsetIdx)?.trim()?.toIntOrNull()?.coerceIn(-60, 60) ?: defaultOffsetMinutes
            } else {
                defaultOffsetMinutes
            }

            parsed += BackupTimetableClass(
                subjectName = subject,
                dayOfWeek = day,
                startMinutesOfDay = startMin,
                endMinutesOfDay = endMin,
                roomOverride = room,
                facultyOverride = faculty,
                reminderOffsetMinutes = offset,
                enabled = true,
                notes = notes
            )
        }

        return CsvParseResult(classes = parsed, skippedRows = skipped)
    }

    fun export(classes: List<TimetableClassItem>): String {
        val sb = StringBuilder()
        sb.appendLine("Subject,Day,Start,End,Room,Faculty,Notes")
        for (c in classes.sortedWith(compareBy({ it.dayOfWeek }, { it.startMinutesOfDay }, { it.subjectName }))) {
            sb.appendLine(
                listOf(
                    escapeCsv(c.subjectName),
                    escapeCsv(TimeFormatters.dayShortName(c.dayOfWeek)),
                    escapeCsv(format24h(c.startMinutesOfDay)),
                    escapeCsv(format24h(c.endMinutesOfDay)),
                    escapeCsv(c.room.orEmpty()),
                    escapeCsv(c.faculty.orEmpty()),
                    escapeCsv(c.notes.orEmpty())
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private fun format24h(minutesOfDay: Int): String {
        val clamped = minutesOfDay.coerceIn(0, 23 * 60 + 59)
        return "%02d:%02d".format(clamped / 60, clamped % 60)
    }

    private fun escapeCsv(value: String): String {
        // Prevent CSV / Excel formula injection by prefixing formula-trigger characters.
        val neutralized = if (
            value.isNotEmpty() &&
            (value[0] == '=' || value[0] == '+' || value[0] == '-' || value[0] == '@' || value[0] == '\t' || value[0] == '\r')
        ) {
            "'$value"
        } else {
            value
        }
        return if (neutralized.contains(',') || neutralized.contains('"') || neutralized.contains('\n')) {
            "\"${neutralized.replace("\"", "\"\"")}\""
        } else {
            neutralized
        }
    }

    internal fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> {
                    result += current.toString()
                    current.clear()
                }
                else -> current.append(c)
            }
            i++
        }
        result += current.toString()
        return result
    }
}
