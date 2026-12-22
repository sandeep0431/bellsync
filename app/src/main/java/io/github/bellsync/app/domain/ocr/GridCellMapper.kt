package io.github.bellsync.app.domain.ocr

import kotlin.math.max
import kotlin.math.min

data class MappedGridCell(
    val dayOfWeek: Int,
    val startMinutesOfDay: Int,
    val endMinutesOfDay: Int,
    val rawLines: List<String>,
    val isMergedSpan: Boolean,
    val lowConfidence: Boolean,
    val warningReason: String?
)

/**
 * Assigns OCR bounding boxes to reconstructed table cells using 1D/2D overlap,
 * multi-line grouping within cells, and merged-cell span detection.
 */
object GridCellMapper {

    fun mapElementsToCells(
        elements: List<OcrTextElement>,
        grid: DetectedTableGrid
    ): Pair<List<MappedGridCell>, List<String>> {
        val dayBands = if (grid.daysAreColumns) grid.columns else grid.rows
        val timeBands = if (grid.daysAreColumns) grid.rows else grid.columns

        val candidates = elements.filter {
            it !in grid.headerElements && it.boundingBox != null && it.text.isNotBlank()
        }

        val unmapped = mutableListOf<String>()

        data class CellKey(val day: Int, val startIdx: Int, val endIdx: Int)
        data class CellEntry(
            val text: String,
            val top: Int,
            val left: Int,
            val lowConfidence: Boolean,
            val reason: String?
        )

        val grouped = linkedMapOf<CellKey, MutableList<CellEntry>>()

        for (el in candidates) {
            val box = el.boundingBox!!
            val elDaySpanStart = if (grid.daysAreColumns) box.left else box.top
            val elDaySpanEnd = if (grid.daysAreColumns) box.right else box.bottom
            val elTimeSpanStart = if (grid.daysAreColumns) box.top else box.left
            val elTimeSpanEnd = if (grid.daysAreColumns) box.bottom else box.right

            val matchedDay = bestOverlappingBand(elDaySpanStart, elDaySpanEnd, dayBands)
            val matchedTimeBands = overlappingBands(elTimeSpanStart, elTimeSpanEnd, timeBands)

            if (matchedDay == null || matchedTimeBands.isEmpty()) {
                unmapped += el.text.trim()
                continue
            }

            val dayBand = matchedDay.first
            val dayOverlapRatio = matchedDay.second
            val lowConfidence = dayOverlapRatio < 0.35f || matchedTimeBands.any { it.second < 0.25f }
            val startIdx = matchedTimeBands.minOf { it.first.index }
            val endIdx = matchedTimeBands.maxOf { it.first.index }
            val isMerged = endIdx > startIdx

            val reason = when {
                isMerged -> "Merged across ${endIdx - startIdx + 1} periods; verify duration"
                lowConfidence -> "Partial cell overlap; verify day/time"
                else -> null
            }

            val key = CellKey(dayBand.dayOfWeek ?: continue, startIdx, endIdx)
            grouped.getOrPut(key) { mutableListOf() }.add(
                CellEntry(
                    text = el.text.trim(),
                    top = box.top,
                    left = box.left,
                    lowConfidence = lowConfidence,
                    reason = reason
                )
            )
        }

        val cells = grouped.mapNotNull { (key, entries) ->
            val sortedEntries = entries.sortedWith(compareBy({ it.top }, { it.left }))
            val startRange = timeBands.firstOrNull { it.index == key.startIdx }?.timeRange ?: return@mapNotNull null
            val endRange = timeBands.firstOrNull { it.index == key.endIdx }?.timeRange ?: return@mapNotNull null
            val mergedSpan = key.endIdx > key.startIdx
            val lowConf = sortedEntries.any { it.lowConfidence }
            val reason = sortedEntries.firstNotNullOfOrNull { it.reason }

            MappedGridCell(
                dayOfWeek = key.day,
                startMinutesOfDay = startRange.startMinutesOfDay,
                endMinutesOfDay = endRange.endMinutesOfDay,
                rawLines = sortedEntries.map { it.text },
                isMergedSpan = mergedSpan,
                lowConfidence = lowConf,
                warningReason = reason
            )
        }

        return cells to unmapped
    }

    private fun bestOverlappingBand(
        elStart: Int,
        elEnd: Int,
        bands: List<GridBand>
    ): Pair<GridBand, Float>? {
        val elLen = (elEnd - elStart).coerceAtLeast(1)
        var best: GridBand? = null
        var bestScore = 0f
        for (band in bands) {
            val overlap = overlapLength(elStart, elEnd, band.start, band.end)
            val ratio = overlap.toFloat() / elLen
            if (ratio > bestScore) {
                bestScore = ratio
                best = band
            }
        }
        return if (best != null && bestScore > 0f) best to bestScore else null
    }

    private fun overlappingBands(
        elStart: Int,
        elEnd: Int,
        bands: List<GridBand>
    ): List<Pair<GridBand, Float>> {
        val elLen = (elEnd - elStart).coerceAtLeast(1)
        val result = mutableListOf<Pair<GridBand, Float>>()
        for (band in bands) {
            val overlap = overlapLength(elStart, elEnd, band.start, band.end)
            if (overlap <= 0) continue
            val elRatio = overlap.toFloat() / elLen
            val bandRatio = overlap.toFloat() / band.size
            // Include band if element covers >=28% of itself OR >=35% of the band (merged cell)
            if (elRatio >= 0.28f || bandRatio >= 0.35f) {
                result += band to max(elRatio, bandRatio)
            }
        }
        if (result.isEmpty()) {
            bestOverlappingBand(elStart, elEnd, bands)?.let { result += it }
        }
        return result
    }

    private fun overlapLength(aStart: Int, aEnd: Int, bStart: Int, bEnd: Int): Int =
        (min(aEnd, bEnd) - max(aStart, bStart)).coerceAtLeast(0)
}
