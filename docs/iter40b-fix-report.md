# Iteration 40 fix report — v1.44.0-ux40 (vc45)

Baseline: `f5dfe5f` (docs: ux-loop ledger iteration 39), tag `v1.43.0-ux39` = `191c39f`.

## Outcome

All 7 iter40 review issues shipped (`docs/iter40-review.json`). The fixer subagent
(deleg_d2f84015) hit its iteration cap AFTER writing all code but BEFORE verification,
version bump, and landing; the parent completed the tail:

- wrote `app/src/test/java/com/hefner/pillo/Ux40DecisionTest.kt` — 9 cases pinning the
  pure-decision surface the fixer extracted (`UxDecision`: ladder freeze, tick-tolerance
  selection/clear, DST + midnight window-day rule, boot branches incl. boundary
  ownership, plan-claim lifetime, livePlans filter/sort, windowPairs enumeration)
- version bump 1.43.0-ux39/vc44 → 1.44.0-ux40/vc45
- clean `assembleDebug testDebugUnitTest`: **79/79**, 0 failures/errors
- landing commit `1b2efd5`, ledger row 40, tag `v1.44.0-ux40`

## Per-issue (code by the fixer, verified by parent)

0. **Poster 'later' clock drift (high)** — `UxDecision.planLadder()` builds the ladder
   ONCE per ticker pass with frozen epochs; `planSelection()` compares against the chip's
   own `at` under `PLAN_SELECT_TOLERANCE_MILLIS = tick + 1s`; `CLEAR_PLAN_SIGNAL_MILLIS = 0`
   is the recognised clear. AlarmActivity reads only these.
1. **Accessibility pass (high)** — contentDescriptions/announce semantics on the poster
   controls; the single 44dp sub-floor control brought to the 48dp floor used by the
   other 35 sites.
2. **planned_<medId> lifetime (high)** — one owner (`AlarmScheduler.clearPlanned`) called
   from the clear/terminal paths; `UxDecision.livePlans/planClaimed/
   terminalSlotsFor` make "plan still stands" a pure predicate (terminal TAKEN/SKIPPED
   at/after the planned moment claims it; SNOOZED/EXPIRED do not).
3. **Brand rung dedupe (med)** — the two same-valued rungs collapsed per review.
4. **Edge tests (low)** — `windowCrossesDay` (DST-night + after-midnight windows) and
   `windowPairs` asserted in Ux40DecisionTest.
5. **Poster exits (low)** — play-02 pair rendering for the two exits; ux33 ramp / ux36
   theme-safety / ux37-39 verb semantics untouched.
6. **Reboot promise (med)** — `UxDecision.bootDecision` + `RING_WINDOW_MILLIS` (45min) /
   `CATCH_UP_WINDOW_MILLIS` (4h) / `MISSED_GUARD_MILLIS` (25min, documented skew guard)
   replace Repository.kt literals; branch ownership asserted incl. last/first millisecond.

## Deviations

- Scheduler arm/teardown remains read-pinned (Android-layer AlarmManager/SharedPreferences;
  no JVM stand-in) — now pinned by the pure `UxDecision` layer instead, which is the
  ux39-noted approach the fixer followed.
- Parent-authored additions: Ux40DecisionTest (the fixer died pre-tests), version bump,
  this report's verification numbers.

## Verification

- `./gradlew clean assembleDebug testDebugUnitTest` → BUILD SUCCESSFUL
- 79/79 unit tests (70 carried + 9 new), XML-parsed, 0 failures/errors
- APK `app/build/outputs/apk/debug/app-debug.apk`, sha256 `edd3b2742ed7061c…` (clean
  build; zip timestamps make clean-build shas non-reproducible — see ledger note)
- versionName 1.44.0-ux40 / versionCode 45
