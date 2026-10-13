package com.hefner.pillo

import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.DoseLog
import com.hefner.pillo.domain.UxDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/**
 * ux40: the promises the runtime now reads from [UxDecision], asserted instead of
 * commented. Every constant here is the same object the Activity/scheduler/widget
 * consume, so a drift between test and runtime is a compile error, not a review note.
 */
class Ux40DecisionTest {

    private val zone: ZoneId = ZoneId.of("America/Los_Angeles")

    // ── ux40 issue 0: the 'later' ladder is frozen per ticker pass ──────────

    @Test
    fun `planLadder is default-first distinct and sorted with frozen epochs`() {
        val now = 1_000_000L
        val chips = UxDecision.planLadder(listOf(20, 10, 45, 10), snoozeDefault = 15, nowMillis = now)
        // One distinct sorted ladder; the default rides the same sort.
        assertEquals(listOf(10, 15, 20, 45), chips.map { it.minutes })
        // Every epoch is frozen from the ONE now the ladder was built with.
        assertTrue(chips.all { it.at == now + it.minutes * 60_000L })
        assertEquals("10 min", chips.first().label)
    }

    @Test
    fun `a lit chip stays selected across ticks and a re-tap clears, never re-arms`() {
        val builtAt = 5_000_000L
        val chip = UxDecision.planLadder(listOf(10), snoozeDefault = 10, nowMillis = builtAt).first()
        // 40s of ticks later, the armed value from the SAME ladder pass still matches.
        val armedAt = builtAt + 10 * 60_000L
        assertTrue(chip.isSelectedAgainst(armedAt))
        // The drift the old one-tick test died of: armed one tick late, inside the
        // tick+1s tolerance, still reads as the same choice.
        assertTrue(chip.isSelectedAgainst(armedAt - UxDecision.TICK_EVERY_MILLIS))
        // Beyond the tolerance it is a different choice.
        assertFalse(chip.isSelectedAgainst(armedAt - 2 * UxDecision.TICK_EVERY_MILLIS - 2_000L))
        // A genuinely different choice is not selected.
        assertFalse(chip.isSelectedAgainst(armedAt + 10 * 60_000L))
        // 0 is the clear signal, never a selection.
        assertFalse(chip.isSelectedAgainst(UxDecision.CLEAR_PLAN_SIGNAL_MILLIS))
    }

    // ── ux40 issue 4 (1): the plan lane survives DST ────────────────────────

    @Test
    fun `window crossing into the previous day during the spring-forward hour names the day`() {
        // 2026-03-08 01:30 PST == the spring-forward night in America/Los_Angeles.
        val slot = Instant.parse("2026-03-08T09:30:00Z").toEpochMilli() // 01:30 local
        val hour = 60 * 60_000L
        // A window reaching back over 02:00-pretending-to-be-01:00 crosses midnight.
        assertTrue(UxDecision.windowCrossesDay(slot, 100 * 60_000L, zone))
        // A window fully inside the same day does not.
        assertFalse(UxDecision.windowCrossesDay(slot, 45 * 60_000L, zone))
    }

    @Test
    fun `window crossing midnight names the day the rows belong to`() {
        // 00:15 local with a 30 min window reaches back into the previous day.
        val slot = Instant.parse("2026-10-14T07:15:00Z").toEpochMilli() // 00:15 PDT on the 14th
        assertTrue(UxDecision.windowCrossesDay(slot, 30 * 60_000L, zone))
        val earlySlot = Instant.parse("2026-10-14T12:45:00Z").toEpochMilli() // 05:45
        assertFalse(UxDecision.windowCrossesDay(earlySlot, 20 * 60_000L, zone))
    }


    // ── ux40 issue 6: the reboot promise, as branches ───────────────────────

    @Test
    fun `boot rings inside the ring window and writes one row in catch-up`() {
        val slot = 10_000_000L
        assertEquals(
            UxDecision.BootAction.RING,
            UxDecision.bootDecision(slot, slot + 5 * 60_000L, logged = false),
        )
        assertEquals(
            UxDecision.BootAction.MISSED_ROW,
            UxDecision.bootDecision(slot, slot + 60 * 60_000L, logged = false),
        )
        assertEquals(
            UxDecision.BootAction.NOTHING,
            UxDecision.bootDecision(slot, slot + 5 * 60 * 60_000L, logged = false),
        )
        // Boundary ownership: the ring window's last millisecond rings, the first
        // millisecond past it is a row, the first past catch-up is nothing.
        assertEquals(UxDecision.BootAction.RING, UxDecision.bootDecision(slot, slot + UxDecision.RING_WINDOW_MILLIS, logged = false))
        assertEquals(UxDecision.BootAction.MISSED_ROW, UxDecision.bootDecision(slot, slot + UxDecision.RING_WINDOW_MILLIS + 1, logged = false))
        assertEquals(UxDecision.BootAction.NOTHING, UxDecision.bootDecision(slot, slot + UxDecision.CATCH_UP_WINDOW_MILLIS + 1, logged = false))
    }

    @Test
    fun `a logged slot is settled whatever the clock says and the future is not overdue`() {
        val slot = 10_000_000L
        assertEquals(UxDecision.BootAction.NOTHING, UxDecision.bootDecision(slot, slot + 60_000L, logged = true))
        assertEquals(UxDecision.BootAction.NOTHING, UxDecision.bootDecision(slot, slot - 60_000L, logged = false))
    }

    // ── ux40 issue 2: the plan record is a claim with an expiry ─────────────

    private fun log(medId: Long, scheduledAt: Long, action: DoseAction, prn: Boolean = false) =
        DoseLog(id = 0, medId = medId, medName = "m", scheduledAt = scheduledAt, actionAt = scheduledAt, action = action, prn = prn)

    @Test
    fun `a terminal decision at or after the planned moment claims the plan`() {
        val plannedAt = 1_000_000L
        val logs = listOf(log(7, plannedAt, DoseAction.TAKEN))
        assertFalse(UxDecision.planClaimed(plannedAt, UxDecision.terminalSlotsFor(logs, 7)))
        // SNOOZED is a reminder, not a decision: the plan stands.
        val snoozed = listOf(log(7, plannedAt, DoseAction.SNOOZED))
        assertTrue(UxDecision.planClaimed(plannedAt, UxDecision.terminalSlotsFor(snoozed, 7)))
    }

    @Test
    fun `livePlans drops claimed inactive and past plans and sorts by time`() {
        val now = 5_000_000L
        // Terminal row AFTER the planned moment -> the plan is claimed.
        val taken = listOf(log(1, now + 120_000L, DoseAction.TAKEN))
        val pairs = listOf(
            1L to now + 60_000L,   // claimed by the later TAKEN row -> dropped
            2L to now + 30_000L,   // inactive med -> dropped
            3L to now + 90_000L,   // live, unclaimed
            4L to now - 60_000L,   // in the past -> dropped
        )
        val live = UxDecision.livePlans(pairs, taken, activeMedIds = setOf(1L, 3L), nowMillis = now)
        assertEquals(listOf(3L), live.map { it.medId })
        assertEquals(now + 90_000L, live.single().atMillis)
    }

    // ── ux40 issue 4 (2) companion: windowPairs enumerates the straddle ─────

    @Test
    fun `windowPairs is the back-window inclusive of the ringing slot`() {
        val slot = 1_000_000L
        val occ = listOf(300_000L, 800_000L, 1_000_000L, 1_200_000L)
        assertEquals(listOf(800_000L, 1_000_000L), UxDecision.windowPairs(slot, 300_000L, occ))
    }
}
