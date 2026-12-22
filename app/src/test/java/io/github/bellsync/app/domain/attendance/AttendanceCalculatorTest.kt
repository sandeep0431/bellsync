package io.github.bellsync.app.domain.attendance

import io.github.bellsync.app.data.local.entity.AttendanceStatus
import io.github.bellsync.app.domain.model.AttendanceRecordItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AttendanceCalculatorTest {

    private fun record(id: Long, status: AttendanceStatus) = AttendanceRecordItem(
        id = id,
        timetableClassId = 1L,
        subjectId = 1L,
        subjectName = "Math",
        timeRange = "09:00 AM – 10:00 AM",
        occurrenceDate = "2026-12-22",
        status = status,
        respondedAtEpochMillis = null,
        manuallyEdited = false
    )

    @Test
    fun excludesPendingAndCancelledFromDenominator() {
        val records = listOf(
            record(1, AttendanceStatus.PRESENT),
            record(2, AttendanceStatus.PRESENT),
            record(3, AttendanceStatus.PRESENT),
            record(4, AttendanceStatus.ABSENT),
            record(5, AttendanceStatus.PENDING),
            record(6, AttendanceStatus.CANCELLED)
        )

        val counts = AttendanceCalculator.calculateCounts(records)
        assertEquals(3, counts.present)
        assertEquals(1, counts.absent)
        assertEquals(1, counts.pending)
        assertEquals(1, counts.cancelled)
        assertEquals(4, counts.conducted)
        assertEquals(75.0, counts.percentage!!, 0.001)
    }

    @Test
    fun zeroDenominatorReturnsNullPercentage() {
        val records = listOf(
            record(1, AttendanceStatus.PENDING),
            record(2, AttendanceStatus.CANCELLED)
        )
        val counts = AttendanceCalculator.calculateCounts(records)
        assertEquals(0, counts.conducted)
        assertNull(counts.percentage)
    }

    @Test
    fun projectionCalculatesClassesSafeToMissAndNeeded() {
        val above = AttendanceCalculator.calculateProjection(present = 9, conducted = 10, targetPercent = 75)
        assertEquals(true, above.isAboveOrAtTarget)
        assertEquals(2, above.classesSafeToMiss)

        val below = AttendanceCalculator.calculateProjection(present = 2, conducted = 4, targetPercent = 75)
        assertEquals(false, below.isAboveOrAtTarget)
        assertEquals(4, below.classesNeededToReachTarget)
    }
}
