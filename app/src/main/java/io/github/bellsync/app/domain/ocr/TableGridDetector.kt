package io.github.bellsync.app.domain.ocr

import kotlin.math.max
import kotlin.math.min

data class GridBand(
    val index: Int,
    val start: Int,
    val end: Int,
    val dayOfWeek: Int? = null,
    val timeRange: ParsedTimeRange? = null
) {
    val size: Int get() = (end - start).coerceAtLeast(1)
}

data class DetectedTableGrid(
    val bounds: OcrBoundingBox,
    val daysAreColumns: Boolean,
    val columns: List<GridBand>,
    val rows: List<GridBand>,
    val headerElements: Set<OcrTextElement>
)

/**
 * Reconstructs irregular, borderless, or merged-cell timetable grids from OCR bounding boxes
 * without assuming a fixed template.
 */
object TableGridDetector {

    fun detect(elements: List<OcrTextElement>): DetectedTableGrid? {
        val boxed = elements.filter { it.boundingBox != null }
        if (boxed.size < 4) return null

        val dayHeaders = boxed.mapNotNull { el ->
            val day = TimetableOcrParser.parseDayOfWeek(el.text)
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

        if (dayHeaders.size < 2 || timeHeaders.isEmpty()) return null

        val dayXSpread = dayHeaders.maxOf { it.first.boundingBox!!.centerX } -
            dayHeaders.minOf { it.first.boundingBox!!.centerX }
        val dayYSpread = dayHeaders.maxOf { it.first.boundingBox!!.centerY } -
            dayHeaders.minOf { it.first.boundingBox!!.centerY }
        val daysAreColumns = dayXSpread >= dayYSpread

        val tableLeft = boxed.minOf { it.boundingBox!!.left }
        val tableTop = boxed.minOf { it.boundingBox!!.top }
        val tableRight = boxed.maxOf { it.boundingBox!!.right }
        val tableBottom = boxed.maxOf { it.boundingBox!!.bottom }
        val bounds = OcrBoundingBox(tableLeft, tableTop, tableRight, tableBottom)

        val dayBands = if (daysAreColumns) {
            buildBandsFromHeaders(
                items = dayHeaders.map { it.first.boundingBox!!.left to it.first.boundingBox!!.right to it.second },
                minBound = tableLeft,
                maxBound = tableRight
            ).map { (idx, start, end, day) -> GridBand(idx, start, end, dayOfWeek = day) }
        } else {
            buildBandsFromHeaders(
                items = dayHeaders.map { it.first.boundingBox!!.top to it.first.boundingBox!!.bottom to it.second },
                minBound = tableTop,
                maxBound = tableBottom
            ).map { (idx, start, end, day) -> GridBand(idx, start, end, dayOfWeek = day) }
        }

        val timeBands = if (daysAreColumns) {
            buildBandsFromHeaders(
                items = timeHeaders.map { it.first.boundingBox!!.top to it.first.boundingBox!!.bottom to it.second },
                minBound = tableTop,
                maxBound = tableBottom
            ).map { (idx, start, end, range) -> GridBand(idx, start, end, timeRange = range) }
        } else {
            buildBandsFromHeaders(
                items = timeHeaders.map { it.first.boundingBox!!.left to it.first.boundingBox!!.right to it.second },
                minBound = tableLeft,
                maxBound = tableRight
            ).map { (idx, start, end, range) -> GridBand(idx, start, end, timeRange = range) }
        }

        if (dayBands.isEmpty() || timeBands.isEmpty()) return null

        val headerElements = (dayHeaders.map { it.first } + timeHeaders.map { it.first }).toSet()
        return if (daysAreColumns) {
            DetectedTableGrid(
                bounds = bounds,
                daysAreColumns = true,
                columns = dayBands,
                rows = timeBands,
                headerElements = headerElements
            )
        } else {
            DetectedTableGrid(
                bounds = bounds,
                daysAreColumns = false,
                columns = timeBands,
                rows = dayBands,
                headerElements = headerElements
            )
        }
    }

    private data class BandTuple<T>(val index: Int, val start: Int, val end: Int, val payload: T)

    private fun <T> buildBandsFromHeaders(
        items: List<Pair<Pair<Int, Int>, T>>,
        minBound: Int,
        maxBound: Int
    ): List<BandTuple<T>> {
        val sorted = items.sortedBy { (span, _) -> (span.first + span.second) / 2 }
        if (sorted.isEmpty()) return emptyList()

        // Expand each header span halfway to its neighbors so borderless / irregular cells are covered
        return sorted.mapIndexed { idx, (span, payload) ->
            val prevMid = if (idx > 0) {
                val prev = sorted[idx - 1].first
                val prevCenter = (prev.first + prev.second) / 2
                val currCenter = (span.first + span.second) / 2
                (prevCenter + currCenter) / 2
            } else {
                min(minBound, span.first)
            }
            val nextMid = if (idx < sorted.lastIndex) {
                val next = sorted[idx + 1].first
                val currCenter = (span.first + span.second) / 2
                val nextCenter = (next.first + next.second) / 2
                (currCenter + nextCenter) / 2
            } else {
                max(maxBound, span.second)
            }
            val start = min(prevMid, span.first)
            val end = max(nextMid, span.second).coerceAtLeast(start + 1)
            BandTuple(idx, start, end, payload)
        }
    }
}
