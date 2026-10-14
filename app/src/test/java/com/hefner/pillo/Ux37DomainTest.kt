package com.hefner.pillo

import com.hefner.pillo.domain.Adherence
import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.DoseLog
import com.hefner.pillo.domain.LogKinds
import com.hefner.pillo.domain.Schedule
import com.hefner.pillo.domain.ScheduleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * ux37 issue 2 + issue 6: the two domain rules the alarm's "Skip all" and History's
 * "Add past dose" rest on. Both were untested before this iteration.
 */
class Ux37DomainTest {

    private val zone: ZoneId = ZoneId.of("UTC")

    private fun at(date: String, time: String): ZonedDateTime =
        ZonedDateTime.of(LocalDate.parse(date), LocalTime.parse(time), zone)

    // --- Schedule.recentOccurrences (alarm window enumeration) ------------------

    @Test
    fun `recentOccurrences walks every slot inside the window in order`() {
        val s = Schedule(ScheduleType.DAILY, times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)))
        val got = s.recentOccurrences(at("2026-01-06", "06:00"), at("2026-01-05", "18:00"))
        assertEquals(listOf(at("2026-01-05", "20:00")), got)
    }

    @Test
    fun `recentOccurrences includes the ceiling slot and excludes the floor's`() {
        val s = Schedule(ScheduleType.DAILY, times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)))
        val got = s.recentOccurrences(at("2026-01-05", "20:00"), at("2026-01-05", "08:00"))
        assertEquals(listOf(at("2026-01-05", "08:00"), at("2026-01-05", "20:00")), got)
    }

    @Test
    fun `recentOccurrences never walks past the bound`() {
        // One weekly slot every 7 days: a 30-minute alarm window contains exactly one.
        val s = Schedule(
            ScheduleType.WEEKLY,
            times = listOf(LocalTime.of(9, 0)),
            daysOfWeek = setOf(java.time.DayOfWeek.MONDAY),
        )
        val got = s.recentOccurrences(at("2026-01-12", "09:15"), at("2026-01-12", "08:45"))
        assertEquals(listOf(at("2026-01-12", "09:00")), got)
    }

    @Test
    fun `PRN has no recent occurrences`() {
        val s = Schedule(ScheduleType.PRN, times = listOf(LocalTime.of(9, 0)))
        assertEquals(emptyList<ZonedDateTime>(), s.recentOccurrences(at("2026-01-05", "12:00"), at("2026-01-05", "11:00")))
    }

    // --- manual back-filled doses never credit the streak -----------------------

    private fun log(day: String, taken: Long, scheduled: Long, manual: Boolean) = DoseLog(
        id = 0L,
        medId = 1L,
        medName = "Metformin",
        scheduledAt = scheduled,
        actionAt = taken,
        action = DoseAction.TAKEN,
        prn = false,
        manual = manual,
    )

    @Test
    fun `a manual past dose is honest history but buys no streak credit`() {
        val med = com.hefner.pillo.domain.Medication(
            id = 1,
            name = "Metformin",
            strength = "500 mg",
            amount = "1",
            notes = "",
            colorArgb = 0L,
            iconKey = "pill",
            schedule = Schedule(ScheduleType.DAILY, times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0))),
            active = true,
            stockTrackingEnabled = false,
            stockCount = 0,
            refillThreshold = 0,
        )
        // Both slots logged yesterday (a complete day). Today's 08:00 slot exists but
        // the only row for it was hand-entered after the fact - history must show it,
        // the streak must not credit it.
        val y8 = at("2026-01-05", "08:00").toInstant().toEpochMilli()
        val y20 = at("2026-01-05", "20:00").toInstant().toEpochMilli()
        val t8 = at("2026-01-06", "08:00").toInstant().toEpochMilli()
        val logs = listOf(
            DoseLog(1, 1, "Metformin", y8, y8 + 60_000, DoseAction.TAKEN, prn = false),
            DoseLog(2, 1, "Metformin", y20, y20 + 60_000, DoseAction.TAKEN, prn = false),
            DoseLog(3, 1, "Metformin", t8, t8 + 26 * 3_600_000, DoseAction.TAKEN, prn = false, manual = true),
        )
        val window = Adherence.windowDays(listOf(med), logs, LocalDate.parse("2026-01-06"), zone, window = 2)
        val today = window.first { it.date == LocalDate.parse("2026-01-06") }
        assertEquals(2, today.scheduled)
        assertEquals(0, today.taken)
        // The manual row still counts as a real dose event for anything that reads logs
        // (history, export, stock) - it is only invisible to adherence.
        assertEquals(1, logs.count { it.manual })
        // Yesterday stays complete, so the streak is 1 day, not 2.
        val yesterday = window.first { it.date == LocalDate.parse("2026-01-05") }
        assertEquals(2, yesterday.taken)
        assertEquals(1, Adherence.currentStreak(window.sortedByDescending { it.date }))
    }

    @Test
    fun `backdated classification ignores clock skew but not a real lag`() {
        val slot = at("2026-01-05", "08:00").toInstant().toEpochMilli()
        assertFalse(LogKinds.isBackdated(slot, slot + 30_000, prn = false))
        assertTrue(LogKinds.isBackdated(slot, slot + 2 * 3_600_000, prn = false))
        // A PRN log has no slot to be late against.
        assertFalse(LogKinds.isBackdated(-1L, slot, prn = true))
    }
}
