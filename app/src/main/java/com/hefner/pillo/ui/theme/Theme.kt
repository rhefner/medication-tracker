package com.hefner.pillo.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * ux35 F0 (vs play-01/02/04): the poster ramp that ux33/ux34 only ever rendered
 * in the alarm and the hero empty states — deep royal navy 0xFF16337E ramping to
 * bright royal blue 0xFF2E5BE6 with a yellow emphasis accent — is promoted here
 * into first-class tokens so every everyday surface (primary actions, selection,
 * progress, calendar heat) carries the same navy/yellow/blue voice. Green stays
 * the semantic "taken" hue (primary/success); the ramp rides above it via
 * [PilloBrand].
 *
 * ux36 issue 1 (vs play-01/02/04/07): the ramp is now a DEPENDENCY, not a
 * decoration — the dark canvas/surface/surfaceVariant are brand navy, calendar
 * adherence heat is brand blue in both schemes, the nav selection pill is brand
 * blue, and every everyday surface gets its one yellow-emphasis moment through
 * [PilloBrand.yellowOnSurface] (SectionHeader's value). The poster surfaces
 * (hero wash, alarm) keep reading the poster [PilloBrand.yellow].
 */
val BrandNavy = Color(0xFF16337E)
val BrandBlue = Color(0xFF2E5BE6)

/** Yellow emphasis accent, light theme (matches the HeroEmptyState emphasis ink). */
val BrandYellowLight = Color(0xFFFFE45C)

/**
 * ux36 issue 1 (vs play-07's yellow emphasis headline): a yellow used as a VALUE
 * on an ordinary surface has to stay legible, and the poster's pale 0xFFFFE45C is
 * ~1.4:1 on white. So everyday surfaces wear this deeper gold, while the poster's
 * own yellow (on navy) stays 0xFFFFE45C / 0xFFFFE082.
 */
val BrandYellowOnSurfaceLight = Color(0xFFB8860B)
val BrandYellowOnSurfaceDark = Color(0xFFFFD54F)

/** Yellow emphasis accent, dark theme (matches the HeroEmptyState emphasis ink). */
val BrandYellowDark = Color(0xFFFFE082)

// ux35 F0: the light scheme's own royal-blue values. The dark scheme keeps its
// green Material You voice per the spec ("keep green Material You only where
// Pillo is green"); these literals are the source of truth, not the scheme.
private val LightBrandBlue = Color(0xFF1C3CA0)
private val LightBrandBlueContainer = Color(0xFFDCE4FF)
private val LightBrandBlueOnContainer = Color(0xFF08165C)
private val LightBrandNavy = BrandNavy

val primaryDark = Color(0xFF7FDB6F)
val errorContainerDark = Color(0xFF93000A)
val backgroundDark = Color(0xFF0F1115)
val surfaceDark = Color(0xFF171A1F)
val surfaceVariantDark = Color(0xFF252A31)
val primaryContainerDark = Color(0xFF005300)
val onSurfaceDark = Color(0xFFE2E2E9)
val onSurfaceVariantDark = Color(0xFFC0C7CE)

// ux37 issue 1 (vs play-04): dark had NO blue container at all — `secondaryContainer`
// appeared only in the light scheme (old :102), so every consumer of that selection
// slot fell back to nothing and the dark day-disc / selection wash read as grey.
// This is the dark rung of the light scheme's LightBrandBlueContainer pair, so the
// today disc and the selected-day wash are BLUE on both schemes.
private val DarkBrandBlueContainer = Color(0xFF1B2E5E)
private val DarkBrandBlueOnContainer = Color(0xFFDCE4FF)

// ux36 issue 1 (vs play-01/02/04): these three are the brand-navy canvas — the
// previous grey-black (0F1115 / 171A1F / 252A31) had zero navy on it. Semantic
// hues (green primary, error, tertiary) are untouched; see [DarkColors].
private val DarkBrandBackground = Color(0xFF0B1B3F)
private val DarkBrandSurface = Color(0xFF121C33)
private val DarkBrandSurfaceVariant = Color(0xFF1B2540)

private val DarkColors = darkColorScheme(
    primary = primaryDark,
    onPrimary = Color(0xFF003909),
    primaryContainer = primaryContainerDark,
    onPrimaryContainer = Color(0xFF97F799),
    // ux37 issue 1 (vs play-04): dark ships no blue surface slot, so the today disc
    // and selection washes (CalendarScreen's day circles) had nothing blue to read.
    // Green stays the "taken" semantic on `secondary`/`secondaryContainer` — that
    // rule is what lets blue mean "you are here / adherence" in BOTH schemes. The
    // brand blue itself is consumed from [PilloBrand] for ink/rings/washes.
    secondaryContainer = DarkBrandBlueContainer,
    onSecondaryContainer = DarkBrandBlueOnContainer,
    errorContainer = errorContainerDark,
    onErrorContainer = Color(0xFFFFB4AB),
    background = DarkBrandBackground,
    onBackground = onSurfaceDark,
    surface = DarkBrandSurface,
    onSurface = onSurfaceDark,
    surfaceVariant = DarkBrandSurfaceVariant,
    onSurfaceVariant = onSurfaceVariantDark,
    outline = Color(0xFF8A9189),
)

private val LightColors = lightColorScheme(
    // ux35 F0 (vs play-02/04): everyday primary actions / selection / progress /
    // links wear the poster's royal blue instead of the green Material default.
    // Green (the "taken" semantic) moves to secondary/secondaryContainer.
    primary = LightBrandBlue,
    onPrimary = Color.White,
    primaryContainer = LightBrandBlueContainer,
    onPrimaryContainer = LightBrandBlueOnContainer,
    secondary = Color(0xFF1F6D33),
    secondaryContainer = Color(0xFFB7F0B4),
    onSecondaryContainer = Color(0xFF00210A),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFFBFDF8),
    onBackground = Color(0xFF191C1A),
    surface = Color(0xFFFBFDF8),
    onSurface = Color(0xFF191C1A),
    surfaceVariant = Color(0xFFDDE5DA),
    onSurfaceVariant = Color(0xFF414941),
    outline = Color(0xFF717970),
)

/**
 * ux37 issue 1 (vs play-02/04): a brand blue that is legible as INK on its own
 * canvas. play-02/04 show selection ink reading bright blue over navy, but the
 * bright-end brand blue is ~1.6:1 on the dark navy canvas (and 8.6:1 in light),
 * so "read pilloBrand().blue for selection" would ship invisible Due-chip ink and
 * a faint ring on exactly the dark theme this pass is about.
 *
 * ux40 issue 3 (1) (vs play-03): the LIGHT rung is deleted, and the honest reason is
 * arithmetic. `LightBrandBlueInk` WAS `LightBrandBlue` (both 0xFF1C3CA0) — a comment
 * claiming two rungs that were one value, and the app's stated guarantee ("bright for
 * fills, legible for ink") was only ever true in dark. play-03's rule is that selection
 * is ONE treatment, consistent across the list, so light reads `blue` for ink: one
 * value, and the guarantee is now true instead of documented. Dark keeps its rung,
 * because there 0x6E93FF really is 1.6:1 on 0x0B1B3F and 0xA9C3FF is what is legible.
 */
private val DarkBrandBlueInk = Color(0xFFA9C3FF)

/**
 * Brand ramp tokens resolved per color scheme. The alarm (audited-decorative) and
 * the hero gradient read their blues/yellows from here so the poster ramp has
 * exactly one source (ux35 F0: replace the 0xFF hardcodes with shared tokens).
 *
 * ux36 issue 2 (vs play-02/05/08): [isDark] is supplied by the provider, not read
 * off the OS, so a poster that branches on it can never pick the other theme's
 * ramp when Settings forces a mode — wash selection is theme-mode-safe by
 * construction, and AlarmActivity/anything inside PilloTheme inherits that.
 *
 * ux36 issue 1 (vs play-07): [yellowOnSurface] is the yellow for values sitting on
 * a plain surface. The poster yellow is pale by design (it glows on navy) and would
 * be unreadable on white, so the emphasis vocabulary has two rungs off one token.
 *
 * ux37 issue 1 (vs play-02/04): [blueOnSurface] is the same two-rung rule for the
 * brand's own blue — bright for fills/washes/heat, legible for selection/progress
 * ink on the canvas the poster ramp itself paints.
 */
data class PilloBrand(
    /** Deep end of the poster ramp — the navy canvas. */
    val navy: Color,
    /** Bright end of the poster ramp — selection / adherence / actions. */
    val blue: Color,
    /** Yellow emphasis accent. */
    val yellow: Color,
    /** Dark ink worn ON the yellow accent. */
    val yellowInk: Color,
    /** Dark end of the dark-theme hero wash (deep navy -> [navy]). */
    val deepNavy: Color,
    /**
     * ux42 issue 4 (vs play-02): the poster's own two-stop ramp, owned by the brand
     * instead of derived on-screen from [navy]. play-02's poster is legible BECAUSE
     * its gradient climbs the blue ramp while you read it; ours painted navy-to-blue
     * across a short alpha span, so in dark the whole poster read as flat navy and
     * the urgency that IS the screen was hidden. Dark's [posterRampBottom] therefore
     * climbs ABOVE [navy] rather than starting from it. The poster reads this pair
     * directly (`AlarmActivity`'s `posterTop`/`posterBottom`) and nothing else does —
     * this is the screen's most legible moment, not an everyday surface token.
     */
    val posterRampTop: Color = blue,
    /** Bright end of the poster ramp (the bottom stop in a vertical top->bottom paint). */
    val posterRampBottom: Color = blue,
    /**
     * Which scheme the ramp resolves to. Resolved from the theme's own
     * themeMode (see [PilloTheme]), so consumers branch on THIS and never on
     * `isSystemInDarkTheme()`.
     */
    val isDark: Boolean = false,
    /** Yellow for emphasis VALUES on ordinary (non-poster) surfaces. */
    val yellowOnSurface: Color = yellow,
    /**
     * Legible brand blue for INK: selection, progress, metric values.
     *
     * ux40 issue 3 (1): in LIGHT this resolves to [blue] itself — the two rungs were
     * one value there; dark's is genuinely distinct for contrast. One rule per scheme,
     * documented rather than asserted.
     */
    val blueOnSurface: Color = blue,
    /**
     * ux40 issue 3 (3) (vs play-03): SELECTION is one wash, everywhere. play-03 says the
     * preset ladder's selection is one treatment consistent across the list; ours shipped
     * two documented alphas for it (nav pill 0.22, selected preset 0.12) plus two more
     * consumers that had their own opinions. One brand-relative number, four consumers,
     * asserted in PilloBrandGuaranteesTest (ux41 issue 3): the alpha constant
     * and both instances' wash resolution — no longer prose pinned to the wrong file.
     */
    val selectionWashAlpha: Float = 1f,
    /**
     * ux42 issue 0 (vs play-04): the SELECTION rung for a COLOUR-INTENSITY surface.
     *
     * play-03 and play-04 describe two different grammars and both are legitimate:
     * selection inside a white card is one wash (see [selectionWashAlpha]), selection
     * on a heat grid is a day you can see through. The 0.16f wash is invisible behind
     * a heat circle, so the calendar's selected day owns this documented second rung
     * (`BrandHeatSelectionAlpha`) and reads it through [brandHeatSelection] — the same
     * brand-relative pattern, a different number, named instead of hand-written.
     */
    val heatSelectionAlpha: Float = 1f,
)

/**
 * ux41 issue 3 (vs play-03): the two instances are internal-named so
 * `PilloBrandGuaranteesTest` can pin them without a composition. They stay private-
 * val-level otherwise: only the brand accessors (`pilloBrand()` / `pilloHairline()`)
 * reach screens, and this keeps the two-rung guarantee testable rather than a comment.
 */
/**
 * ux42 issue 4 (vs play-02): dark's poster stops, named here because they are brand
 * rungs rather than chrome. [DarkPosterRampTop] is one step above the canvas navy
 * (DarkBrandBackground = 0B1B3F) so the gradient's first stop is distinguishable from
 * the background it sits on; [DarkPosterRampBottom] is dark's own bright blue rung.
 * Light resolves these to its `navy`/`blue` pair, so only dark changes (see DarkBrand).
 */
private val DarkPosterRampTop = Color(0xFF16326F)
private val DarkPosterRampBottom = Color(0xFF6E93FF)

internal val LightBrand = PilloBrand(
    navy = LightBrandNavy,
    blue = LightBrandBlue,
    yellow = BrandYellowLight,
    yellowInk = Color(0xFF4E3D00),
    deepNavy = BrandNavy,
    yellowOnSurface = BrandYellowOnSurfaceLight,
    // ux40 issue 3 (1): light has no separate ink rung — it IS `blue` (see above).
    blueOnSurface = LightBrandBlue,
    // ux42 issue 4: light's navy->blue pair is already a visible climb, so it keeps
    // the two rungs it shipped with — the new tokens resolve to the same values.
    posterRampTop = LightBrandNavy,
    posterRampBottom = LightBrandBlue,
    heatSelectionAlpha = BrandHeatSelectionAlpha,
    isDark = false,
    selectionWashAlpha = BrandSelectionWashAlpha,
)

internal val DarkBrand = PilloBrand(
    // ux36 issue 1: dark's canvas/surface now ride the ramp too (DarkColors'
    // background/surface read the same literals as [deepNavy]/navy below), while
    // the semantic hues stay the Material You green scheme per spec.
    navy = BrandNavy,
    blue = Color(0xFF6E93FF),
    yellow = BrandYellowDark,
    yellowInk = Color(0xFF3B3000),
    deepNavy = Color(0xFF0B1B3F),
    yellowOnSurface = BrandYellowOnSurfaceDark,
    blueOnSurface = DarkBrandBlueInk,
    // ux42 issue 4 (vs play-02): dark's poster used to paint navy->blue, and since
    // dark's navy IS this scheme's canvas (0B1B3F), the gradient's first stop was the
    // background — the poster read flat. The ramp now starts on a legible navy step
    // ABOVE the canvas and climbs to dark's bright blue, so the screen visibly rises
    // as you read it. One brand change; poster code reads the pair and changes nothing.
    posterRampTop = DarkPosterRampTop,
    posterRampBottom = DarkPosterRampBottom,
    heatSelectionAlpha = BrandHeatSelectionAlpha,
    isDark = true,
    selectionWashAlpha = BrandSelectionWashAlpha,
)

/**
 * ux40 issue 3 (3) (vs play-03): ONE selection-wash alpha, brand-relative. This is the
 * number for SELECTION INSIDE A CARD. The consumer count it once claimed was wrong:
 * the nav pill (PilloMainActivity), MedEdit's selected preset row, Home's DUE/stepped-
 * away wash and Home's Undo-revealed chip read `brandSelectionWash()` — four sites on
 * one number. The calendar's selected day is NOT one of them (ux42 issue 0, vs play-04):
 * it is an intensity surface where a 0.16f wash disappears behind the heat circle, so it
 * owns the documented second rung below instead of a hand-written alpha.
 */
const val BrandSelectionWashAlpha: Float = 0.16f

/**
 * ux42 issue 0 (vs play-04): the calendar's SELECTED-DAY rung, named. 0.55f was live at
 * CalendarScreen's grid site since ux37 while the brand file only ever knew 0.16f — the
 * loop's own comment claimed one number with four consumers while a fifth alpha lived
 * unowned in a screen. Both grammars are legitimate (play-03's one wash inside a card;
 * play-04's selection you see through on a heat grid); what is not legitimate is an
 * unowned literal, so the number moves into the brand and the screen reads it.
 */
const val BrandHeatSelectionAlpha: Float = 0.55f

/**
 * The app's one selection wash — brand blue (the legible ink rung, so it reads on a
 * canvas the brand itself paints) resolved through `isDark`, then this scheme's ONE
 * selection alpha. Consumers must read THIS and not hand-write an alpha: a light-scheme
 * app painting a dark-ramp selection is exactly the bug ux36 F2 closed for the poster,
 * and the wash inherits that guarantee by resolving through the same flag.
 */
@Composable
fun brandSelectionWash(): Color =
    pilloBrand().blueOnSurface.copy(alpha = pilloBrand().selectionWashAlpha)

/**
 * ux42 issue 0 (vs play-04): the calendar's selected-day fill, brand-relative the same
 * way [brandSelectionWash] is: the legible ink rung resolved through `isDark`, then the
 * heat-surface alpha. CalendarScreen reads THIS and no longer hand-writes an alpha.
 */
@Composable
fun brandHeatSelection(): Color =
    pilloBrand().blueOnSurface.copy(alpha = pilloBrand().heatSelectionAlpha)

/**
 * ux35 F1 (vs play-03/04/06): the app's shape language was the stock M3 default
 * — 29 non-hero `Card(` call sites all rendered 12dp corners, 4-8x tighter than
 * Pillo's panels. Declaring Shapes HERE lifts every implicit card at once.
 *
 * ux36 issue 6 (vs play-03/05): the ladder is ordered and now fully consumed:
 * chip (extraSmall/small ≤12) < card (medium 20) < panel/float (large 24) <
 * poster (extraLarge 28). The hero wears extraLarge and the alarm action dock
 * large (previously both hardcoded their radius, so a Shapes edit silently
 * desynced the poster from every card under it). Explicit values survive only
 * where they are sub-panel rungs (ScheduleRow 16) — see docs/iter36b.
 */
private val PilloShapes = Shapes(
    extraSmall = RoundedCornerShape(PilloRadius.chip),
    small = RoundedCornerShape(PilloRadius.chip),
    medium = RoundedCornerShape(PilloRadius.card),
    large = RoundedCornerShape(PilloRadius.panel),
    extraLarge = RoundedCornerShape(PilloRadius.poster),
)

/**
 * ux39 issue 4 (1) (vs play-07): the ladder was prose. ux38 shipped `shapes.panel`
 * as `get() = large`, so "the panel is 24dp" was a statement about the WORD large —
 * the same word the poster's dock takes — and nothing in the app could assert a rung,
 * change one, or tell two of them apart. ux38's own report said it plainly: one name,
 * two rungs, no owner.
 *
 * The numbers live here as constants instead, and every consumer reads them through
 * `MaterialTheme.shapes` or these accessors. play-07's one-rounded-panel list,
 * play-03's preset ladder inside a panel and play-06's wide outlined add all land on
 * this one ladder rather than on literals someone else may already have moved.
 */
object PilloRadius {
    /** Chips and small controls: <=12. */
    val chip: Dp = 12.dp
    /** The 17 bare `Card(` sites. */
    val card: Dp = 20.dp
    /** Panels, control strips, the skeleton — one rounded object, hairlines inside. */
    val panel: Dp = 24.dp
    /** MedEdit's preset rows: a rung under the panel that contains them. */
    val preset: Dp = 16.dp
    /** Posters (hero, alarm dock). */
    val poster: Dp = 28.dp
}

/**
 * ux39 issue 4 (2) (vs play-07): the lattice had no owner either — the 8dp group gap
 * existed only as literals on two screens while Meds kept 10dp and Settings 12dp, so
 * the "one rounded panel, 8dp apart" reference was a story about three files. Same
 * shape as `pilloRowMinHeight`: a named accessor a consumer has to choose, so a grep
 * finds every one of them.
 */
/** Gap between groups (LazyColumn / section stacks). */
fun pilloGroupGap(): Dp = 8.dp

/** A row's own horizontal inset — the divider inset and the chevron inset are one number. */
fun pilloRowInset(): Dp = 14.dp

/** MedEdit's preset-row radius, read from the ladder rather than spelled. */
fun pilloPresetShape(): Shape = RoundedCornerShape(PilloRadius.preset)

/**
 * ux38 issue 5 (vs play-07): ux36 documented the ladder `chip ≤12 < card 20 <
 * panel 24 < poster 28` but shipped the panel rung EMPTY — `RowGroupPanel` and
 * `PanelStrip` wore `shapes.medium` (20dp), which is the CARD rung, so the 17 bare
 * `Card(` sites and the panels rendered one radius and two rungs read as one. This
 * extension declares the rung.
 *
 * ux39 issue 4 (1): it now resolves through [PilloRadius.panel] rather than aliasing
 * `large`, so the ladder's numbers are one set of constants that every rung reads.
 * `large` still resolves to the same 24dp; it just no longer OWNS it, and neither does
 * the poster's dock, which asked for `large` by word and got whatever the card rung
 * happened to be renamed to. card/poster/preset get the same named getters here.
 */
val Shapes.panel: Shape
    get() = RoundedCornerShape(PilloRadius.panel)

/** ux39 issue 4 (1): the card rung named, so `Card(` sites have a stated owner. */
val Shapes.card: Shape
    get() = RoundedCornerShape(PilloRadius.card)

/** ux39 issue 4 (1): the poster rung (hero, alarm dock) named. */
val Shapes.poster: Shape
    get() = RoundedCornerShape(PilloRadius.poster)

/** ux39 issue 4 (1): MedEdit's preset rung (16dp) named. */
val Shapes.preset: Shape
    get() = RoundedCornerShape(PilloRadius.preset)

/**
 * ux38 issue 5 (vs play-03/07/08): the divider token. play-03/07/08 measure their
 * row dividers in the near-white `#EEF0F3` family, while `outlineVariant` is a
 * tonal grey that (a) washes out against ux36's brand-navy dark canvas and (b) is
 * visibly darker than the reference's hairline on white. This is that token — the
 * `ColorScheme` the app ships is the 5-rung Material default set with no extended
 * scheme available, so the rung lives here, next to the ladder it belongs to, and
 * is resolved per scheme by [pilloHairline] (screens read the Composable accessor
 * so a theme-mode-forced device still gets the matching value).
 */
val HairlineLight = Color(0xFFEEF0F3)
val HairlineDark = Color(0xFF2E3A55)

/**
 * ux38 issue 5 (vs play-03/07): the near-white hairline as a Composable accessor —
 * `pilloHairline()` picks off [PilloBrand.isDark], the same themeMode-resolved flag
 * every other brand site already reads, so a forced themeMode can never pair the
 * light hairline with the navy canvas.
 */
@Composable
fun pilloHairline(): Color = if (pilloBrand().isDark) HairlineDark else HairlineLight

/** CompositionLocal resolving the active brand ramp (provided by [PilloTheme]). */
val LocalPilloBrand = staticCompositionLocalOf { DarkBrand }

/** Convenience accessor — the poster ramp of the current theme. */
@Composable
fun pilloBrand(): PilloBrand = LocalPilloBrand.current

/**
 * ux22 W1: when [dynamicColor] is on (and the device is Android 12+), the wallpaper-based
 * Material You scheme replaces the hardcoded green palette; the brand scheme stays the
 * fallback for every other case, so the toggle defaults to off and can never strand a
 * pre-S device without a scheme.
 *
 * ux35 F0/F1: the brand ramp is provided via [LocalPilloBrand] and the shape scale
 * via [PilloShapes]; both ride on top of whichever color scheme wins above.
 */
@Composable
fun PilloTheme(
    themeMode: String = "system",
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = when {
        useDynamic && dark -> dynamicDarkColorScheme(context)
        useDynamic && !dark -> dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    CompositionLocalProvider(LocalPilloBrand provides if (dark) DarkBrand else LightBrand) {
        MaterialTheme(colorScheme = colorScheme, shapes = PilloShapes, content = content)
    }
}
