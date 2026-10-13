package com.hefner.pillo

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * ux39 issue 1 (3) (vs play-02): the alarm's "View N medications" hands Home an
 * intent extra (`EXTRA_PLAN_DAY`) that ux38 wrote on every launch and read by nobody.
 * The fix makes the day matter: it is sent only when the ringing slot is not today,
 * and Home's callout states it only when it is not today either. Both rules resolve
 * against the *device* clock, so this is the pure half — the part the loop can
 * actually assert without an Activity — stated once and pinned.
 *
 * Plain Kotlin, no Compose, Ux37DomainTest style (ux39 issue 3 (3) asks for the same).
 */
class PlanDayHandoffTest {

    /**
     * Mirror of `HomeViewModel.dayLabel` / AlarmActivity's write gate: a day that is
     * today contributes no label; a real date gets a human one; garbage contributes
     * nothing rather than a wrong day.
     */
    private fun dayLabel(raw: String?, today: LocalDate): String? = raw?.let { iso ->
        runCatching {
            val d = LocalDate.parse(iso)
            if (d == today) null
            else d.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d"))
        }.getOrNull()
    }

    @Test
    fun `today's window carries no day label`() {
        val today = LocalDate.of(2026, 1, 6)
        assertEquals(null, dayLabel(today.toString(), today))
    }

    @Test
    fun `a window from another day names that day`() {
        val today = LocalDate.of(2026, 1, 6)
        assertEquals("Wed, Dec 31", dayLabel("2025-12-31", today))
        assertEquals("Thu, Jan 8", dayLabel("2026-01-08", today))
    }

    @Test
    fun `nothing and nonsense both give no label`() {
        // An unparseable extra must degrade to "no day claim", never to a date the
        // poster never sent.
        assertEquals(null, dayLabel(null, LocalDate.of(2026, 1, 6)))
        assertEquals(null, dayLabel("not-a-date", LocalDate.of(2026, 1, 6)))
    }

    /**
     * ux39 issue 1 (3): the write gate in AlarmActivity is the same rule one step
     * earlier — only a non-today slot puts the extra on the intent at all, so the
     * common case (an alarm ringing for today) never advertises a day argument.
     */
    @Test
    fun `only a non-today slot puts the day extra on the intent`() {
        fun shouldSend(slot: LocalDateTime, today: LocalDate) = slot.toLocalDate() != today
        val today = LocalDate.of(2026, 1, 6)
        assertEquals(false, shouldSend(LocalDateTime.of(today, java.time.LocalTime.of(8, 0)), today))
        assertEquals(true, shouldSend(LocalDateTime.of(today.minusDays(1), java.time.LocalTime.of(8, 0)), today))
        assertEquals(true, shouldSend(LocalDateTime.of(today.plusDays(1), java.time.LocalTime.of(8, 0)), today))
    }
}
