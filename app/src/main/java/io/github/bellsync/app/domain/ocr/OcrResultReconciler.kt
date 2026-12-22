package io.github.bellsync.app.domain.ocr

/**
 * Merges candidate drafts from multiple parsing strategies (reconstructed table,
 * legacy grid, and line-by-line fallback), deduplicating identical entries and
 * explicitly flagging conflicting entries without silently discarding them.
 */
object OcrResultReconciler {

    fun reconcile(
        primaryDrafts: List<ParsedOcrClassDraft>,
        secondaryDrafts: List<ParsedOcrClassDraft>
    ): List<ParsedOcrClassDraft> {
        val result = mutableListOf<ParsedOcrClassDraft>()

        fun addOrMerge(candidate: ParsedOcrClassDraft) {
            val matchingIndex = result.indexOfFirst { existing ->
                existing.dayOfWeek == candidate.dayOfWeek &&
                    timesOverlap(
                        existing.startMinutesOfDay,
                        existing.endMinutesOfDay,
                        candidate.startMinutesOfDay,
                        candidate.endMinutesOfDay
                    )
            }

            if (matchingIndex < 0) {
                result += candidate
                return
            }

            val existing = result[matchingIndex]
            val sim = SubjectCorrectionEngine.similarity(
                existing.subjectName.lowercase(),
                candidate.subjectName.lowercase()
            )

            if (sim >= 0.75) {
                // Same class detected by two strategies: keep the richer/longer-named one
                val preferred = if (candidate.subjectName.length > existing.subjectName.length && !candidate.needsReview) {
                    candidate.copy(tempId = existing.tempId)
                } else {
                    existing
                }
                result[matchingIndex] = preferred
            } else {
                // Conflict: two different subjects in the same day/time slot -> surface both!
                result[matchingIndex] = existing.copy(
                    needsReview = true,
                    isConflict = true,
                    reviewReason = existing.reviewReason ?: "Conflicts with \"${candidate.subjectName}\" in same slot"
                )
                result += candidate.copy(
                    needsReview = true,
                    isConflict = true,
                    reviewReason = candidate.reviewReason ?: "Conflicts with \"${existing.subjectName}\" in same slot"
                )
            }
        }

        primaryDrafts.forEach(::addOrMerge)
        secondaryDrafts.forEach(::addOrMerge)

        return result.sortedWith(compareBy({ it.dayOfWeek }, { it.startMinutesOfDay }, { it.subjectName }))
    }

    private fun timesOverlap(aStart: Int, aEnd: Int, bStart: Int, bEnd: Int): Boolean =
        aStart < bEnd && bStart < aEnd
}
