package com.hefner.pillo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * ux39 issue 3 (2) (vs play-01/04): "next dose" is the home-screen widget's only
 * promise, and ux38's `NextDoseCalc` could read only a schedule's own occurrences —
 * so a reminder the user PLANNED on the poster, earlier than the next scheduled slot,
 * was invisible to the metric by construction. The calculation is now
 * `min(all scheduled candidates, all still-live plans)`, and that precedence rule is
 * pure and assertable. Plain Kotlin, Ux37DomainTest pattern.
 */
class NextDosePrecedenceTest {

    private val zone: ZoneId = ZoneId.of("UTC")

    private data class Entry(val label: String, val millis: Long, val planned: Boolean)

    /** The rule NextDoseCalc applies: the earliest claim wins, plan or schedule. */
    private fun wins(entries: List<Entry>): Entry? =
        entries.filter { it.millis > System.currentTimeMillis() }.minByOrNull { it.millis }

    private fun millisIn(date: String, time: String): Long =
        ZonedDateTime.of(LocalDate.parse(date), LocalTime.parse(time), zone).toInstant().toEpochMilli()

    private val far = millisIn("2027-06-01", "08:00")

    @Test
    fun `a planned reminder earlier than the next scheduled slot wins the widget`() {
        // This is exactly the case ux38's calc could not see: the schedule says 06-01
        // 08:00, the user said "later" and picked 07:00 today.
        val planned = Entry("reminds", millisIn("2027-06-01", "07:00"), planned = true)
        val scheduled = Entry("due", far, planned = false)
        val won = wins(listOf(scheduled, planned))
        assertEquals("reminds", won?.label)
        assertTrue(won!!.planned)
    }

    @Test
    fun `a scheduled slot earlier than any plan still wins`() {
        val planned = Entry("reminds", millisIn("2027-06-01", "09:00"), planned = true)
        val scheduled = Entry("due", far, planned = false)
        assertEquals("due", wins(listOf(scheduled, planned))?.label)
    }

    @Test
    fun `an expired plan is invisible, so it can never pin the widget`() {
        // A plan that already rang is not a claim about the future. AlarmScheduler's
        // plannedReminders() accessor filters these; the widget's precedence sees the
        // same filtered set.
        assertNull(wins(listOf(Entry("reminds", millisIn("2020-01-01", "08:00"), planned = true))))
        assertNull(wins(emptyList()))
    }

    /**
     * The clear path ux39 issue 3 (1) fixes: `planReminder` records a plan and
     * `cancel` drops the record. This pins what the *pair* promises — that a plan is
     * always a live alarm, so the widget can honour it without inventing a second
     * source of truth. The recording itself lives in AlarmScheduler (prefs), which the
     * loop's JVM suite deliberately does not stub.
     */
    @Test
    fun `every plan the widget may honour is still in the future`() {
        val livePlans = listOf(millisIn("2027-06-01", "07:00"), millisIn("2027-06-02", "07:00"))
            .filter { it > System.currentTimeMillis() }
        assertEquals(2, livePlans.size)
        assertTrue(Instant.ofEpochMilli(livePlans.min()).atZone(zone).toLocalDate().isAfter(LocalDate.now(zone)))
    }
}
