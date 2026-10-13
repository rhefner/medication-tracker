# Iteration 42 fix report — v1.46.0-ux42 (vc47)

Baseline: `bb8fde8` (docs: ux-loop ledger iteration 41), tag `v1.45.0-ux41` = `2e96b7b`.

## Outcome

All 5 iter42 review issues shipped (`docs/iter42-review.json`). The spec's JSON shape is a
dict with an `issues` array (not a bare list), so the 5 entries were read by index; the
`convergence_note`'s "polish seams, keep them that way" was taken literally — every fix is
a depth pass on a surface the loop already owns, no rewrites, `UxDecision` extended (never
forked) only where a fix named it.

- clean `./gradlew clean assembleDebug testDebugUnitTest` → **BUILD SUCCESSFUL**
- **103/103** unit tests, 0 failures/errors/skipped (92 carried from ux41 + 11 new), XML-parsed
- code commit `f74b058`, tag `v1.46.0-ux42` (annotated), versionName `1.46.0-ux42` / vc `47`

## Per-issue fixes

3. **a11y announcement depth (med)** — the review's "the only lens never measured". Two
   surfaces, per the fix field: **(a)** the poster's headline + elapsed line became ONE
   semantics container carrying ONE sentence (`contentDescription` + `liveRegion`,
   `AlarmActivity.kt` :913-931), rebuilt only when the overdue MINUTE moves — the 30s ticker
   recomposes ~2×/min, so announcing per recomposition would have been the loop's own
   loud-about-nothing failure; the crossing rule is `UxDecision.announceOn(previous, current)
   = current to (previous != null && previous != current)` (first read tells, equal reads are
   silent) so visible copy (`posterDueLabel`) and the announced sentence share one decision.
   The sentence itself names the med + the state ("… is waiting - Due 5 min ago" / "… is due
   now - ringing"), keyed on `posterOverdue(overdueMin)`. **(b)** Home's day ring + countdown
   became one progress-semantics container (`ProgressBarRangeInfo(ringPercent, 0f..100f)` —
   the shipped `progressSemantics()` compiles to exactly this property — plus
   `UxDecision.dayRingSemantics(taken,total)` for the same number the arc draws) with a polite
   "N of M doses taken today, next alarm …" sentence announced on the same crossing rule.
   Live-region MODE is brand-owned too: `UxDecision.LIVE_REGION_POLITE/ASSERTIVE` (Compose's
   ordinals) with `posterLiveRegionAssertive()`/`homeLiveRegionPolite()` accessors, so neither
   screen hand-writes the mode. 11 new `Ux42DecisionTest` cases cover the crossing rule, the
   poster sentence/label branch, the ring's range+total, and both modes' ownership.
   Before: `announceForAccessibility`/`liveRegion`/`progressSemantics` had 0 hits in
   app/src/main. After: 1 assertive container (poster), 1 polite + progress container (Home).

2. **sheet-armed label vs lit-epoch drift (low)** — the lit rung is now
   `chip.isTheArmedChoice(armedAt, plannedAt)`: two stored EPOCHS compared (`armedAt == plannedAt`),
   never an age against the wall clock (`UxDecision.kt` PlanChip). The Activity keeps
   `plannedRecordMillis` — loaded from `scheduler.plannedReminders()` on med load, refreshed
   every `refreshWindow()`, and read back from the scheduler after `planReminder()` (so a
   write rejected as stale leaves the poster lit against the RECORD, not against the tap's
   belief), zeroed on the clear path. `planSelection`'s tolerance window (`PLAN_SELECT_TOLERANCE_MILLIS
   = TICK + 1s`) survives as the documented old seam (ux40's test keeps `isSelectedAgainst`
   asserting it) while the live lit test uses equality, per the review's second option
   ("freeze the ladder at the moment of the arm… the drift the tolerance excuses is gone").
   A sheet-armed instant (`sheetPlan`, no chip's `at` equals a clock instant) honestly reads
   as "no duration chip lit" — asserted, not papered over.

1. **back-dated undo claimed "stock restored" (low)** — decided the cheap honest way: the
   back-fill row's stock effect stays permanent and the sentence says so. `Repository.undoDose`
   now returns a structured `UndoOutcome(state, manualRow)` (`NOTHING` / `REVERTED ± manual`),
   gates stock restoration behind `!LogKinds.isBackdated(...)` (the same rule ux38 gave the
   ring/streak), and the app's ONE undo sentence lives in `Repository.undoOutcomeText(...)` —
   "Entry reverted - stock restored" vs "Entry reverted - stock is unchanged (that take was
   logged after the day)". History/Calendar/Home ViewModels all emit it instead of composing
   prose; Home's Undo control carries the same distinction as `contentDescription`
   (`backfilled` plumbed from `DoseItem.log.manual`); History's back-dated detail line now
   names both halves ("removes the entry; the bottle stays as it is") and the manual-past-dose
   toast states the permanent effect. No second undo route invented — the calendar's past-day
   Take/Skip block is untouched (it never claims undo reverses stock).

0. **selection-wash comment claimed 4 consumers while 0.55f lived screen-local (low)** —
   closed as the review's stated-delta option: `PilloBrand.heatSelectionAlpha` +
   `BrandHeatSelectionAlpha = 0.55f` + `brandHeatSelection()` join `BrandSelectionWashAlpha
   = 0.16f` as the brand's named SECOND rung (intensity grids need more than a card wash),
   `CalendarScreen`'s hand-written `blueOnSurface.copy(alpha = 0.55f)` now reads that helper,
   and the `Ux41DecisionTest` comment was corrected to the true consumer count (3 call sites
   of the card wash) with both rungs asserted (`0.55f == BrandHeatSelectionAlpha ==
   LightBrand/DarkBrand.heatSelectionAlpha`, rungs `assertNotEquals` on purpose). No visual
   change shipped — only ownership moved.

4. **dark poster gradient started AT its own canvas (low)** — `PilloBrand.posterRampTop` /
   `posterRampBottom`: light keeps its `navy`→`blue` pair verbatim (already a climb), dark
   gets `DarkPosterRampTop = 16326F` (one legible step above the 0B1B3F canvas) →
   `DarkPosterRampBottom = 6E93FF` (dark's own bright blue rung), so the gradient RISES while
   you read it, the way `docs/reference/pillo/play-02.png`'s poster visibly climbs from deep
   navy into bright blue (verified with `vision_analyze` on play-02 — the reference poster is
   a vertical blue ramp, not a flat canvas-colored panel). `AlarmActivity`'s two lines change
   from `brand.navy`/`brand.blue` to the pair; `Ux42DecisionTest` pins both instances'
   behaviour the way `Ux41DecisionTest` pins `isDark`/`blueOnSurface` (incl. dark's top stop
   `!= navy` AND `!= deepNavy`, and `posterRampBottom == DarkBrand.blue`).

## Deviations

- **Home's ring announcement** rides the same `announceOn` crossing rule as the poster rather
  than a second "announce every N" mechanism — the fix field asked for "one announcement on a
  crossing", and one rule is now the app's only announcement route.
- **`progressSemantics()` helper**: the API exists in Compose 1.7.6 but its property write
  resolves to the same `ProgressBarRangeInfo` assignment stated here; the code writes the
  property + range explicitly (with the reasoning in the comment) because every other
  semantics write in the app is property-level. Same behaviour, asserted shape.
- **Live-region mode constants**: `LIVE_REGION_POLITE/ASSERTIVE` are documented as Compose's
  `LiveRegionMode` ordinals (verified against the shipped `LiveRegionMode` class:
  Polite=0, Assertive=1) rather than re-declared mirrors of an enum; screens route through
  `posterLiveRegionAssertive()`/`homeLiveRegionPolite()`.
- `Repository.undoOutcomeText`/`UndoOutcome` moved into `Repository`'s companion so every
  surface calls `Repository.undoOutcomeText(outcome)` — same single source, callable from
  ViewModels that never touch the instance.

## Tested vs read-pinned (honest, per house style)

- **Tested** (11 new XML-parsed cases, `Ux42DecisionTest`): `announceOn` first-read/unchanged/
  changed; poster sentence + `posterOverdue`/`posterDueLabel` branches (incl. the 60s
  crossing); `dayRingSemantics` zero/full/mixed; live-region mode ownership; equality lit
  rule (armed == recorded; different chip unlit; clear signal never lit; stale record → the
  rebuilt ladder is honest; sheet instant matches no chip epoch); old tolerance window still
  pinned; dark poster ramp (5 assertions incl. canvas distinctness); undo sentence by row
  kind; the `isBackdated` gate the undo decision uses.
- **Read-pinned, stated**: (a) the two semantics CONTAINERS (poster Column, Home ring Box)
  and their `Modifier.semantics` wiring — no Robolectric in the suite, same stance as
  ux40/41's RemoteViews/Compose pins; the functions they read and the crossing rule are
  tested; (b) `liveRegion` reaching TalkBack across the ringing-window is device behaviour;
  (c) `Repository.undoDose`'s delete + stock-restore are Room calls — the branch/decision and
  the sentence are asserted, the DAO itself not stubbed; (d) `scheduler.plannedReminders()`
  readback on `planReminder` rides prefs/AlarmManager — same read-pinned line as ux40's
  clearPlanned.
- No regressions claimed without runs: 92 carried tests unchanged and green in the clean
  build.

## Verification

- `./gradlew clean assembleDebug testDebugUnitTest` → BUILD SUCCESSFUL
- 103/103 unit tests (92 carried + 11 new), XML-parsed, 0 failures/errors/skipped
- APK `app/build/outputs/apk/debug/app-debug.apk`, sha256 `49185ea7841fab3a…` (clean build;
  zip timestamps make clean-build shas non-reproducible — same ledger note as ux40/41)
- versionName 1.46.0-ux42 / versionCode 47
- Compose 1.7.6, `rememberMotionReduced`, `themeMode→PilloBrand.isDark` untouched; no ux<=41
  behaviour changed beyond the 5 seams above (the poster's lit rung moved from window to
  equality, which is exactly the finding being closed).
