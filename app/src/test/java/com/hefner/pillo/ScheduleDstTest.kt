package com.hefner.pillo

import com.hefner.pillo.domain.Schedule
import com.hefner.pillo.domain.ScheduleType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * DST edge coverage for Schedule.resolve() (iter18 R4, verified iter19):
 * spring-forward gap fires at the transition instant, fall-back overlap pins to
 * the earlier offset. America/Los_Angeles dates per iter19 S3.
 *
 * NOTE: the folded hour on fall-back day is 01:00-01:59, so the overlap case must
 * schedule 01:30 (a 02:30 dose is unambiguous and resolves normally — that exact
 * behavior is asserted too, to pin the non-transition pass-through).
 */
class ScheduleDstTest {

    private val la = ZoneId.of("America/Los_Angeles")

    private fun occurrenceInstant(date: String, time: LocalTime): java.time.Instant {
        val s = Schedule(type = ScheduleType.DAILY, times = listOf(time))
        // Single nextOccurrenceAfter call from noon the previous day: the target
        // slot IS that call's answer (DAILY fires once daily). Never walk — the
        // DST-gap slot resolves to the transition instant (02:00 local), which can
        // never equal the nominal 02:30 and would loop forever (found the hard way).
        val after = LocalDate.parse(date).minusDays(1).atTime(12, 0).atZone(la)
        return s.nextOccurrenceAfter(after)!!.toInstant()
    }

    @Test
    fun `spring-forward gap fires at transition instant, not an hour late`() {
        // 2026-03-08: 02:30 PST does not exist; clocks jump 02:00 -> 03:00 (PST -> PDT).
        // Expected: instant of the transition itself (10:00:00Z), not 03:30 PDT (10:30Z).
        val got = occurrenceInstant("2026-03-08", LocalTime.of(2, 30))
        assertEquals(java.time.Instant.parse("2026-03-08T10:00:00Z"), got)
    }

    @Test
    fun `fall-back overlap pins to the earlier offset`() {
        // 2025-11-02: 01:30 occurs twice (PDT -07:00 then PST -08:00).
        // Expected: the first wall-clock pass (08:30:00Z), not the second (09:30Z).
        val got = occurrenceInstant("2025-11-02", LocalTime.of(1, 30))
        assertEquals(java.time.Instant.parse("2025-11-02T08:30:00Z"), got)
    }

    @Test
    fun `normal times are untouched`() {
        val got = occurrenceInstant("2026-06-15", LocalTime.of(2, 30))
        assertEquals(java.time.Instant.parse("2026-06-15T09:30:00Z"), got)
    }

    @Test
    fun `fall-back day unambiguous late slot resolves normally`() {
        // 02:30 on fall-back day is OUTSIDE the folded hour (01:00-01:59) — it must
        // pass through atZone untouched: 02:30 PST = 10:30:00Z (this pins iter19's
        // finding that the earlier 10:30Z result was correct behavior, not a bug).
        val got = occurrenceInstant("2025-11-02", LocalTime.of(2, 30))
        assertEquals(java.time.Instant.parse("2025-11-02T10:30:00Z"), got)
    }
}
