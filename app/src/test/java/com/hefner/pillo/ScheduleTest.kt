package com.hefner.pillo

import com.hefner.pillo.domain.Schedule
import com.hefner.pillo.domain.ScheduleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleTest {

    private val zone: ZoneId = ZoneId.of("UTC")

    private fun at(date: String, time: String): ZonedDateTime =
        ZonedDateTime.of(LocalDate.parse(date), LocalTime.parse(time), zone)

    @Test
    fun `daily next occurrence is the next time today when one remains`() {
        val s = Schedule(ScheduleType.DAILY, times = listOf(LocalTime.of(10, 0), LocalTime.of(20, 0)))
        assertEquals(at("2026-01-05", "10:00"), s.nextOccurrenceAfter(at("2026-01-05", "09:00")))
    }

    @Test
    fun `daily rolls over to tomorrow's first time`() {
        val s = Schedule(ScheduleType.DAILY, times = listOf(LocalTime.of(10, 0), LocalTime.of(20, 0)))
        assertEquals(at("2026-01-06", "10:00"), s.nextOccurrenceAfter(at("2026-01-05", "20:00")))
    }

    @Test
    fun `weekly picks the next matching weekday`() {
        val s = Schedule(
            ScheduleType.WEEKLY,
            times = listOf(LocalTime.of(8, 0)),
            daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
        )
        // 2026-01-05 is a Monday → next is Wednesday 2026-01-07.
        assertEquals(at("2026-01-07", "08:00"), s.nextOccurrenceAfter(at("2026-01-05", "09:00")))
    }

    @Test
    fun `previous occurrence falls back to earlier matching day`() {
        val s = Schedule(
            ScheduleType.WEEKLY,
            times = listOf(LocalTime.of(8, 0)),
            daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
        )
        // 2026-01-07 is a Wednesday: 08:00 the same day is still strictly before 09:00.
        assertEquals(at("2026-01-07", "08:00"), s.previousOccurrence(at("2026-01-07", "09:00")))
        // Before Wednesday's slot, the latest occurrence is Monday's.
        assertEquals(at("2026-01-05", "08:00"), s.previousOccurrence(at("2026-01-07", "07:00")))
    }

    @Test
    fun `interval uses the anchor step`() {
        val s = Schedule(
            ScheduleType.INTERVAL,
            times = listOf(LocalTime.of(7, 0)),
            intervalDays = 3,
            anchor = LocalDate.parse("2026-01-01"),
        )
        assertEquals(at("2026-01-04", "07:00"), s.nextOccurrenceAfter(at("2026-01-01", "08:00")))
        assertEquals(at("2026-01-07", "07:00"), s.nextOccurrenceAfter(at("2026-01-04", "07:00")))
    }

    @Test
    fun `interval with future anchor is dormant`() {
        val s = Schedule(
            ScheduleType.INTERVAL,
            times = listOf(LocalTime.of(7, 0)),
            intervalDays = 3,
            anchor = LocalDate.now().plusDays(10),
        )
        assertFalse(s.isActive())
        assertNull(s.nextOccurrenceAfter(at("2026-01-05", "09:00")))
    }

    @Test
    fun `prn has no occurrences`() {
        val s = Schedule(ScheduleType.PRN, times = listOf(LocalTime.of(8, 0)))
        assertNull(s.nextOccurrenceAfter(at("2026-01-05", "09:00")))
        assertEquals(emptyList<LocalTime>(), s.occurrencesOn(LocalDate.parse("2026-01-05")).map { it.toLocalTime() })
    }

    @Test
    fun `weekly with no days is dormant`() {
        val s = Schedule(ScheduleType.WEEKLY, times = listOf(LocalTime.of(8, 0)), daysOfWeek = emptySet())
        assertNull(s.nextOccurrenceAfter(at("2026-01-05", "09:00")))
    }

    @Test
    fun `occurrencesOn returns sorted moments and respects non-occurrence days`() {
        val s = Schedule(ScheduleType.DAILY, times = listOf(LocalTime.of(20, 0), LocalTime.of(8, 0)))
        val day = LocalDate.parse("2026-01-05")
        assertEquals(
            listOf(
                java.time.LocalDateTime.of(day, LocalTime.of(8, 0)),
                java.time.LocalDateTime.of(day, LocalTime.of(20, 0)),
            ),
            s.occurrencesOn(day),
        )
        val weekly = Schedule(ScheduleType.WEEKLY, times = listOf(LocalTime.of(8, 0)), daysOfWeek = setOf(DayOfWeek.FRIDAY))
        assertEquals(emptyList<Any>(), weekly.occurrencesOn(LocalDate.parse("2026-01-05")))
    }
}
