package com.hefner.pillo

import com.hefner.pillo.data.Repository
import com.hefner.pillo.domain.UxDecision
import com.hefner.pillo.ui.theme.BrandHeatLabels
import com.hefner.pillo.ui.theme.BrandHeatSelectionAlpha
import com.hefner.pillo.ui.theme.BrandHeatRamp
import com.hefner.pillo.ui.theme.DarkBrand
import com.hefner.pillo.ui.theme.LightBrand
import com.hefner.pillo.ui.theme.PosterInkMuted
import com.hefner.pillo.ui.theme.PosterInkStrong
import com.hefner.pillo.ui.theme.brandHeatInkOn
import com.hefner.pillo.ui.theme.heatStep
import com.hefner.pillo.ui.theme.posterInkAA
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * ux43 — the closing pass (docs/iter43-review.json, taper verdict).
 *
 * The reviewer's verdict: every residual is the same shape — a guarantee stated in prose
 * with the shipped seam one file away. So each row below reads the owner the fix field
 * named, not a stand-in. One row per asserted fact, on the Ux42DecisionTest pattern.
 *
 * The announcement and dialog lenses also need an instrumented layer (Compose semantics
 * is device behaviour) — `app/src/androidTest` is that layer. These rows still say
 * something true about both seams without a device.
 */
class Ux43DecisionTest {

    private val now = 1_700_000_000_000L

    // ── issue 0 (med): the announcement seam — one owner per asserted fact ──

    @Test
    fun `announceOn carries the arrive-once rule so no caller needs an OR`() {
        // ux42 shipped the rule as a comment and left `changed` unable to flag the first
        // read, so both consumers folded the null case back in with an OR — which made
        // every tick republish the sentence. The rule is now the function.
        val (v1, c1) = UxDecision.announceOn<String?>(null, "Aspirin is due now - ringing - due 08:00")
        assertTrue("a reader who arrives must be told", c1)
        val (v2, c2) = UxDecision.announceOn(v1, "Aspirin is due now - ringing - due 08:00")
        assertFalse("a no-op tick writes a byte-identical sentence", c2)
        val (v3, c3) = UxDecision.announceOn(v2, "Aspirin is waiting - due 08:00")
        assertTrue("the crossing speaks", c3)
        assertNotEquals(v2, v3)
    }

    @Test
    fun `the poster sentence names the scheduled time the poster also renders`() {
        // Before this the sentence carried name + state only, so an arrive-and-hear
        // reading got "Aspirin is waiting - Due 5 min ago" beside a 30sp clock.
        assertEquals("Aspirin is waiting - due 08:00", UxDecision.posterAnnouncement("Aspirin", "08:00", 5))
        assertEquals(
            "Aspirin is due now - ringing - due 08:00",
            UxDecision.posterAnnouncement("Aspirin", "08:00", 0),
        )
        // The state word is the same decision the headline draws (ux42), so copy and
        // announcement cannot disagree about urgency.
        assertTrue(UxDecision.posterOverdue(5))
        assertFalse(UxDecision.posterOverdue(0))
        // The scheduled time survives every crossing.
        for (m in longArrayOf(1, 30, 61, 1440)) {
            assertTrue(UxDecision.posterAnnouncement("A", "07:15", m).contains("07:15"))
        }
    }

    // ── issue 1 (low): the heat ramp + its ink switch, brand-owned ──

    @Test
    fun `both brand instances own the same heat ramp`() {
        // The pattern ux42 applied to the SELECTION rung: two instances, one number.
        assertEquals(listOf(0f, 0.15f, 0.45f, 0.75f, 1f), BrandHeatRamp)
        assertEquals(BrandHeatRamp, LightBrand.heatRamp)
        assertEquals(BrandHeatRamp, DarkBrand.heatRamp)
        // play-04's four legend captions, owned next to the alphas they describe.
        assertEquals(listOf("0%", "50%", "99%", "100%"), BrandHeatLabels)
        assertEquals(5, BrandHeatRamp.size)
        // The ramp's own steps are ordered — an intensity ladder that is not monotonic is
        // not a ladder. (The SELECTION rung is a separate, deliberately different number:
        // ux42's Ux41DecisionTest owns that assertion.)
        assertTrue(BrandHeatRamp == BrandHeatRamp.sorted())
        assertNotEquals(BrandHeatSelectionAlpha, BrandHeatRamp[1])
    }

    @Test
    fun `the heat step is one mapping so cell and legend cannot drift`() {
        assertEquals(0f, heatStep(0, 4))
        assertEquals(0f, heatStep(0, 0))
        // 1 of 4 is 25%: under .5 -> the .15 rung.
        assertEquals(0.15f, heatStep(1, 4))
        // 2 of 4 is exactly .5 -> the >= .5 rung.
        assertEquals(0.45f, heatStep(2, 4))
        // 3 of 4 is 75% -> still the .45 rung; .75 is reserved for > .99.
        assertEquals(0.45f, heatStep(3, 4))
        assertEquals(1f, heatStep(4, 4))
        // The .75 rung is "almost covered" — the legend's 99% caption. Honest boundary:
        // heatStep(1,1) is a FULL day (taken >= total -> 1f), and the >.99 guard exists for
        // long days whose ratio is strictly under 1 but rounds to 1 in Float. Neither of
        // those paths is reachable on this ladder's small integers; what is reachable is
        // monotonicity (below). The claim lives here, not in a rounded row.
        assertEquals(1f, heatStep(1, 1))
        // 2/100 rounds to 0.02 in Float, so it is an unremarkable 15% day.
        assertEquals(0.15f, heatStep(2, 100))
        // The long-day guard: 100/101 is under one but strictly > .99, so it reads the
        // .75 "almost covered" rung the legend prints as 99%.
        assertEquals(0.75f, heatStep(100, 101))
        // A 30% day is the .15 rung, not a rounding artifact of the 4-step ladder.
        assertEquals(0.15f, heatStep(30, 100))
        // Every step the mapping can return IS a member of the owned ramp.
        for (t in listOf(0 to 0, 1 to 4, 2 to 4, 3 to 4, 4 to 4, 99 to 100, 50 to 100)) {
            assertTrue(BrandHeatRamp.contains(heatStep(t.first, t.second)))
        }
    }

    @Test
    fun `the numeral's ink switch is a brand predicate`() {
        assertFalse(brandHeatInkOn(0f))
        assertFalse(brandHeatInkOn(0.45f))
        assertTrue(brandHeatInkOn(0.75f))
        assertTrue(brandHeatInkOn(1f))
    }

    // ── issue 2 (med): undo reach + one log window number ──

    @Test
    fun `undo is offered on one reach rule across the three surfaces`() {
        val today = LocalDate.of(2026, 10, 13)
        assertTrue(UxDecision.undoOffered(today, today))
        // Yesterday and a month ago: History gates it, Home only ever draws today's
        // buckets, and the calendar — which offered it for ANY day in a 365-day grid —
        // now reads the same predicate. A past-month undo is a silent delete, not a
        // reversible write, and the Back-dated chip beside it already says so.
        assertFalse(UxDecision.undoOffered(today.minusDays(1), today))
        assertFalse(UxDecision.undoOffered(today.minusDays(31), today))
        assertFalse(UxDecision.undoOffered(today.plusDays(1), today))
    }

    @Test
    fun `the undo sentence is still the one the write owns`() {
        // ux42's owner, re-asserted because ux43 moved the REACH next to it.
        assertEquals("Nothing to undo", Repository.undoOutcomeText(com.hefner.pillo.data.Repository.Companion.UndoOutcome(0, null)))
        assertEquals(
            "Entry reverted - stock restored",
            Repository.undoOutcomeText(com.hefner.pillo.data.Repository.Companion.UndoOutcome(1, false)),
        )
        assertEquals(
            "Entry reverted - stock is unchanged (that take was logged after the day)",
            Repository.undoOutcomeText(com.hefner.pillo.data.Repository.Companion.UndoOutcome(1, true)),
        )
    }

    @Test
    fun `the log window is one number the three readers share`() {
        assertEquals(90L, UxDecision.LOG_WINDOW_DAYS)
        assertEquals(UxDecision.LOG_WINDOW_DAYS * 24L * 60L * 60L * 1000L, UxDecision.LOG_WINDOW_MILLIS)
        // The past-dose sheet's reach, History's stream and the calendar's heat all read
        // this owner; the 90L / 365L literals the review counted are gone.
        assertEquals(
            UxDecision.LOG_WINDOW_DAYS,
            UxDecision.LOG_WINDOW_MILLIS / (24L * 60L * 60L * 1000L),
        )
    }

    // ── issue 4 (low): the lit rung is decided once per arming session ──

    @Test
    fun `a plan armed at X is still lit at tick N against the ARMED epoch`() {
        val armed = UxDecision.planLadder(listOf(30), snoozeDefault = 10, nowMillis = now).first { it.minutes == 30 }
        val record = armed.at
        repeat(10) { tick ->
            val tickNow = now + tick * UxDecision.TICK_EVERY_MILLIS
            val rebuilt = UxDecision.planLadder(listOf(30), snoozeDefault = 10, nowMillis = tickNow)
                .first { it.minutes == 30 }
            // The poster's lit test compares the RECORD to the ladder it renders. The
            // Activity builds that ladder ONCE per ringing session now, so the chip the
            // user answered stays lit for the whole life of the ring.
            assertTrue(rebuilt.isTheArmedChoice(record, record))
            // If a ladder WERE rebuilt per tick its own epoch would drift off the record
            // — which is exactly the failure ux42's tolerance used to excuse. Asserted so
            // the equality's premise cannot silently return.
            if (tick > 0) assertNotEquals(record, rebuilt.at)
        }
        assertTrue(UxDecision.ladderArmedOnce())
        // ux40's documented seam survives, asserted standalone (not as the lit test).
        assertTrue(armed.isSelectedAgainst(record))
    }

    // ── issue 3 (low): contrast is a measurement — see Ux43ContrastTest ──
    // ── issue 5 (low): the dialog contract — see Ux43InstrumentedTest ──────
}
