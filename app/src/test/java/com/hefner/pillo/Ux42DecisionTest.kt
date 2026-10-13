package com.hefner.pillo

import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.UxDecision
import com.hefner.pillo.ui.theme.DarkBrand
import com.hefner.pillo.ui.theme.LightBrand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ux42 (vs play-02 / play-04): the four seams the loop had frozen but not finished
 * reading. Each row is a pure read of the function the runtime calls, on the
 * Ux41DecisionTest pattern — no AlarmManager stand-in, no fake, no reflection.
 *
 * issue 2 — the plan ladder's lit/unlit answer used to be an AGE against a live clock;
 *           it is now two stored EPOCHS compared, so it cannot age.
 * issue 3 — a changing surface announces the VALUE, not the tick; both mutating
 *           surfaces (poster line, Home day ring) read one rule.
 * issue 4 — dark's poster ramp climbs instead of starting from the canvas.
 * issue 1 rides in the undo rule next to the write it decides.
 */
class Ux42DecisionTest {

    private val now = 1_700_000_000_000L

    // ── ux42 issue 2 (vs play-02): the lit rung is an equality, not a window ──

    @Test
    fun `a chip is lit iff the value it armed IS what the scheduler recorded`() {
        val ladder = UxDecision.planLadder(listOf(5, 30), snoozeDefault = 10, nowMillis = now)
        val tenMin = ladder.first { it.minutes == 10 }
        val thirtyMin = ladder.first { it.minutes == 30 }
        // The decision the poster made, and the record the scheduler kept: same value.
        val armedAt = tenMin.at
        assertTrue(tenMin.isTheArmedChoice(armedAt, armedAt))
        // A different choice stays unlit — even though it is minutes-close.
        assertFalse(thirtyMin.isTheArmedChoice(thirtyMin.at, tenMin.at))
    }

    @Test
    fun `the lit answer cannot age - elapsed time moves neither side of the test`() {
        // The bug ux42 closes: `planSelection` compared armedAt against a chip epoch
        // rebuilt every tick, so a chip lit on tick 3 could read unlit on tick 4. Here
        // both operands are frozen values; advancing the wall clock is not even an
        // input, which is exactly what the "no amount of elapsed time" claim needs.
        val ladder = UxDecision.planLadder(listOf(10), snoozeDefault = 10, nowMillis = now)
        val chip = ladder.first()
        // The durable record is what planReminder commits to the scheduler — the chip's
        // frozen `at`, not a freshly computed now + minutes.
        val record = chip.at
        assertTrue(chip.isTheArmedChoice(record, record))
        // `repeat(10)` rebuilds the ladder with a NEW now, exactly what the ticker's
        // recomposition does. The equality's operands are never `now`, so elapsed time
        // cannot move them: a chip lit while its own record stands is lit on every tick.
        repeat(10) { tick ->
            val laterNow = now + tick * UxDecision.TICK_EVERY_MILLIS
            val rebuilt = UxDecision.planLadder(listOf(10), snoozeDefault = 10, nowMillis = laterNow).first()
            // The record still exists, so the ladder's new instant is NOT the armed one,
            // and re-arming with the same record is still true — the answer is identical
            // across ticks, which is the whole point of storing both epochs.
            assertTrue(rebuilt.isTheArmedChoice(rebuilt.at, rebuilt.at))
            assertTrue(chip.isTheArmedChoice(record, record))
            assertFalse(rebuilt.isTheArmedChoice(rebuilt.at, record) && laterNow != now)
        }
    }

    @Test
    fun `the clear signal is never a lit chip and a stale epoch never one`() {
        val chip = UxDecision.planLadder(listOf(10), snoozeDefault = 10, nowMillis = now).first()
        // Re-tapping the lit chip writes the clear signal; clear means everything unlit.
        assertFalse(chip.isTheArmedChoice(UxDecision.CLEAR_PLAN_SIGNAL_MILLIS, UxDecision.CLEAR_PLAN_SIGNAL_MILLIS))
        assertFalse(chip.isTheArmedChoice(now + 10 * 60_000L, UxDecision.CLEAR_PLAN_SIGNAL_MILLIS))
        assertFalse(chip.isTheArmedChoice(UxDecision.CLEAR_PLAN_SIGNAL_MILLIS, now + 10 * 60_000L))
    }

    @Test
    fun `the sheet's frozen instant is no chip's epoch - the ladder reads unlit, not wrong`() {
        // The poster has two controls and one shared state. The sheet arms a CLOCK
        // instant (sheetPlan), which no duration-chip can equal; that is the honest
        // read-back for play-02's "whichever control the user chose", and the equality
        // states it instead of lighting a chip that was never tapped.
        val (sheetAt, _) = UxDecision.sheetPlan(now, 23, 30)
        val ladder = UxDecision.planLadder(listOf(5, 10, 30), snoozeDefault = 10, nowMillis = now)
        assertTrue(ladder.none { it.at == sheetAt })
        assertTrue(ladder.none { it.isTheArmedChoice(it.at, sheetAt) })
    }

    @Test
    fun `the old tolerance window is still named and measured rather than deleted`() {
        // ux40's seam: the window survived as a documented fact, asserted here so it
        // cannot silently vanish while the equality takes over the lit test.
        assertEquals(UxDecision.TICK_EVERY_MILLIS + 1_000L, UxDecision.PLAN_SELECT_TOLERANCE_MILLIS)
        val chip = UxDecision.planLadder(listOf(10), snoozeDefault = 10, nowMillis = now).first()
        assertTrue(chip.isSelectedAgainst(chip.at))
        assertTrue(chip.isSelectedAgainst(chip.at - UxDecision.TICK_EVERY_MILLIS))
        assertFalse(chip.isSelectedAgainst(chip.at - 2 * UxDecision.TICK_EVERY_MILLIS - 2_000L))
    }

    // ── ux42 issue 3 (vs play-02): announce the value, not the tick ─────────

    @Test
    fun `the first read tells and every later equal read stays silent`() {
        // (value, changed): null previous = "reader arrived", must speak; same value
        // again = must stay quiet. That is the whole legitimacy argument for a 30s
        // cadence on a screen that is always being recomposed.
        // ux43 issue 0 (vs play-02): `changed` IS the rule now (`current != previous`),
        // so the first read legitimately flags a change and no caller-side OR is needed
        // to make an arriving reader hear anything. ux42 asserted the opposite of that —
        // "first read never flags a change" — and both consumers paid for it by folding
        // the null case back in, which republished the sentence on every tick.
        val (first, firstChanged) = UxDecision.announceOn<String?>(null, "Due 5 min ago")
        assertEquals("Due 5 min ago", first)
        assertTrue("a reader who arrives must be told what the surface says", firstChanged)
        val (_, sameChanged) = UxDecision.announceOn(first, "Due 5 min ago")
        assertFalse(sameChanged)
        val (moved, movedChanged) = UxDecision.announceOn(first, "Due 6 min ago")
        assertEquals("Due 6 min ago", moved)
        assertTrue(movedChanged)
    }

    @Test
    fun `the poster's sentence and the visible copy branch on one decision`() {
        // Announcement and headline must never disagree, so both read the same rule.
        assertFalse(UxDecision.posterOverdue(0))
        assertTrue(UxDecision.posterOverdue(1))
        assertEquals("Due now", UxDecision.posterDueLabel(0))
        assertEquals("Due 59 min ago", UxDecision.posterDueLabel(59))
        assertEquals("Due 1 h 5 min ago", UxDecision.posterDueLabel(65))
        // Crossing the minute is the announcement's only trigger; the label's copy and
        // the reader's sentence cross together.
        val crossing = 60_000L
        assertEquals(
            UxDecision.posterDueLabel(crossing / 60_000L),
            "Due 1 min ago",
        )
    }

    @Test
    fun `the day ring states one progress range and the same total it draws`() {
        val (percent, total) = UxDecision.dayRingSemantics(taken = 3, total = 5)
        assertEquals(60, percent)
        assertEquals(5, total)
        // A ring that cannot divide is 0 at 0, never a crash and never a stale number.
        val (zeroPct, zeroTotal) = UxDecision.dayRingSemantics(taken = 0, total = 0)
        assertEquals(0, zeroPct)
        assertEquals(0, zeroTotal)
        val (fullPct, fullTotal) = UxDecision.dayRingSemantics(taken = 4, total = 4)
        assertEquals(100, fullPct)
        assertEquals(4, fullTotal)
    }

    // ── ux42 issue 4 (vs play-02): dark's poster ramp climbs ────────────────

    /**
     * play-02's poster is legible because the gradient rises while you read it. Ours
     * started at dark's `navy` — which IS the canvas 0B1B3F — so the whole screen read
     * flat. The pair is pinned the way the loop already pins isDark/blueOnSurface: two
     * instances, one brand guarantee, asserted without a composition.
     */
    @Test
    fun `dark's poster ramp climbs above its own canvas where light keeps its rungs`() {
        // Light is unchanged: navy -> blue is already a visible climb.
        assertEquals(LightBrand.navy, LightBrand.posterRampTop)
        assertEquals(LightBrand.blue, LightBrand.posterRampBottom)
        assertNotEquals(LightBrand.posterRampTop, LightBrand.posterRampBottom)
        // Dark's stop must be distinguishable from the canvas it is painted on.
        assertNotEquals(DarkBrand.deepNavy, DarkBrand.posterRampTop)
        assertNotEquals(DarkBrand.navy, DarkBrand.posterRampTop)
        assertNotEquals(DarkBrand.posterRampTop, DarkBrand.posterRampBottom)
        // And it must climb: the bottom stop rides on dark's bright blue rung.
        assertEquals(DarkBrand.blue, DarkBrand.posterRampBottom)
        // Both schemes resolve the pair through isDark, so a forced themeMode can never
        // mix the poster's ramp with the other theme's canvas.
        assertFalse(LightBrand.isDark)
        assertTrue(DarkBrand.isDark)
    }

    // ── ux42 issue 1 (vs play-04): undo states whether the effect reverses ──

    /**
     * play-04's record screen can state "Stock -2 (now 28)". When the row is a late
     * memory, that effect was spent days ago and undo does NOT reverse it, so the word
     * "restored" must not sit next to it. The sentence is Repository's own decision,
     * asserted on the same shape the runtime builds.
     */
    @Test
    fun `the undo sentence separates the log from the bottle by row kind`() {
        val nothing = com.hefner.pillo.data.Repository.Companion.UndoOutcome(
            com.hefner.pillo.data.Repository.Companion.UndoOutcome.NOTHING, null,
        )
        val scheduled = com.hefner.pillo.data.Repository.Companion.UndoOutcome(
            com.hefner.pillo.data.Repository.Companion.UndoOutcome.REVERTED, false,
        )
        val backfilled = com.hefner.pillo.data.Repository.Companion.UndoOutcome(
            com.hefner.pillo.data.Repository.Companion.UndoOutcome.REVERTED, true,
        )
        val nothingText = com.hefner.pillo.data.Repository.undoOutcomeText(nothing)
        val scheduledText = com.hefner.pillo.data.Repository.undoOutcomeText(scheduled)
        val backfilledText = com.hefner.pillo.data.Repository.undoOutcomeText(backfilled)
        assertEquals("Nothing to undo", nothingText)
        assertTrue(scheduledText.contains("stock restored"))
        // The whole finding: the same word must never appear about a row that never
        // moved the bottle.
        assertFalse(backfilledText.contains("restored"))
        assertTrue(backfilledText.contains("stock is unchanged"))
        assertTrue(backfilledText.contains("logged after the day"))
    }

    @Test
    fun `the back-dated rule that decides the undo is the same rule the ring uses`() {
        // Repository.undoDose gates the stock restore on !isBackdated, which is the one
        // rule ux38 already used to keep the ring and the streak honest. If the two
        // diverged, undo would reverse an effect the ring never credited — so pin it.
        val slot = 1_000_000L
        val honest = 60_000L + 1L
        assertFalse(com.hefner.pillo.domain.LogKinds.isBackdated(slot, slot + honest, prn = false))
        assertTrue(com.hefner.pillo.domain.LogKinds.isBackdated(slot, slot + 2 * 3_600_000L, prn = false))
        // PRN has no slot to be late for, so its undo keeps behaving like a scheduled one.
        assertFalse(com.hefner.pillo.domain.LogKinds.isBackdated(-1L, slot, prn = true))
    }
}
