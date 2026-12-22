package io.github.bellsync.app.domain.ocr

import kotlin.math.abs

data class OcrBoundingBox(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val width: Int get() = (right - left).coerceAtLeast(1)
    val height: Int get() = (bottom - top).coerceAtLeast(1)
}

data class OcrTextElement(
    val text: String,
    val boundingBox: OcrBoundingBox?
)

data class ParsedOcrClassDraft(
    val tempId: String,
    val subjectName: String,
    val dayOfWeek: Int,
    val startMinutesOfDay: Int,
    val endMinutesOfDay: Int,
    val room: String? = null,
    val faculty: String? = null,
    val needsReview: Boolean = false,
    val reviewReason: String? = null,
    val isMergedPeriod: Boolean = false,
    val isConflict: Boolean = false,
    val suggestedSubject: String? = null
)

data class OcrParseResult(
    val drafts: List<ParsedOcrClassDraft>,
    val unparsedLines: List<String>
)

/**
 * Hybrid, deterministic, on-device parser that combines:
 * 1) Reconstructed table grid + overlap cell mapping ([TableGridDetector] + [GridCellMapper]),
 * 2) Legacy center-based grid parser ([tryParseGrid]),
 * 3) Line-by-line fallback parser ([parseLineByLine]),
 * reconciled via [OcrResultReconciler] and normalized via [SubjectCorrectionEngine].
 */
object TimetableOcrParser {

    private val dayTokenMap: Map<String, Int> = mapOf(
        "mon" to 1, "monday" to 1,
        "tue" to 2, "tues" to 2, "tuesday" to 2,
        "wed" to 3, "wednesday" to 3,
        "thu" to 4, "thur" to 4, "thurs" to 4, "thursday" to 4,
        "fri" to 5, "friday" to 5,
        "sat" to 6, "saturday" to 6,
        "sun" to 7, "sunday" to 7
    )

    private val roomPattern = Regex("""(?i)\b(?:room|rm|hall|lab)\s*[:#-]?\s*([A-Z0-9-]+)\b""")
    private val timeRangeStripPattern = Regex(
        """(?i)\b\d{1,2}[:.]\d{2}\s*(?:am|pm)?\s*(?:-|–|—|to)\s*\d{1,2}[:.]\d{2}\s*(?:am|pm)?\b"""
    )

    fun parseDayOfWeek(text: String): Int? {
        val tokens = text.lowercase()
            .replace(Regex("[^a-z\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        for (token in tokens) {
            dayTokenMap[token]?.let { return it }
        }
        return null
    }

    fun parse(
        elements: List<OcrTextElement>,
        knownSubjects: List<String> = emptyList()
    ): OcrParseResult {
        if (elements.isEmpty()) return OcrParseResult(emptyList(), emptyList())

        val hasBoxes = elements.count { it.boundingBox != null } >= (elements.size / 2).coerceAtLeast(1)

        if (hasBoxes) {
            val tableGrid = TableGridDetector.detect(elements)
            val legacyGridResult = tryParseGrid(elements, knownSubjects)

            if (tableGrid != null) {
                val (mappedCells, unmapped) = GridCellMapper.mapElementsToCells(elements, tableGrid)
                val tableDrafts = mutableListOf<ParsedOcrClassDraft>()
                val unparsed = mutableListOf<String>()
                var counter = 1

                for (cell in mappedCells) {
                    val combinedRaw = cell.rawLines.joinToString(" ").trim()
                    val room = extractRoom(combinedRaw)
                    val rawSubject = cleanSubjectText(combinedRaw, room)
                    if (rawSubject.length < 2) {
                        unparsed += combinedRaw
                        continue
                    }

                    val correction = SubjectCorrectionEngine.normalizeAndCorrect(rawSubject, knownSubjects)
                    val needsRev = cell.lowConfidence || cell.isMergedSpan || correction.isUncertain
                    val reason = listOfNotNull(cell.warningReason, correction.warning)
                        .distinct()
                        .joinToString(" • ")
                        .takeIf { it.isNotBlank() }

                    tableDrafts += ParsedOcrClassDraft(
                        tempId = "ocr_${counter++}",
                        subjectName = correction.correctedName,
                        dayOfWeek = cell.dayOfWeek,
                        startMinutesOfDay = cell.startMinutesOfDay,
                        endMinutesOfDay = cell.endMinutesOfDay,
                        room = room,
                        needsReview = needsRev,
                        reviewReason = reason,
                        isMergedPeriod = cell.isMergedSpan,
                        suggestedSubject = correction.suggestedMatch
                    )
                }

                if (tableDrafts.isNotEmpty() || legacyGridResult.drafts.isNotEmpty()) {
                    val reconciled = OcrResultReconciler.reconcile(tableDrafts, legacyGridResult.drafts)
                    val allUnparsed = (unparsed + unmapped).distinct()
                    return OcrParseResult(drafts = reconciled, unparsedLines = allUnparsed)
                }
            } else if (legacyGridResult.drafts.isNotEmpty()) {
                return legacyGridResult
            }
        }

        return parseLineByLine(elements, knownSubjects)
    }

    private fun parseLineByLine(
        elements: List<OcrTextElement>,
        knownSubjects: List<String>
    ): OcrParseResult {
        val drafts = mutableListOf<ParsedOcrClassDraft>()
        val unparsed = mutableListOf<String>()
        var currentDay = 1
        var hasSeenDay = false
        var counter = 1

        for (element in elements) {
            val line = element.text.trim()
            if (line.isBlank()) continue

            val detectedDay = parseDayOfWeek(line)
            if (detectedDay != null) {
                currentDay = detectedDay
                hasSeenDay = true
            }

            val timeRange = TimeParser.parseTimeRange(line)
            if (timeRange != null) {
                val room = extractRoom(line)
                val rawSubject = cleanSubjectText(line, room)
                val correction = SubjectCorrectionEngine.normalizeAndCorrect(rawSubject, knownSubjects)
                val uncertain = !hasSeenDay || rawSubject.length < 2 || correction.isUncertain
                val reason = when {
                    rawSubject.length < 2 -> "Check subject name"
                    !hasSeenDay -> "Day assumed (Mon); check day"
                    else -> correction.warning
                }
                drafts += ParsedOcrClassDraft(
                    tempId = "ocr_${counter++}",
                    subjectName = correction.correctedName,
                    dayOfWeek = currentDay,
                    startMinutesOfDay = timeRange.startMinutesOfDay,
                    endMinutesOfDay = timeRange.endMinutesOfDay,
                    room = room,
                    needsReview = uncertain,
                    reviewReason = reason,
                    suggestedSubject = correction.suggestedMatch
                )
            } else if (detectedDay == null && line.length > 2) {
                unparsed += line
            }
        }

        return OcrParseResult(drafts = drafts, unparsedLines = unparsed)
    }

    private fun tryParseGrid(
        elements: List<OcrTextElement>,
        knownSubjects: List<String>
    ): OcrParseResult {
        val boxed = elements.filter { it.boundingBox != null }
        val dayHeaders = boxed.mapNotNull { el ->
            val day = parseDayOfWeek(el.text)
            if (day != null && TimeParser.parseTimeRange(el.text) == null) {
                el to day
            } else {
                null
            }
        }
        val timeHeaders = boxed.mapNotNull { el ->
            val range = TimeParser.parseTimeRange(el.text)
            if (range != null) el to range else null
        }

        if (dayHeaders.size < 2 || timeHeaders.isEmpty()) {
            return OcrParseResult(emptyList(), emptyList())
        }

        val dayXSpread = dayHeaders.maxOf { it.first.boundingBox!!.centerX } -
            dayHeaders.minOf { it.first.boundingBox!!.centerX }
        val dayYSpread = dayHeaders.maxOf { it.first.boundingBox!!.centerY } -
            dayHeaders.minOf { it.first.boundingBox!!.centerY }
        val daysAreColumns = dayXSpread >= dayYSpread

        val usedElements = (dayHeaders.map { it.first } + timeHeaders.map { it.first }).toSet()
        val cellCandidates = boxed.filter { it !in usedElements && it.text.isNotBlank() }

        val drafts = mutableListOf<ParsedOcrClassDraft>()
        val unparsed = mutableListOf<String>()
        var counter = 1

        for (cell in cellCandidates) {
            val box = cell.boundingBox!!
            val matchedDay = if (daysAreColumns) {
                dayHeaders.minByOrNull { abs(it.first.boundingBox!!.centerX - box.centerX) }
            } else {
                dayHeaders.minByOrNull { abs(it.first.boundingBox!!.centerY - box.centerY) }
            }

            val matchedTime = if (daysAreColumns) {
                timeHeaders.minByOrNull { abs(it.first.boundingBox!!.centerY - box.centerY) }
            } else {
                timeHeaders.minByOrNull { abs(it.first.boundingBox!!.centerX - box.centerX) }
            }

            if (matchedDay == null || matchedTime == null) {
                unparsed += cell.text.trim()
                continue
            }

            val dayDist = if (daysAreColumns) {
                abs(matchedDay.first.boundingBox!!.centerX - box.centerX)
            } else {
                abs(matchedDay.first.boundingBox!!.centerY - box.centerY)
            }
            val timeDist = if (daysAreColumns) {
                abs(matchedTime.first.boundingBox!!.centerY - box.centerY)
            } else {
                abs(matchedTime.first.boundingBox!!.centerX - box.centerX)
            }

            val maxDayTolerance = matchedDay.first.boundingBox!!.let {
                if (daysAreColumns) it.width * 2.5f else it.height * 2.5f
            }
            val maxTimeTolerance = matchedTime.first.boundingBox!!.let {
                if (daysAreColumns) it.height * 2.5f else it.width * 2.5f
            }

            val uncertain = dayDist > maxDayTolerance || timeDist > maxTimeTolerance
            val rawText = cell.text.trim()
            val room = extractRoom(rawText)
            val rawSubject = cleanSubjectText(rawText, room)

            if (rawSubject.length < 2) {
                unparsed += rawText
                continue
            }

            val correction = SubjectCorrectionEngine.normalizeAndCorrect(rawSubject, knownSubjects)
            val needsRev = uncertain || correction.isUncertain
            val reason = listOfNotNull(
                if (uncertain) "Cell alignment uncertain; check day/time" else null,
                correction.warning
            ).joinToString(" • ").takeIf { it.isNotBlank() }

            drafts += ParsedOcrClassDraft(
                tempId = "legacy_${counter++}",
                subjectName = correction.correctedName,
                dayOfWeek = matchedDay.second,
                startMinutesOfDay = matchedTime.second.startMinutesOfDay,
                endMinutesOfDay = matchedTime.second.endMinutesOfDay,
                room = room,
                needsReview = needsRev,
                reviewReason = reason,
                suggestedSubject = correction.suggestedMatch
            )
        }

        return OcrParseResult(drafts = drafts, unparsedLines = unparsed)
    }

    private fun extractRoom(text: String): String? =
        roomPattern.find(text)?.groupValues?.getOrNull(1)?.trim()

    private fun cleanSubjectText(text: String, extractedRoom: String?): String {
        var cleaned = text
        for ((token, _) in dayTokenMap) {
            cleaned = cleaned.replace(Regex("(?i)\\b$token\\b"), " ")
        }
        cleaned = timeRangeStripPattern.replace(cleaned, " ")
        if (extractedRoom != null) {
            cleaned = roomPattern.replace(cleaned, " ")
        }
        return cleaned
            .replace(Regex("""[|•·]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', ':', ',', ';')
    }
}
