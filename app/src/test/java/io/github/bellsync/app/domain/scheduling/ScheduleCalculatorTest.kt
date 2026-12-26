package io.github.bellsync.app.domain.scheduling

import io.github.bellsync.app.domain.model.TimetableClassItem
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleCalculatorTest {

    private val zone = ZoneId.of("UTC")

    private fun sampleClass(dayOfWeek: Int, startMinutes: Int, offsetMinutes: Int) = TimetableClassItem(
        id = 42L,
        subjectId = 1L,
        subjectName = "Physics",
        dayOfWeek = dayOfWeek,
        startMinutesOfDay = startMinutes,
        endMinutesOfDay = startMinutes + 60,
        room = null,
        faculty = null,
        reminderOffsetMinutes = offsetMinutes,
        enabled = true,
        notes = null
    )

    @Test
    fun schedulesSameDayWhenTriggerIsInFuture() {
        // Tuesday 2026-12-22 08:00 UTC
        val now = ZonedDateTime.of(2026, 12, 22, 8, 0, 0, 0, zone)
        val item = sampleClass(dayOfWeek = 2, startMinutes = 10 * 60, offsetMinutes = 10)

        val occurrence = ScheduleCalculator.nextOccurrence(item, now)
        assertEquals(LocalDate.of(2026, 12, 22), occurrence.occurrenceDate)
        assertEquals(ZonedDateTime.of(2026, 12, 22, 9, 50, 0, 0, zone), occurrence.triggerTime)
    }

    @Test
    fun schedulesNextWeekWhenTriggerAlreadyPassed() {
        // Tuesday 2026-12-22 09:55 UTC (past 09:50 trigger)
        val now = ZonedDateTime.of(2026, 12, 22, 9, 55, 0, 0, zone)
        val item = sampleClass(dayOfWeek = 2, startMinutes = 10 * 60, offsetMinutes = 10)

        val occurrence = ScheduleCalculator.nextOccurrence(item, now)
        assertEquals(LocalDate.of(2026, 12, 29), occurrence.occurrenceDate)
        assertEquals(ZonedDateTime.of(2026, 12, 29, 9, 50, 0, 0, zone), occurrence.triggerTime)
    }

    @Test
    fun schedulesFiveMinutesAfterClassStartWhenOffsetIsNegativeFive() {
        // Tuesday 2026-12-22 12:50 UTC, class at 13:00 (1:00 PM) with -5 offset -> 13:05 (1:05 PM)
        val now = ZonedDateTime.of(2026, 12, 22, 12, 50, 0, 0, zone)
        val item = sampleClass(dayOfWeek = 2, startMinutes = 13 * 60, offsetMinutes = -5)

        val occurrence = ScheduleCalculator.nextOccurrence(item, now)
        assertEquals(LocalDate.of(2026, 12, 22), occurrence.occurrenceDate)
        assertEquals(ZonedDateTime.of(2026, 12, 22, 13, 5, 0, 0, zone), occurrence.triggerTime)
    }

    @Test
    fun skipsHolidayDatesWithoutWakingDevice() {
        val now = ZonedDateTime.of(2026, 12, 22, 8, 0, 0, 0, zone)
        val item = sampleClass(dayOfWeek = 2, startMinutes = 10 * 60, offsetMinutes = -5)

        val occurrence = ScheduleCalculator.nextOccurrence(
            item = item,
            now = now,
            holidayDates = setOf("2026-12-22", "2026-12-29")
        )
        assertEquals(LocalDate.of(2027, 1, 5), occurrence.occurrenceDate)
        assertEquals(ZonedDateTime.of(2027, 1, 5, 10, 5, 0, 0, zone), occurrence.triggerTime)
    }
}
