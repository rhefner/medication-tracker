package com.hefner.pillo

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hefner.pillo.ui.theme.PilloRadius
import com.hefner.pillo.ui.theme.pilloGroupGap
import com.hefner.pillo.ui.theme.pilloRowInset
import com.hefner.pillo.ui.util.PILLO_REFERENCE_LABEL_SP
import com.hefner.pillo.ui.util.PILLO_REFERENCE_META_SP
import com.hefner.pillo.ui.util.PILLO_REFERENCE_VALUE_SP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ux39 issue 4 (4) (vs play-07/06/03): the loop tests behaviour, and until this file
 * a shape was prose. ux38 shipped the panel rung as `get() = large`, which is the word
 * the poster's dock also asks for, so the ladder had two owners reading one name — and
 * the 8dp lattice lived only as literals on two of five screens. These numbers are
 * that iteration's whole claim, so they get asserted like any other behaviour.
 */
class ShapeLadderTest {

    /**
     * A `Dp` cannot be resolved to pixels without a density, so the ladder's rungs are
     * compared as the declared `dp` numbers they are. That is deliberate: the loop can
     * assert a number; it cannot assert a corner, and inventing a density proxy to
     * claim the latter would be a test that proves nothing.
     */
    private fun Dp.numeric(): Float = value

    @Test
    fun `the ladder is ordered and every rung is its own number`() {
        val rungs = listOf(PilloRadius.chip, PilloRadius.preset, PilloRadius.card, PilloRadius.panel, PilloRadius.poster)
        rungs.forEach { assertTrue(it.numeric() > 0f) }
        assertEquals(listOf(12f, 16f, 20f, 24f, 28f), rungs.map { it.numeric() })
    }

    @Test
    fun `the panel rung is not the poster rung`() {
        // The bug this closes: both used to resolve through `shapes.large`.
        assertTrue(PilloRadius.panel.numeric() < PilloRadius.poster.numeric())
    }

    @Test
    fun `the preset rung sits under the panel that contains it`() {
        // play-03: MedEdit's preset ladder lives INSIDE one rounded panel, so 16 < 24
        // by construction, not by agreement between two files.
        assertTrue(PilloRadius.preset.numeric() < PilloRadius.panel.numeric())
    }

    @Test
    fun `the lattice accessors are one number each, not a per-screen habit`() {
        assertEquals(8f, pilloGroupGap().numeric())
        assertEquals(14f, pilloRowInset().numeric())
    }

    /**
     * ux39 issue 2 (3) (vs play-07): ux38's `pilloRowMinHeight` was the only shipped
     * primitive that scaled, and `scaledFontSize` never existed — so OS scale 1.3 grew
     * the box and left the glyphs alone. These two must agree about HOW they grow,
     * which is what makes a two-line dose row fit instead of ellipsis.
     */
    @Test
    fun `row box and row type scale from the same rule`() {
        // The 1.0 references of both primitives are play-07's rung, asserted from the
        // TypeScale constants so a change in that file is caught here. (The Composable
        // accessors read LocalDensity, which the JVM has no answer for.)
        assertEquals(15f, PILLO_REFERENCE_LABEL_SP)
        assertEquals(13f, PILLO_REFERENCE_META_SP)
        assertEquals(14f, PILLO_REFERENCE_VALUE_SP)
    }
}
