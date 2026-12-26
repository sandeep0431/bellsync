package io.github.bellsync.app.domain.attendance

import io.github.bellsync.app.data.local.entity.AttendanceRecordEntity
import io.github.bellsync.app.data.local.entity.AttendanceStatus
import io.github.bellsync.app.domain.model.AttendanceProjection
import io.github.bellsync.app.domain.model.AttendanceRecordItem
import kotlin.math.ceil
import kotlin.math.floor

data class AttendanceCounts(
    val present: Int,
    val absent: Int,
    val pending: Int,
    val cancelled: Int,
    val conducted: Int,
    val percentage: Double?
)

object AttendanceCalculator {

    /**
     * Computes attendance counts and percentage.
     * PENDING and CANCELLED records are excluded from [conducted] and the percentage denominator.
     */
    fun calculateCounts(records: List<AttendanceRecordItem>): AttendanceCounts {
        var present = 0
        var absent = 0
        var pending = 0
        var cancelled = 0

        for (record in records) {
            when (record.status) {
                AttendanceStatus.PRESENT -> present++
                AttendanceStatus.ABSENT -> absent++
                AttendanceStatus.PENDING -> pending++
                AttendanceStatus.CANCELLED -> cancelled++
            }
        }

        val conducted = present + absent
        val percentage = if (conducted == 0) null else (present * 100.0) / conducted
        return AttendanceCounts(
            present = present,
            absent = absent,
            pending = pending,
            cancelled = cancelled,
            conducted = conducted,
            percentage = percentage
        )
    }

    fun calculateCountsFromEntities(records: List<AttendanceRecordEntity>): AttendanceCounts {
        var present = 0
        var absent = 0
        var pending = 0
        var cancelled = 0
        for (record in records) {
            when (record.status) {
                AttendanceStatus.PRESENT -> present++
                AttendanceStatus.ABSENT -> absent++
                AttendanceStatus.PENDING -> pending++
                AttendanceStatus.CANCELLED -> cancelled++
            }
        }
        val conducted = present + absent
        val percentage = if (conducted == 0) null else (present * 100.0) / conducted
        return AttendanceCounts(
            present = present,
            absent = absent,
            pending = pending,
            cancelled = cancelled,
            conducted = conducted,
            percentage = percentage
        )
    }

    /**
     * Estimates how many upcoming classes can be missed or must be attended to meet [targetPercent].
     * These are estimates assuming all future classes are conducted and recorded.
     */
    fun calculateProjection(
        present: Int,
        conducted: Int,
        targetPercent: Int
    ): AttendanceProjection {
        val target = targetPercent.coerceIn(1, 100)
        if (conducted <= 0) {
            return AttendanceProjection(
                isAboveOrAtTarget = null,
                classesSafeToMiss = 0,
                classesNeededToReachTarget = 0,
                explanation = "Estimate unavailable until at least one class is recorded as Present or Absent."
            )
        }

        val targetRatio = target / 100.0
        val currentRatio = present.toDouble() / conducted.toDouble()

        return if (currentRatio >= targetRatio) {
            val safe = if (target == 100) {
                0
            } else {
                floor((present.toDouble() / targetRatio) - conducted.toDouble()).toInt().coerceAtLeast(0)
            }
            val msg = if (safe > 0) {
                "Estimate: You can miss up to $safe upcoming class${if (safe == 1) "" else "es"} and stay at or above $target%."
            } else {
                "Estimate: You are on target ($target%), with no margin to miss the next class."
            }
            AttendanceProjection(
                isAboveOrAtTarget = true,
                classesSafeToMiss = safe,
                classesNeededToReachTarget = 0,
                explanation = msg
            )
        } else {
            val needed = if (target == 100) {
                Int.MAX_VALUE
            } else {
                val numerator = targetRatio * conducted - present
                val denominator = 1.0 - targetRatio
                ceil(numerator / denominator).toInt().coerceAtLeast(1)
            }
            val msg = if (needed == Int.MAX_VALUE) {
                "Estimate: 100% cannot be reached once an absence is recorded."
            } else {
                "Estimate: Attend the next $needed consecutive class${if (needed == 1) "" else "es"} to reach $target%."
            }
            AttendanceProjection(
                isAboveOrAtTarget = false,
                classesSafeToMiss = 0,
                classesNeededToReachTarget = needed,
                explanation = msg
            )
        }
    }
}
