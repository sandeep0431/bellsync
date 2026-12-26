package io.github.bellsync.app.domain.scheduling

import io.github.bellsync.app.domain.model.TimetableClassItem
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

data class ScheduledOccurrence(
    val timetableClassId: Long,
    val occurrenceDate: LocalDate,
    val triggerTime: ZonedDateTime
)

object ScheduleCalculator {

    /**
     * Computes the next reminder trigger for [item] strictly after [now].
     * Trigger time = class start time on [item.dayOfWeek] minus [item.reminderOffsetMinutes].
     */
    fun nextOccurrence(
        item: TimetableClassItem,
        now: ZonedDateTime,
        holidayDates: Set<String> = emptySet()
    ): ScheduledOccurrence {
        val targetDay = DayOfWeek.of(item.dayOfWeek.coerceIn(1, 7))
        val classStartTime = LocalTime.of(item.startMinutesOfDay / 60, item.startMinutesOfDay % 60)

        var candidateDate = now.toLocalDate().with(TemporalAdjusters.nextOrSame(targetDay))
        var classStartDateTime = ZonedDateTime.of(candidateDate, classStartTime, now.zone)
        var triggerDateTime = classStartDateTime.minusMinutes(item.reminderOffsetMinutes.toLong())

        var weeksChecked = 0
        while ((!triggerDateTime.isAfter(now) || candidateDate.toString() in holidayDates) && weeksChecked < 52) {
            candidateDate = candidateDate.plusWeeks(1)
            classStartDateTime = ZonedDateTime.of(candidateDate, classStartTime, now.zone)
            triggerDateTime = classStartDateTime.minusMinutes(item.reminderOffsetMinutes.toLong())
            weeksChecked++
        }

        return ScheduledOccurrence(
            timetableClassId = item.id,
            occurrenceDate = candidateDate,
            triggerTime = triggerDateTime
        )
    }

    /**
     * Returns a stable, collision-resistant request code for AlarmManager PendingIntents.
     */
    fun stableRequestCode(timetableClassId: Long): Int =
        (timetableClassId.hashCode() and 0x7FFFFFFF).coerceAtLeast(1)

    /**
     * Returns a distinct, stable request code for 5-minute follow-up re-prompt alarms.
     */
    fun followUpRequestCode(timetableClassId: Long): Int =
        ((timetableClassId.hashCode() xor 0x5F3759DF) and 0x7FFFFFFF).coerceAtLeast(1)
}
