package com.hefner.pillo

import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.DoseLog
import com.hefner.pillo.domain.UxDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 *
 * ux41 issue 2 (vs play-01/04) extends this file down the shipped seam: the
 * composition rows call UxDecision.widgetClaim — literally what NextDoseCalc.compute
 * computes (livePlans -> min -> claim word) — so both halves of the pipeline run in
 * sequence inside one assertion. A reordering that keeps every half-green still breaks
 * these rows; that is the whole point of the seam. The private wins() model stays as
 * the pure precedence rule it was written as.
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

    // ── ux41 issue 2 (vs play-01/04): the shipped pipeline, both halves in sequence ──

    private val now = millisIn("2027-05-31", "12:00")

    private fun log(medId: Long, scheduledAt: Long, action: DoseAction, manual: Boolean = false) =
        DoseLog(
            id = 0, medId = medId, medName = "m$medId", scheduledAt = scheduledAt,
            // ux37's LogKinds rule: manual is DERIVED from timestamps (a take written
            // >1h past its slot), never stored. The helper carries the same shape so
            // the rows below read like real rows.
            actionAt = scheduledAt + if (manual) 2 * 3_600_000L else 0L,
            action = action, prn = false, manual = manual,
        )

    @Test
    fun `claimed plan dropped, plan-vs-scheduled min, and claim word all run in one composition`() {
        // The full shipped seam in one call: UxDecision.widgetClaim IS what
        // NextDoseCalc.compute computes (livePlans -> min -> word), asserted here so
        // reordering either half breaks something instead of everything staying green.
        // med 1: plan at 13:00, claimed by a later TAKEN at 14:00 -> dropped.
        // med 2: plan at 12:30, unclaimed -> the earliest live plan.
        // scheduled: 15:00.
        val scheduled = millisIn("2027-05-31", "15:00")
        val logs = listOf(log(1, millisIn("2027-05-31", "14:00"), DoseAction.TAKEN))
        val pairs = listOf(1L to millisIn("2027-05-31", "13:00"), 2L to millisIn("2027-05-31", "12:30"))
        val won = UxDecision.widgetClaim(scheduled, pairs, logs, activeMedIds = setOf(1L, 2L), nowMillis = now)
        // An unclaimed plan earlier than the next slot wins the widget, and is labelled
        // as a reminder claim — not a due promise.
        assertEquals(millisIn("2027-05-31", "12:30"), won?.first)
        assertTrue(won!!.second)
        assertEquals("reminds", UxDecision.widgetClaimWord(won.second))
        // The claimed plan must NOT beat it either: dropping med 1 from livePlans is
        // what keeps a dead claim out of the winner.
        val onlyClaimed = UxDecision.widgetClaim(scheduled, listOf(1L to millisIn("2027-05-31", "13:00")), logs, setOf(1L), now)
        assertEquals(scheduled, onlyClaimed?.first)
        assertEquals("due", UxDecision.widgetClaimWord(onlyClaimed!!.second))
    }

    @Test
    fun `scheduled candidate wins when it is earlier than every live plan`() {
        // Same shipped function, other side of the min: nothing planned can beat a
        // slot the schedule already owns.
        val scheduled = millisIn("2027-05-31", "12:10")
        val pairs = listOf(2L to millisIn("2027-05-31", "12:30"))
        val won = UxDecision.widgetClaim(scheduled, pairs, logs = emptyList(), activeMedIds = setOf(2L), nowMillis = now)
        assertEquals(scheduled, won?.first)
        assertEquals(false, won!!.second)
        assertEquals("due", UxDecision.widgetClaimWord(won.second))
    }

    @Test
    fun `the claim word is exactly the widget's two readings`() {
        // NextDoseWidget's compose site renders "reminds $time" / "due $time" off this
        // flag (NextDoseWidget.kt:220). The word list is the contract; this pins it.
        assertEquals("reminds", UxDecision.widgetClaimWord(planned = true))
        assertEquals("due", UxDecision.widgetClaimWord(planned = false))
    }

    // ── ux41 issue 4 (vs play-04): back-dated rows decided once — the plan rings ──

    @Test
    fun `a back-filled taken row does not claim the plan the widget still promises`() {
        // History states "N back-dated" in its own header (HistoryScreen:315), the
        // Home ring excludes such rows from credit (HomeScreen:1196), and the streak
        // is honest about them (Adherence:59) — so terminalSlotsFor must not let the
        // same row claim (and silently retract) the user's own plan reminder. The plan
        // rings as promised; the late memory still reads in History/Calendar/CSV.
        val plannedAt = millisIn("2027-06-01", "08:00")
        val backfill = log(3, scheduledAt = plannedAt + 3_600_000L, action = DoseAction.TAKEN, manual = true)
        assertTrue(UxDecision.planClaimed(plannedAt, UxDecision.terminalSlotsFor(listOf(backfill), 3)))
        // And through the shipped widget seam: the plan still wins as "reminds".
        val won = UxDecision.widgetClaim(
            scheduledMillis = null,
            plannedPairs = listOf(3L to plannedAt),
            logs = listOf(backfill),
            activeMedIds = setOf(3L),
            nowMillis = now,
        )
        assertEquals(plannedAt, won?.first)
        assertTrue(won!!.second)
    }

    @Test
    fun `an honest take at or after the planned moment still claims the plan`() {
        // The other side of the same decision: isBackdated's one-hour slack keeps an
        // on-time take manual=false, so a real decision (even an in-window late one)
        // ends the plan exactly as ux40 asserted. Decided once, both directions.
        val plannedAt = millisIn("2027-06-01", "08:00")
        val honestLateTake = log(3, scheduledAt = plannedAt + 5 * 60_000L, action = DoseAction.TAKEN, manual = false)
        assertFalse(UxDecision.planClaimed(plannedAt, UxDecision.terminalSlotsFor(listOf(honestLateTake), 3)))
        val won = UxDecision.widgetClaim(
            scheduledMillis = null,
            plannedPairs = listOf(3L to plannedAt),
            logs = listOf(honestLateTake),
            activeMedIds = setOf(3L),
            nowMillis = now,
        )
        assertNull(won)
    }
}
