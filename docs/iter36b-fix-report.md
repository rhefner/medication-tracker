# Iteration 36 fix report — v1.40.0-ux36 (versionCode 41)

Baseline: `ed4b286` (docs: ux-loop ledger iteration 35, tag v1.39.0-ux35 = `50aba7e`).
Code commit: this fix; tag `v1.40.0-ux36` (annotated, on the code commit).

Review source: `docs/iter36-review.json` — 6 issues (3 high / 2 med / 1 low). All 6 shipped.

## Findings (all 6 done)

1. **Issue 0 — the brand ramp becomes a dependency, not a decoration (vs play-01/02/04/07).**
   The iter-35 complaint ("the poster ramp is siloed in two surfaces") still stood
   because only the literals had moved into tokens, not onto the screens. Four
   sub-fixes, per the review's numbered fix fields:
   - **(1) Dark canvas.** `DarkColors.background/surface/surfaceVariant` now read
     brand navy `0xFF0B1B3F / 0xFF121C33 / 0xFF1B2540` (three new named literals,
     `DarkBrandBackground/Surface/SurfaceVariant`) instead of the grey-black
     `0F1115 / 171A1F / 252A31`. The semantic hues (green `primary` = "taken",
     `error`, `tertiary`, `primaryContainer`) are untouched, so "dark keeps the
     Material You green scheme" stays literally true while the canvas finally
     matches play-01/02/04's navy page. `darkColorScheme`'s `background/surface/
     surfaceVariant` are all used by the screens (Scaffold background, cards,
     refill/banner washes), so the whole app shifts, not one widget.
   - **(2) Calendar heat = brand blue.** `CalendarScreen` hoists
     `heatBlue = pilloBrand().blue` and the 4-step day circles (218-238) plus the
     4-swatch legend (272-276) now use it. The ramp values are unchanged; only the
     hue moves off `colorScheme.primary`, which is the green "taken" hue in dark —
     so adherence used to read as *status* in dark and *adherence* in light.
     play-04's blue % circles hold in both schemes.
   - **(3) One yellow-emphasis moment per everyday screen.** `SectionHeader` gains
     a `value` / `emphasisValue` pair (label royal-blue + value brand-yellow,
     play-07's yellow "Health Tracker" headline on navy). Home's first due bucket
     (`due > 0`), Meds' first bucket count, History's *today* day-group count, and
     Home's As-needed count all route through it. A new `PilloBrand.yellowOnSurface`
     (light `0xFFB8860B`, dark `0xFFFFD54F`) is the value yellow — the poster's
     pale `0xFFFFE45C`/`0xFFFFE082` is ~1.4:1 on white and is reserved for
     yellow-on-navy (hero/alarm). Two rungs off one token, so the emphasis
     vocabulary is auditable. StatCard's streak keeps its yellow moment (the only
     other one), now documented; the screens that had no yellow at all now do.
   - **(4) Nav pill.** `PilloMainActivity.NavTab`'s selected pill + label now wear
     `pilloBrand().blue` (`brand.blue.copy(0.22f)` fill + `brand.blue` icon ink)
     instead of `colorScheme.primaryContainer`/`primary`, so the selection cue is
     royal blue in both schemes (dark's primary is green — that was the actual bug).
   Consumers of `pilloBrand()` go from 4 to 6 (Calendar heat + nav pill added),
   and the ramp now reaches the canvas, selection, adherence and emphasis.
2. **Issue 1 — MedsScreen becomes one panel per bucket (vs play-04/07).**
   The floating '+ Add medication' `OutlinedButton` between the search field and
   the list is gone; a new private `AddMedRow` sits INSIDE the first bucket's panel
   as row 0 (play-07's '+ Add Trackers' is in the list, not above it). Each bucket
   emits `RowGroupPanel` — one `Card` (20dp card rung) whose `Column` holds row
   CONTENT with an `outlineVariant` hairline between adjacent rows and no hairline
   above row 0 or below the last. `MedRowCard` becomes `MedRowContent` (row markup,
   no Card), which is what kills the "29 islands stacked 10dp apart" look. The
   Archived fold gets the same panel. The search-no-matches branch (`:181-203`) is
   now `HeroEmptyState(emoji='🔍', headline='No matches', …, ctaLabel='Clear
   search', onCta = { search = "" })` — the block's own caption asked to clear the
   search; now a tap does it. All lazy keys unique (`panel-active-*` / `hdr-*`);
   animateItem() survives the paneling via the (modifier, content) pair API
   `RowGroupPanel` takes, since the hairline has to sit *between* rows and a
   `ColumnScope` slot cannot know its own index.
3. **Issue 2 — poster ramp branches on themeMode, not the OS (vs play-02/05/08).**
   `PilloBrand` gains `isDark: Boolean`, set by `LightBrand`/`DarkBrand` and
   therefore by `PilloTheme`'s own themeMode resolution (Theme.kt:191-195).
   `HeroEmptyState`'s two `isSystemInDarkTheme()` reads are deleted (both the wash
   branch and the `subInk` branch now read `brand.isDark`) and the import is gone;
   `AlarmActivity` sits inside `PilloTheme(themeMode = …)` already, so its ramp is
   correct by inheritance. The forced-theme mismatch (dark-OS + 'Light' in Settings,
   or light-OS + 'Dark') could previously draw the dark deepNavy→navy wash under
   light surfaces, or drop white `subInk` onto the dark wash — and the `>=AA`
   contrast claim in the component's own comment was unverifiable on one branch.
   It is now correct-by-construction on both, with a doc comment on the data class
   saying so.
4. **Issue 3 — one section-title grammar (vs play-04/07).** New
   `ui/components/SectionHeader.kt` holds the ux35 Meds reference treatment
   (uppercase `labelLarge` Bold + `letterSpacing 0.8sp` + `outlineVariant`
   hairline) and the three local copies are deleted: HomeScreen's bare
   `titleSmall` header, HistoryScreen's byte-identical inline `Text`, and
   SettingsScreen's `labelMedium` SemiBold dialect. MedEditScreen's `SectionCard`
   keeps its own internal eyebrow (that file's cards draw titles in-place) but the
   one card that dropped out — `SectionCard("Appearance")` — now passes
   `eyebrow = true` like the other five. History's day groups move OUT of
   `itemsIndexed` into emitted `item(key = "hdr-day-…")` headers so they carry the
   hairline every other list has (History previously had zero HorizontalDivider
   imports). Calendar's selected-day `titleSmall` text and History's two filter
   labels also join the family — the filter strips get the new `SectionEyebrow`
   (same uppercase/letterSpacing/weight, no hairline, because the strip owns no
   rows below it) so the hairline keeps meaning "the panel below belongs to this
   title". A day bucket, a Meds bucket, a Settings group, a History day group and
   an editor card are now one glyph.
5. **Issue 4 — History's empty state gets the poster (vs play-01/05/08 + play-04).**
   `HistoryScreen`'s 40sp-📜 + "Nothing here yet" + caption block becomes
   `HeroEmptyState(emoji='📜', headline='Nothing logged yet', emphasisWord='logged',
   sub = filtersOn ? "No doses match the filters you have set"
   : "Doses you take land here, day by day", ctaLabel = filtersOn ? "Clear filters"
   : null, onCta = setMedFilter(null) + setStatusFilter(null))`. The CTA is the
   filter state the old caption only *mentioned*; it appears exactly when filters
   hide the rows, so the last "apologising" empty state now behaves. The scaleIn
   (initialScale 0.94, 280ms) entrance is the same cadence Home/Calendar/Meds use.
   That removes the last `fontSize = 40.sp` emoji block in `ui/` (grep-verified).
6. **Issue 5 — the top of the radius ladder is consumed (vs play-03/05).**
   `HeroEmptyState`'s `RoundedCornerShape(28.dp)` → `MaterialTheme.shapes.
   extraLarge` (the rung existed but had zero consumers), and `AlarmActivity`'s
   action dock `RoundedCornerShape(24.dp)` → `MaterialTheme.shapes.large`. The nav
   bar's 24dp literal is likewise expressed as `shapes.large`. The ladder is now a
   dependency with an ordering guarantee stated once in the `PilloShapes` doc
   comment (chip ≤ 12 < card 20 < panel 24 < poster 28), so the next Shapes edit
   moves hero, dock and cards together. Left alone deliberately: nav 24dp
   (already the large rung, now a reference to it), ScheduleRow 16dp (sub-panel
   rung below card=20), and the widget's 16dp (Glance, outside MaterialTheme).

## Deviations / notes

- **One deviation from the issue-1 fix text (a), in a benign direction.** The fix
  asked to "keep primary/secondary as-is" while routing dark canvas through the
  brand — done exactly. It also listed Home's `surfaceVariant`/primaryContainer
  tints (:254/302/532) as the yellow-emphasis sites; I put the yellow on the
  section-header VALUE instead, because those three sites are wash *fills*
  (refill card, celebration card, welcome card) where yellow-as-fill is a status
  colour hijack, not an emphasis moment, and the spec's own wording is "label +
  value pair". So the yellow lands on the label+value pair, per play-07.
- **`yellowOnSurface` is new** (not in the fix text). The poster yellow is pale by
  design and would have shipped an unreadable 1.4:1 value on white. The review's
  own bar (contrast guarantees) demands the deeper gold.
- **SectionHeader's `value` is a parameter, not a second component.** Home/Meds/
  History all want "label · n" with the n emphasised; putting it in the shared
  header keeps one glyph and makes "one yellow moment per screen" enforceable by
  reading call sites.
- `SectionEyebrow` is a small new public helper (one call site pair: History's
  filter labels). Without it, the filter strips would have had to either keep a
  fourth dialect or wear a hairline that promises a panel they don't own.
- Domain/VM layer untouched: `Schedule`, `Adherence`, `HistoryViewModel`,
  `MedsViewModel` and the 45-test suite are unchanged; zero test edits.
- Compose BOM 2024.12.01 / Material3 (no `item(modifier=)` overload) constraint
  respected: `animateItem()` used as-is, `item { }` without a modifier argument, and
  the shared header adds no motion so no new `rememberMotionReduced()` gating is
  required.

## Verification

- `./gradlew clean testDebugUnitTest assembleDebug` — BUILD SUCCESSFUL, **45/45
  tests, 0 failures, 0 errors** (test-results XML parsed: 45 tests).
- APK: `app/build/outputs/apk/debug/app-debug.apk`, 19,725,702 bytes,
  sha256 `286df335ce4290365086d7654397b5d702859a95471164d8fe9a4a0d05e4ccff`,
  merged manifest `versionName="1.40.0-ux36"`, `versionCode=41`.
- Grep audits: `isSystemInDarkTheme` outside `ui/theme/Theme.kt` → 0 hits (was
  2 in HeroEmptyState); `fontSize = 40.sp` empty states → 0 hits (was 1 in
  History); local `private fun SectionHeader` → 0 (was 3); unused `extraLarge` →
  consumed by HeroEmptyState.
- Lazy keys audited unique in Meds/History/Home after restructuring.
- Screenshots were not regenerated in this run (no device/emulator in the
  loop's environment); verification is build + tests + grep-level token audits
  and the play-NN references cited per fix.
