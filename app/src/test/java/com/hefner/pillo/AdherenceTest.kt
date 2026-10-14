package com.hefner.pillo

import com.hefner.pillo.domain.Adherence
import com.hefner.pillo.domain.DayAdherence
import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.DoseLog
import com.hefner.pillo.domain.Medication
import com.hefner.pillo.domain.Schedule
import com.hefner.pillo.domain.ScheduleType
import com.hefner.pillo.domain.UxDecision
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class AdherenceTest {

    private val zone = ZoneId.of("UTC")

    @Test
    fun `streak counts consecutive complete days`() {
        val days = listOf(
            DayAdherence(LocalDate.parse("2026-01-05"), 2, 2),
            DayAdherence(LocalDate.parse("2026-01-04"), 2, 2),
            DayAdherence(LocalDate.parse("2026-01-03"), 2, 1),
        )
        assertEquals(2, Adherence.currentStreak(days))
    }

    @Test
    fun `today partially done does not break the streak`() {
        val days = listOf(
            DayAdherence(LocalDate.parse("2026-01-05"), 3, 1),
            DayAdherence(LocalDate.parse("2026-01-04"), 2, 2),
        )
        assertEquals(1, Adherence.currentStreak(days))
    }

    @Test
    fun `rest days are skipped not breaks`() {
        val days = listOf(
            DayAdherence(LocalDate.parse("2026-01-05"), 0, 0),
            DayAdherence(LocalDate.parse("2026-01-04"), 2, 2),
            DayAdherence(LocalDate.parse("2026-01-03"), 2, 2),
        )
        assertEquals(2, Adherence.currentStreak(days))
    }

    @Test
    fun `percent rounds taken over scheduled`() {
        val days = listOf(
            DayAdherence(LocalDate.parse("2026-01-05"), 4, 3),
            DayAdherence(LocalDate.parse("2026-01-04"), 4, 4),
        )
        // 7/8 = 87.5% -> Math.round -> 88 (nearest percent, not truncated).
        assertEquals(88, Adherence.percent(days))
        assertEquals(Adherence.NO_DOSES, Adherence.percent(emptyList()))
    }

    @Test
    fun `windowDays counts scheduled occurrences and taken logs`() {
        val med = Medication(
            id = 1,
            name = "Test",
            strength = "10 mg",
            amount = "1",
            notes = "",
            colorArgb = 0L,
            iconKey = "pill",
            active = true,
            schedule = Schedule(ScheduleType.DAILY, times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0))),
            stockTrackingEnabled = false,
            stockCount = 0,
            refillThreshold = 0,
        )
        val today = LocalDate.parse("2026-01-05")
        val slot = today.atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        val logs = listOf(
            DoseLog(id = 1, medId = 1, medName = "Test", scheduledAt = slot, actionAt = slot + 60_000, action = DoseAction.TAKEN, prn = false),
            DoseLog(id = 2, medId = 1, medName = "Test", scheduledAt = -1, actionAt = slot + 120_000, action = DoseAction.TAKEN, prn = true),
        )
        val window = Adherence.windowDays(listOf(med), logs, today, zone, window = 2)
        assertEquals(2, window.size)
        assertEquals(2, window[0].scheduled)
        assertEquals(1, window[0].taken)
        assertEquals(2, window[1].scheduled)
        assertEquals(0, window[1].taken)
    }

    @Test
    fun `windowDays supports windows longer than 30 days`() {
        // 40 days of perfect adherence inside a 45-day window must yield a streak of 40,
        // i.e. windowDays(window = 45) is not silently capped at 30.
        val today = LocalDate.parse("2026-04-01")
        val created = today.minusDays(39)
        val med = Medication(
            id = 1,
            name = "Test",
            strength = "10 mg",
            amount = "1",
            notes = "",
            colorArgb = 0L,
            iconKey = "pill",
            active = true,
            schedule = Schedule(ScheduleType.DAILY, times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0))),
            stockTrackingEnabled = false,
            stockCount = 0,
            refillThreshold = 0,
            createdAtEpochDay = created.toEpochDay(),
        )
        var id = 0L
        val logs = (0 until 40).flatMap { offset ->
            val day = today.minusDays(offset.toLong())
            listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)).map { t ->
                val slot = day.atTime(t).atZone(zone).toInstant().toEpochMilli()
                id += 1
                DoseLog(id = id, medId = 1, medName = "Test", scheduledAt = slot, actionAt = slot, action = DoseAction.TAKEN, prn = false)
            }
        }
        val window = Adherence.windowDays(listOf(med), logs, today, zone, window = 45)
        assertEquals(45, window.size)
        assertEquals(40, Adherence.currentStreak(window))
        assertEquals(100, Adherence.percent(window))
    }

    @Test
    fun `ux46 same-day late take counts for adherence, cross-day does not`() {
        val med = Medication(
            id = 1,
            name = "Test",
            strength = "10 mg",
            amount = "1",
            notes = "",
            colorArgb = 0L,
            iconKey = "pill",
            active = true,
            schedule = Schedule(ScheduleType.DAILY, times = listOf(LocalTime.of(8, 0))),
            stockTrackingEnabled = false,
            stockCount = 0,
            refillThreshold = 0,
        )
        val today = LocalDate.parse("2026-01-05")
        val todaySlot = today.atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        val yesterday = today.minusDays(1)
        val yesterdaySlot = yesterday.atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        val logs = listOf(
            // same-day late: >1h after the slot but SAME day -> manual derived true,
            // yet it was reminded that day: counts (ux46 carve-out).
            DoseLog(id = 1, medId = 1, medName = "Test", scheduledAt = todaySlot,
                actionAt = todaySlot + 5 * 60 * 60_000L, action = DoseAction.TAKEN, prn = false,
                manual = true),
            // cross-day memory: stays excluded, the ux37 rule unchanged.
            DoseLog(id = 2, medId = 1, medName = "Test", scheduledAt = yesterdaySlot,
                actionAt = todaySlot + 30 * 60_000L, action = DoseAction.TAKEN, prn = false,
                manual = true),
        )
        val window = Adherence.windowDays(listOf(med), logs, today, zone, window = 2)
        assertEquals(1, window[0].taken)   // today: same-day late counts
        assertEquals(0, window[1].taken)   // yesterday: cross-day memory does not
        // the predicate itself: same-day true, cross-day false, unslotted guard
        assertEquals(true, UxDecision.isSameDayLate(todaySlot, todaySlot + 5 * 60 * 60_000L, zone))
        assertEquals(false, UxDecision.isSameDayLate(yesterdaySlot, todaySlot + 30 * 60_000L, zone))
        assertEquals(false, UxDecision.isSameDayLate(-1, todaySlot, zone))
    }
}
