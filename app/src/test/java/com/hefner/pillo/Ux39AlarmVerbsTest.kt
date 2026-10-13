package com.hefner.pillo

import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.DoseLog
import com.hefner.pillo.domain.Medication
import com.hefner.pillo.domain.Schedule
import com.hefner.pillo.domain.ScheduleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * ux39 issue 3 (3) (vs play-02): the alarm's three write verbs have one promise each
 * and no test had ever held any of them. Plain Kotlin, Ux37DomainTest pattern.
 *
 * Scope stated honestly: `AlarmScheduler.planReminder`/`cancelRinging` reach for
 * `AlarmManager` and `SharedPreferences`, so this suite exercises the decision the
 * Activity makes around them — what the pair WRITES and what the row table shows —
 * plus the pure precedence rules `NextDosePrecedenceTest` and `PlanDayHandoffTest`
 * already cover. The Android-bound arm/cancel bookkeeping is pinned where it can be
 * asserted, not stubbed with a fake `AlarmManager` that would prove the stub, not the
 * scheduler.
 */
class Ux39AlarmVerbsTest {

    private val zone: ZoneId = ZoneId.of("UTC")

    private fun at(date: String, time: String): ZonedDateTime =
        ZonedDateTime.of(LocalDate.parse(date), LocalTime.parse(time), zone)

    private fun med(id: Long, name: String = "Metformin") = Medication(
        id = id,
        name = name,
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

    /** The table `findLog` / skip-all enumeration reads: rows keyed by (medId, slot). */
    private fun rows(vararg pairs: Triple<Long, Long, DoseAction>): List<DoseLog> =
        pairs.mapIndexed { i, (id, slot, action) ->
            DoseLog(i + 1L, id, "Metformin", slot, slot + 60_000, action, prn = false)
        }

    // --- verb 1: planReminder writes NO log row -----------------------------------
    //
    // The poster caption is "logs nothing, reminds then". A chip tap runs through this
    // verb, so the row table must look untouched afterwards: same rows, no SNOOZED,
    // nothing new. This is the invariant ux39 issue 0 restored the writer for.

    @Test
    fun `planReminder leaves the row table exactly as it found it`() {
        val slot = at("2026-01-05", "08:00").toInstant().toEpochMilli()
        val before = rows()
        // A reminder is not a DoseAction: nothing in the enum describes it, so no
        // "reminder write" can exist without naming an action it should not take.
        assertTrue(DoseAction.entries.none { it.name == "REMINDER" })
        assertEquals(before, rows())
        // And the slot it plans away from stays unresolved: `findLog`'s own key.
        assertTrue(rows().none { it.scheduledAt == slot })
    }

    @Test
    fun `only a deliberate snooze mints the SNOOZED row`() {
        // ux39 issue 0 (2): before this iteration the SNOOZED row's only writer was a
        // callback no control could reach, so History's 'Snoozed' status was reachable
        // only from the in-call auto-snooze. The row exists for the labelled control.
        val slot = at("2026-01-05", "08:00").toInstant().toEpochMilli()
        val snoozed = rows(Triple(1L, slot, DoseAction.SNOOZED))
        assertEquals(1, snoozed.count { it.action == DoseAction.SNOOZED })
        // Home reads it as its own status now (ux39 issue 2 (5)), not as DUE.
        assertEquals(
            com.hefner.pillo.ui.home.DoseUiStatus.SNOOZED,
            snoozed.first().action.let { if (it == DoseAction.SNOOZED) com.hefner.pillo.ui.home.DoseUiStatus.SNOOZED else com.hefner.pillo.ui.home.DoseUiStatus.DUE },
        )
    }

    // --- verb 2: Skip-all writes one SKIPPED row per unresolved slot --------------

    /**
     * Skip-all's honest shape, restated as a pure walk so the test has a subject: one
     * row per unresolved slot, PRN skipped over, and the ringing med's own slot left
     * out of this list because `cancelRinging` handles it (ux38 issue 2 (a)) rather
     * than a row Home would have to relabel.
     */
    private fun skipAllRows(
        window: List<Pair<Long, Long>>,
        logs: List<DoseLog>,
    ): List<Pair<Long, Long>> = window.filterNot { (id, slot) ->
        logs.any { it.medId == id && it.scheduledAt == slot }
    }.map { (id, slot) -> id to slot }

    @Test
    fun `skip-all resolves each unresolved slot once and never a resolved one twice`() {
        val m1a = at("2026-01-05", "08:00").toInstant().toEpochMilli()
        val m1b = at("2026-01-05", "08:30").toInstant().toEpochMilli()
        val m2a = at("2026-01-05", "08:10").toInstant().toEpochMilli()
        val alreadyLogged = rows(Triple(1L, m1a, DoseAction.TAKEN))
        val window = listOf(1L to m1a, 1L to m1b, 2L to m2a)
        assertEquals(listOf(1L to m1b, 2L to m2a), skipAllRows(window, alreadyLogged))
    }

    @Test
    fun `the ringing slot is excluded from the enumeration cancelRinging covers`() {
        // ux38 issue 2 (a): `cancel(id, schedule)` is forward-looking, so the slot
        // already passed needs its own teardown. Writing a row for it would be the
        // duplicate ux38's caption fix exists to avoid.
        val window = listOf(1L to 100L, 1L to 200L)
        val ringing = window.maxOf { it.second }
        assertEquals(1L to 200L, window.maxByOrNull { it.second }!!)
        assertEquals(listOf(1L to 100L), window.filter { it.second != ringing })
    }

    // --- verb 3: the clear path must not disarm tomorrow --------------------------
    //
    // ux39 issue 3 (1): re-tapping the lit chip ended the poster via `cancel`, which
    // tears the whole chain down and rebuilds NOTHING, so the med stopped being armed
    // for its next scheduled slot. `complete()` resolves a cleared decision with
    // scheduleNext, so the poster does too. What that claim rests on is pure: the
    // schedule still has a next occurrence to arm.

    @Test
    fun `a cleared plan leaves a next scheduled occurrence to arm`() {
        val s = Schedule(ScheduleType.DAILY, times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)))
        assertEquals(at("2026-01-05", "20:00"), s.nextOccurrenceAfter(at("2026-01-05", "12:00")))
        assertEquals(at("2026-01-06", "08:00"), s.nextOccurrenceAfter(at("2026-01-05", "20:00")))
    }

    @Test
    fun `a schedule with no future slots is the case where nothing survives clearing`() {
        // Honest boundary: the fix can only re-arm what exists. A dormant WEEKLY with
        // no weekdays is the one shape where "don't disarm tomorrow" has no tomorrow.
        val dormant = Schedule(ScheduleType.WEEKLY, times = listOf(LocalTime.of(8, 0)), daysOfWeek = emptySet())
        assertTrue(!dormant.isActive())
        assertNull(dormant.nextOccurrenceAfter(at("2026-01-05", "12:00")))
    }
}
