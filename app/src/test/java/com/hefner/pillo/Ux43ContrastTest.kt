package com.hefner.pillo

import androidx.compose.ui.graphics.Color
import com.hefner.pillo.ui.theme.DarkBrand
import com.hefner.pillo.ui.theme.LightBrand
import com.hefner.pillo.ui.theme.PilloBrand
import com.hefner.pillo.ui.theme.PosterInkMuted
import com.hefner.pillo.ui.theme.PosterInkStrong
import com.hefner.pillo.ui.theme.contrastRatio
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ux43 issue 3 (vs play-02): contrast as a MEASUREMENT, not an assertion.
 *
 * The loop spent ux36-ux38 choosing dark rungs and never measured one; the sole AA
 * statement in the app was a comment at HeroEmptyState, and play-02's poster — the
 * reference's one high-contrast moment — was the concrete case. This is the move
 * ShapeLadderTest made for the shape ladder: the brand's own claim becomes a function the
 * suite runs against BOTH brand instances, so a poster/ramp change without a valid ink
 * pair is a test failure instead of a review finding.
 *
 * The pass also measured the two things that were prose before:
 *  - dark's `posterRampBottom` was 6E93FF (ux42 issue 4 moved it there to make the ramp
 *    climb) and white on it is 2.88:1 — the poster's own 13-14sp details sat below AA on
 *    dark's brightest stop. The stop is 6E5CE8 now: still a 2.53:1 climb off the top stop,
 *    and 4.82:1 for the poster's ink.
 *  - `posterMute` was white-at-0.8, i.e. strictly LESS contrast than plain white over the
 *    same colour. The rung is the poster's ink now, so the pair asserted here is the pair
 *    that paints.
 */
/**
 * The light scheme's own canvas (LightColors.background), so the ink claim is measured
 * against what a light-scheme device actually paints behind the ink.
 */
private val LightCanvas = Color(0xFFFBFDF8)

class Ux43ContrastTest {

    /** WCAG 2.1 AA for normal text — the poster's small print rides this bar. */
    private val AA = 4.5

    @Test
    fun `the helper's arithmetic is a known fact`() {
        val white = PosterInkStrong
        assertTrue(contrastRatio(white, white) in 0.99..1.01)
        assertTrue(contrastRatio(white, Color.Black) > 20.0)
        assertTrue(Math.abs(contrastRatio(white, Color.Black) - contrastRatio(Color.Black, white)) < 1e-9)
    }

    @Test
    fun `the poster's ink clears AA on both stops of both ramps`() {
        for (brand in listOf(LightBrand, DarkBrand)) {
            val who = if (brand.isDark) "dark" else "light"
            val (top, bottom) = pair(brand, PosterInkStrong)
            assertTrue("$who strong ink vs top stop $top", top >= AA)
            assertTrue("$who strong ink vs bottom stop $bottom", bottom >= AA)
        }
    }

    @Test
    fun `the muted poster ink clears AA too - it is the poster's own ink`() {
        for (brand in listOf(LightBrand, DarkBrand)) {
            val who = if (brand.isDark) "dark" else "light"
            val (top, bottom) = pair(brand, PosterInkMuted)
            assertTrue("$who muted ink vs top stop $top", top >= AA)
            assertTrue("$who muted ink vs bottom stop $bottom", bottom >= AA)
        }
    }

    @Test
    fun `a dark ramp stop that fails AA for the poster ink is a test failure`() {
        // The guard the review asked for: a poster/ramp change WITHOUT a valid ink pair
        // fails here. Dark's old bottom stop is the worked example — 2.88:1, asserted as
        // below the brand's own bar so nobody re-regresses it into the poster.
        val ux42Stop = Color(0xFF6E93FF)
        assertTrue("ux42's bottom stop was below AA", contrastRatio(ux42Stop, PosterInkStrong) < AA)
        // And the shipped stop is above it, so the ramp still climbs.
        assertTrue(contrastRatio(DarkBrand.posterRampBottom, PosterInkStrong) >= AA)
        assertTrue(contrastRatio(DarkBrand.posterRampBottom, DarkBrand.posterRampTop) > 1.5)
    }

    @Test
    fun `blue ink is legible on the brand's own canvas`() {
        // ux37 issue 1's claim, measured rather than asserted: the bright brand BLUE is a
        // fill, `blueOnSurface` is what ink reads as, on the navy canvas the brand itself
        // paints (ux36 issue 1).
        // ux37 issue 1's claim, measured rather than asserted. The canvas is what the
        // brand paints in EACH scheme (ux36 issue 1): dark's is the navy canvas, light's is
        // the near-white FBFDF8 scheme background — light's `blueOnSurface` IS its `blue`
        // by ux40's decision, so ink-on-canvas in light means ink on the light canvas, not
        // ink on the poster's navy.
        val inkOnCanvas = contrastRatio(DarkBrand.blueOnSurface, DarkBrand.deepNavy)
        val brightOnCanvas = contrastRatio(DarkBrand.blue, DarkBrand.deepNavy)
        assertTrue("dark ink must clear AA on the canvas it inks", inkOnCanvas >= AA)
        assertTrue("dark fill and ink are different rungs", inkOnCanvas > brightOnCanvas)
        assertTrue(
            "light ink must clear AA on the light canvas",
            contrastRatio(LightBrand.blueOnSurface, LightCanvas) >= AA,
        )
    }

    @Test
    fun `the yellow emphasis value clears AA on the canvas it inks - both schemes`() {
        // ux44 (accessibility finding: yellowOnSurface 3.18:1 light / muted ink 2.85:1).
        // ux36 issue 1 made `yellowOnSurface` the app's one yellow-for-VALUES-on-a-surface
        // rung and stated the bar it had to clear; nobody measured it. The claim is only
        // true per scheme if the rung is checked per scheme, against the canvas that
        // scheme actually paints (ux36 issue 1: dark's canvas is brand navy, light's is
        // the near-white scheme background).
        //
        // What the finding's dark half is really about, measured here rather than
        // assumed: dark's poster ramp CLIMBS to 0xFF556ED6, so both white and dark's pale
        // poster yellow read ~2.85:1 on that one stop. That is why `yellowOnSurface`
        // resolves to a legible value-ink in dark (the two-rung rule blueOnSurface already
        // ships, ux37 issue 1) instead of the poster yellow.
        for (brand in listOf(LightBrand, DarkBrand)) {
            val who = if (brand.isDark) "dark" else "light"
            val canvas = if (brand.isDark) brand.deepNavy else LightCanvas
            assertTrue("$who yellowOnSurface vs its canvas", contrastRatio(brand.yellowOnSurface, canvas) >= AA)
        }
        assertTrue(
            "light's yellow value stays a value-ink, never the poster's pale yellow",
            contrastRatio(LightBrand.yellowOnSurface, LightCanvas) >
                contrastRatio(LightBrand.yellow, LightCanvas),
        )
    }

    @Test
    fun `the poster's muted ink is brand-owned so the light scheme cannot fall back to white`() {
        // ux44 (accessibility finding: poster muted ink 2.85:1). ux43 fixed this by
        // rewriting one global value and leaving the caller's `Color.White` fallback
        // untouched — a fix that could not be re-broken, but also could not be re-checked
        // per scheme. The rung now rides each brand instance, so a light poster reading
        // the brand gets the same ink the test measures.
        for (brand in listOf(LightBrand, DarkBrand)) {
            val who = if (brand.isDark) "dark" else "light"
            val (top, bottom) = pair(brand, brand.posterMutedInk)
            assertTrue("$who muted ink vs top stop $top", top >= AA)
            assertTrue("$who muted ink vs bottom stop $bottom", bottom >= AA)
            assertTrue(
                "$who muted ink is a distinct rung, not the same object as the accent",
                brand.posterMutedInk != brand.yellow,
            )
        }
    }

    private fun pair(brand: PilloBrand, ink: Color): Pair<Double, Double> =
        contrastRatio(brand.posterRampTop, ink) to contrastRatio(brand.posterRampBottom, ink)
}
