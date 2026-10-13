# Iteration 41 fix report — v1.45.0-ux41 (vc46)

Baseline: `8567965` (docs: ux-loop ledger iteration 40), tag `v1.44.0-ux40` = `1b2efd5`.

## Outcome

All 5 iter41 review issues shipped (`docs/iter41-review.json`). The spec's JSON shape is a
dict with an `issues` array (not a bare list), so the 5 entries were read by index.

- clean `./gradlew clean assembleDebug testDebugUnitTest` → **BUILD SUCCESSFUL**
- **92/92** unit tests, 0 failures/errors (79 carried from ux40 + 13 new), XML-parsed
- code commit `2e96b7b`, tag `v1.45.0-ux41` (annotated), versionName `1.45.0-ux41` / vc `46`

## Per-issue fixes (all extend UxDecision; nothing forked)

0. **TimePicker sheet epoch drift (med)** — `UxDecision.sheetPlan(nowMillis, hour, minute)`
   extracted beside `planLadder`; AlarmActivity's sheet computes it ONCE per render/tick
   and arms `sheetAt` verbatim exactly like the chips arm `chip.at`; the private
   `minutesUntil` (which re-read `ZonedDateTime.now()` per invocation inside the onClick)
   is deleted, its `plusDays(1)`-means-tomorrow rule now owned by `sheetPlan`
   (`AlarmActivity.kt` :1111-1121/:1136-1147/:1198; `UxDecision.kt`). Asserted in
   `Ux41DecisionTest`: future-clock, the tomorrow-edge (15:10 clicked at 21:00 →
   tomorrow 15:10, drift pinned exactly), the exact-current-minute edge, tick-stability,
   and the shared chip/sheet shape.

1. **bootDecision logged hard-wired false (med)** — `Repository.rescheduleAllAndFireMissed`
   hoists `val logged = dao.findLog(entity.id, slot) != null` above the gate and passes
   `logged = logged`; the duplicate null-check is dropped from the condition and the
   MISSED_ROW branch keeps an honest `if (!logged)` guard so no row double-writes.
   `Ux40DecisionTest` gains `boot rows shaped like real boots` exercising every table row
   as the runtime feeds it: logged+60m overdue ⇒ NOTHING, 5h overdue unlogged ⇒ NOTHING,
   30m overdue logged ⇒ NOTHING (never a second ring), 30m/60m unlogged ⇒ RING/MISSED_ROW,
   plus the guard<ring<catch-up constant ordering. No AlarmManager stub; still pure.
   (315-344 `Repository.kt`)

2. **widget precedence composition unasserted (low)** — `UxDecision.widgetClaim` added as
   the literal shipped composition (livePlans → minBy plan candidate → min against the
   scheduled candidate → claim flag) and `UxDecision.widgetClaimWord` owns the
   "reminds"/"due" pair; `NextDoseWidget`'s compose site now reads the word from the same
   source. `NextDosePrecedenceTest` gains 4 rows calling the shipped functions: claimed
   plan dropped + plan-vs-scheduled min + word in one composition, scheduled-earlier side,
   the word contract, — no private model involved.

3. **brand guarantees asserted-in-comments (low)** — the false `ShapeLadderTest` claim in
   `Theme.kt` is corrected to point at `PilloBrandGuaranteesTest`-equivalent coverage:
   `LightBrand`/`DarkBrand` are internal-val so plain Kotlin can read them (only
   `pilloBrand()`/`pilloHairline()` reach screens). New `Ux41DecisionTest` rows pin
   `BrandSelectionWashAlpha == 0.16f` shared by both instances and that the two instances
   differ on `isDark` (light `blueOnSurface` IS `blue`, dark's is the distinct 0xFFA9C3FF
   ink) with the four-consumer count (nav pill / Home DUE wash / MedEdit preset row /
   Calendar selected day) in the comment. No production value changed.

4. **back-dated manual rows vs widget claims (low)** — decided: a back-filled TAKEN row is
   a late MEMORIZATION and does NOT claim the user's plan (consistent with History's
   "N back-dated" header, the ring exclusion, and the streak rule); `terminalSlotsFor`
   filters `!manual` with the rationale documented once at the decision. The claim/late
   interplay is test-backed both directions in `NextDosePrecedenceTest`: a manual back-fill
   keeps the plan live as "reminds" through the widget seam, while an honest
   (non-back-dated) take at/after the planned moment claims it exactly as ux40 asserted
   (`isBackdated`'s 1h slack is what distinguishes the two).

## Deviations

- **Widget word wiring**: the spec asked for a composition test "that applies the same
  minByOrNull the widget uses"; instead of mirroring the min in the test I moved the
  composition itself into `UxDecision.widgetClaim`/`widgetClaimWord` (single source of
  truth for the widget's next-dose claim + wording — the "extend UxDecision, do not fork"
  constraint), and NextDoseWidget reads the word from it. The test asserts shipped code
  rather than a local model.
- **Boot gate ordering**: `logged` is now read for every med with a previous occurrence
  inside catch-up (one extra `findLog` query per med on the boot path, previously skipped
  for out-of-window slots by short-circuit). Behaviour per branch is unchanged; this is
  the cost of the decision seam seeing the real input.
- Scheduler arm/teardown (AlarmManager/prefs) remains read-pinned as of ux39/ux40; the
  pure UxDecision layer is where the assertions live.
- `Ux41DecisionTest` covers issue 0 + issue 3; issue 1 rows ride in `Ux40DecisionTest`
  and issues 2/4 ride in `NextDosePrecedenceTest` per the fix fields' file guidance.

## Tested vs read-pinned (honest, per house style)

- **Tested**: every value this iteration changed is asserted — sheetPlan (all branches,
  exact drift), boot rows as the runtime feeds them, widgetClaim/widgetClaimWord (both
  precedence sides + word contract), wash alpha + isDark/wash-ink values, terminalSlotsFor
  manual rule both directions. 13 new plain-Kotlin cases, XML-parsed.
- **Read-pinned, stated**: (a) the sheet's `val sheetAt = sheetPlan(...)` sits in the
  `if (showReschedule)` composition block — recomposition-per-tick freezing is guaranteed
  by the block, not by a ticker hook, and is read-pinned that way; (b) Repository's
  `dao.findLog`/`insertLog` are Room calls — the pure decision and the branch structure
  around them are asserted, the DAO itself is not stubbed (same stance as ux39/ux40);
  (c) NextDoseWidget's RemoteViews compose (the word call site) is read-pinned; the word
  function it now reads is tested.
- No regressions claimed without runs: 79 carried tests unchanged and green in the clean
  build.

## Verification

- `./gradlew clean assembleDebug testDebugUnitTest` → BUILD SUCCESSFUL
- 92/92 unit tests (79 carried + 13 new), XML-parsed, 0 failures/errors/skipped
- APK `app/build/outputs/apk/debug/app-debug.apk`, sha256 `c52a9efa32348d62…` (clean build;
  zip timestamps make clean-build shas non-reproducible — same ledger note as ux40)
- versionName 1.45.0-ux41 / versionCode 46
- Compose 1.7.6, rememberMotionReduced, themeMode→PilloBrand.isDark untouched; no ux<=40
  behaviour changed beyond the 5 seams above.
