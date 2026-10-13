package com.hefner.pillo

import com.hefner.pillo.domain.UxDecision
import com.hefner.pillo.ui.theme.BrandHeatSelectionAlpha
import com.hefner.pillo.ui.theme.BrandSelectionWashAlpha
import com.hefner.pillo.ui.theme.DarkBrand
import com.hefner.pillo.ui.theme.LightBrand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * ux41 issue 0 + issue 3 (vs play-02 / play-03): the two claims that shipped as
 * comments. The time-picker sheet's arm decision and the brand's isDark/wash
 * guarantees are asserted here as pure reads of the same functions/constants the
 * runtime consumes. (issue 1's boot rows ride in Ux40DecisionTest; issues 2/4
 * composition tests ride in NextDosePrecedenceTest.)
 */
class Ux41DecisionTest {

    private val zone: ZoneId = ZoneId.of("UTC")

    // ── ux41 issue 0 (vs play-02): the sheet arms one frozen decision ───────

    /** 21:00 UTC on 2026-10-13, the reference moment for every row here. */
    private val ninePm: Long =
        LocalDateTime.of(2026, 10, 13, 21, 0, 0).atZone(zone).toInstant().toEpochMilli()

    private fun clockOfDay(atMillis: Long, hour: Int, minute: Int, plusDays: Long = 0): Long =
        LocalDateTime.of(2026, 10, 13, hour, minute, 0)
            .plusDays(plusDays)
            .atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `a future clock time today arms exactly that instant from one now`() {
        // 20:00 clicked at 21:00? No — 23:00 clicked at 21:00, later TODAY.
        val (at, label) = UxDecision.sheetPlan(ninePm, hour = 23, minute = 0, zone)
        assertEquals(clockOfDay(ninePm, 23, 0), at)
        assertEquals("23:00", label)
    }

    @Test
    fun `the tomorrow edge - 3 10 pm clicked at 21 00 is already past today`() {
        // play-02: the time a control arms must be readable BEFORE the tap. A past
        // clock time already rang today, so the honest read is tomorrow's same clock.
        val (at, label) = UxDecision.sheetPlan(ninePm, hour = 15, minute = 10, zone)
        assertEquals("15:10", label)
        assertEquals(clockOfDay(ninePm, 15, 10, plusDays = 1), at)
        // Strictly later than now, by construction — the plusDays(1) branch.
        assertTrue(at > ninePm)
        // 15:10 tomorrow is 18h10m out from the 21:00 it was frozen with.
        val drift = at - ninePm
        assertEquals(18 * 3_600_000L + 10 * 60_000L, drift)
    }

    @Test
    fun `the exact current clock time is not strictly future so it arms tomorrow`() {
        // 21:00 clicked at 21:00:00.000 — notAfter, so tomorrow. The one-second edge:
        // one millisecond before the clock minute is strictly future, so it is today.
        val sameTime = UxDecision.sheetPlan(ninePm, 21, 0, zone)
        assertEquals(clockOfDay(ninePm, 21, 0, plusDays = 1), sameTime.first)
        val justBefore = UxDecision.sheetPlan(ninePm - 1L, 21, 0, zone)
        assertEquals(clockOfDay(ninePm, 21, 0), justBefore.first)
    }

    @Test
    fun `the frozen decision survives ticks - recompute with a new now only follows the same rule`() {
        // The sheet is rendered/ticked off ONE now per pass; what it prints and what
        // it arms are the same pair. Recomposing at a later now with the same clock
        // target stays tomorrow's (the rule is deterministic in (now, hour, minute)).
        val first = UxDecision.sheetPlan(ninePm, 15, 10, zone)
        val tickLater = UxDecision.sheetPlan(ninePm + 30_000L, 15, 10, zone)
        assertEquals(first.first, tickLater.first) // same tomorrow instant: drift was ONE day ago
        // A future target recomputed later still lands on the same instant — this is
        // what makes the printed time readable before the tap.
        val future1 = UxDecision.sheetPlan(ninePm, 23, 0, zone)
        val future2 = UxDecision.sheetPlan(ninePm + 30_000L, 23, 0, zone)
        assertEquals(future1.first, future2.first)
    }

    @Test
    fun `sheet label and ladder label are the same shape of decision`() {
        // Both controls answer (now) -> (at, label) once. The ladder's label is a
        // duration; the sheet's is a clock — but both are frozen per pass and armed
        // verbatim, which is the shared guarantee play-02 demands of one moment.
        val chip = UxDecision.planLadder(listOf(30), snoozeDefault = 10, nowMillis = ninePm)
        assertEquals(ninePm + 10 * 60_000L, chip.first().at)
        val (at, _) = UxDecision.sheetPlan(ninePm, 21, 30, zone)
        assertEquals(ninePm + 30 * 60_000L, at)
    }

    // ── ux41 issue 3 (vs play-03): brand guarantees, asserted not commented ─

    /**
     * ux42 issue 0 (vs play-03/04): the wash claim, stated honestly. Selection INSIDE A
     * CARD is one wash read by exactly three consumer sites — the nav pill, MedEdit's
     * selected preset row, and Home's DUE/stepped-away wash (+ the same wash the Undo-
     * revealed chip wears). The calendar's selected day is NOT one of them: it is an
     * intensity grid where 0.16f vanishes behind the heat circle, so it owns the named
     * second rung (BrandHeatSelectionAlpha) and CalendarScreen reads brandHeatSelection().
     * Before ux42 this comment claimed four consumers of one number while a fifth alpha
     * (0.55f) lived unowned in CalendarScreen — the same class of bug ux41 deleted the
     * sheet's live-derived epoch for. Both rungs are brand values, both schemes resolve
     * both through isDark, and no consumer site hand-writes either.
     */
    @Test
    fun `selection is one wash on card surfaces and one named rung on the heat grid`() {
        assertEquals(0.16f, BrandSelectionWashAlpha, 0f)
        assertEquals(BrandSelectionWashAlpha, LightBrand.selectionWashAlpha, 0f)
        assertEquals(BrandSelectionWashAlpha, DarkBrand.selectionWashAlpha, 0f)
        // The heat grid's selection is a documented SECOND rung, not a fifth opinion.
        assertEquals(0.55f, BrandHeatSelectionAlpha, 0f)
        assertEquals(BrandHeatSelectionAlpha, LightBrand.heatSelectionAlpha, 0f)
        assertEquals(BrandHeatSelectionAlpha, DarkBrand.heatSelectionAlpha, 0f)
        // And the two rungs are distinct on purpose: a 0.16 wash behind a 0.45/0.75/1.0
        // heat circle is invisible, which is the decision, not an oversight.
        assertNotEquals(BrandSelectionWashAlpha, BrandHeatSelectionAlpha, 0f)
    }

    /**
     * The two schemes' brand instances. `LightBrand isDark=false / DarkBrand isDark=true`
     * is what PilloTheme guarantees (it provides `if (dark) DarkBrand else LightBrand`),
     * and every wash/hairline consumer branches on it — asserted without reflection.
     */
    @Test
    fun `the two brands differ on isDark so every wash resolves through the theme mode`() {
        assertFalse(LightBrand.isDark)
        assertTrue(DarkBrand.isDark)
        // The wash ink is the legible rung, per scheme: light's IS `blue` itself
        // (ux40 issue 3), dark's is a genuinely distinct pale ink. This is the brand
        // guarantee the tests had been told existed — pin both values.
        assertEquals(LightBrand.blue, LightBrand.blueOnSurface)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFA9C3FF), DarkBrand.blueOnSurface)
        assertNotEquals(LightBrand.blueOnSurface, DarkBrand.blueOnSurface)
        assertNotEquals(DarkBrand.blue, DarkBrand.blueOnSurface)
        // isDark is the flag every wash + hairline resolution flows through, and the
        // navy canvas differs per scheme, so a forced themeMode cannot cross the ramps.
        assertEquals(androidx.compose.ui.graphics.Color(0xFF16337E), LightBrand.deepNavy)
    }

}
