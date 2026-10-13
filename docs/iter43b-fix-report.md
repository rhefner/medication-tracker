# Iteration 43 fix report — v1.47.0-ux43 (vc48) — CLOSING PASS

Baseline: `5956c6b` (docs: iter42b fix report), tag `v1.46.0-ux42` = `8aefa4c` (code `f74b058`).
The iter43 review's taper verdict — the loop is done except 6 seams, all pure-JVM-fixable —
was taken as the contract: all 6 shipped, plus the review's structural add (the instrumented
layer). `UxDecision` extended, never forked; no ux≤42 regressions.

## Outcome

- clean `./gradlew testDebugUnitTest assembleDebug` → **BUILD SUCCESSFUL**
- **117/117** unit tests, 0 failures/errors/skipped (103 carried from ux42 + 14 new:
  9 `Ux43DecisionTest` + 5 `Ux43ContrastTest`), XML-parsed
- `./gradlew compileDebugAndroidTestKotlin` → **BUILD SUCCESSFUL** (the instrumented layer
  compiles; `connectedDebugAndroidTest` NOT run — no device/emulator in this loop, stated
  explicitly per the review's honesty rule)
- code commit `3838224`, tag `v1.47.0-ux43` (annotated), versionName `1.47.0-ux43` / vc `48`
- APK `app/build/outputs/apk/debug/app-debug.apk` sha256 `cff600d5…` (19,890,217 B)

## Per-issue fixes

**0. announceOn's rule was a comment with workarounds at both call sites (med).**
`announceOn` now carries the rule — `current to (current != previous)` — so the FIRST read
announces (a reader arriving at the poster must be told what it says) and equal re-reads are
silent; AlarmActivity and HomeScreen dropped their caller-side null/equality guards and
publish on `announceOn(…).second` alone. The sentence gained a single owner too:
`UxDecision.posterAnnouncement(medName, timeLabel, overdueMin)` — med NAME, STATE, scheduled
TIME, the three facts the visual renders. `Ux42DecisionTest`'s first-read row was corrected
to the new rule (the old "first read never tells" assertion contradicted the fix field).

**1. The heat ladder was 4 screen literals + a screen-owned ink switch (low).**
`BrandHeatRamp` (0/.15/.45/.75/1), `BrandHeatLabels`, `heatStep(taken,total)`,
`brandHeatInkOn(alpha)` and `PilloBrand.heatRamp` now live in `Theme.kt` next to the
selection rung ux42 hoisted; the cell, the legend and the numeral-ink switch all read them —
the screen's `when { ratio >= 1f → 1f … }` and `if (heatAlpha >= 0.75f) Color.White` are
gone. The legend iterates `BrandHeatLabels` paired with `BrandHeatRamp[i + 1]`, so caption
and alpha cannot drift. Test rows pin the shipped mapping's true boundaries (including that
99/100 lands on .45 — the >.99 guard is a long-day rule, `100/101` → .75; asserted honestly,
not what prose claimed).

**2. Three Undo gates, three disagreeing windows (med).**
`UxDecision.LOG_WINDOW_DAYS`/`LOG_WINDOW_MILLIS` is now the app's one log window — Calendar's
VM query, History's VM stream, PastDoseSheet's reach and History's "last 90 days" caption
all read it (the 365-day Calendar query is gone). `UxDecision.undoOffered(rowDay, today)` is
the single reach predicate read at all three call sites (Home, Calendar, History).

**3. Contrast as a measurement (low).**
`Ux43ContrastTest` runs the brand's own `contrastRatio()` against BOTH brand instances' own
ramps — poster ink pair asserted per scheme, and one row deliberately asserts that
dark's ux42 bottom stop (6E93FF, white 2.88:1) FAILS AA, so a future poster/ramp change
without a legible ink pair is a test failure instead of a review finding. The measurement
found a real defect: dark's bright brand blue carried white 13-14sp poster ink at 2.88:1.
The rung moves 6E93FF → **556ED6** (4.58:1 white, 2.67:1 off its own top stop — still a
visible climb, which ux42's issue-4 row asserts identity between `brand.blue` and
`DarkBrand.posterRampBottom`, so that identity holds at the new value); `posterMute` is the
poster's ink now, not white-at-α (alpha was strictly discounting contrast). The brand-blue
and blueOnSurface two-rung rule (ux36/37) is asserted measured, not commented.

**4. The plan ladder rebuilt per tick (low).**
The ladder is built once per arming/ringing session — `buildLadder(now)` on ring and on arm —
and the ticker only ages copy/elapsed/window; the frozen chips' `at` epochs therefore cannot
drift with the clock. (ux40's per-plan freeze stays intact; this completes it for the ladder.)

**5. Dialog/sheet a11y surface (low).**
`ui/components/SheetPanel.kt`: one hoisted panel contract — the container names the sheet
once (visible title cleared so the same string is not said twice) and the action row is a
traversal group (`isTraversalGroup`/`traversalIndex`; Compose 1.7.6 ships no
focusRestorer/focusProperties, and `testTagsAsResourceId`/`focusGroup` were verified absent
against the resolved 1.7.6 artifacts, so the honest seam is `Modifier.testTag` +
`onNodeWithTag`, applied to the three browse lists: `home-list`, `history-list`,
`calendar-list`).

**Structural: the instrumented layer.**
`androidTest` source set created: `androidx.test.ext:junit:1.2.1`, espresso-core,
`androidx.compose.ui:ui-test-junit4:1.7.6` + `ui-test:1.7.6` (`androidTestImplementation`)
and `ui-test-manifest:1.7.6` (`debugImplementation`) — scoped so the JVM suite's classpath is
untouched; runner `androidx.test.runner.AndroidJUnitRunner`. `Ux43InstrumentedTest` (4 tests):
the live-region sentence republishes ONLY on a crossing (changed value = new semantics string;
same value = the node answers to exactly one string — the property the 30s cadence rests on),
one progress claim per ring, the SheetPanel naming contract, and the row-address tags. This
class is future-device work to RUN; it compiles, and that is the honest gate available today.

## Deviations / notes

- `heatStep` boundary rows assert the SHIPPED mapping (Float rounding makes 99/100 → .45);
  the "99% → .75" legend prose was true of the legend, not of every reachable integer.
- `PosterInkStrong`/`PosterInkMuted` are public so the JVM test reads the painted pair.
- The instrumented tests exercise the semantics CONTRACT (liveRegion/traversal/tags) on a
  PilloTheme-resolved brand tree; the production screens' full wiring on-device is the next
  loop's, if one happens.
