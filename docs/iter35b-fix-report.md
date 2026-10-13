# Iteration 35 fix report — v1.39.0-ux35 (versionCode 40)

Baseline: `b75fc2c` (docs: ux-loop ledger iteration 34, tag v1.38.0-ux34 = `20f922e`).
Code commit: this fix; tag `v1.39.0-ux35` (annotated, on the code commit).

## Findings (all 5 done)

1. **F0 — brand ramp promoted into ui/theme (vs play-01/02/04).** The poster
   ramp lived only as `0xFF` literals in HeroEmptyState.kt and AlarmActivity.kt
   while every everyday surface stayed mono-green. `ui/theme/Theme.kt` now
   declares `BrandNavy 0xFF16337E`, `BrandBlue 0xFF2E5BE6`, yellow emphasis
   tokens, and a `PilloBrand` CompositionLocal (`LocalPilloBrand` /
   `pilloBrand()`) resolved per scheme. Light `LightColors` swaps
   primary/primaryContainer/onPrimaryContainer to the royal-blue family
   (#1C3CA0 / #DCE4FF / #08165C) with the green moved to secondary /
   secondaryContainer (the "taken" semantic keeps its hue); dark mode keeps the
   green Material You scheme per spec. HeroEmptyState and AlarmActivity read
   `pilloBrand()` for the wash/accent (no more per-file literals; dark yellow
   0xFFFFE082 / light 0xFFFFE45C preserved). Per-screen yellow-emphasis moments:
   StatCard's 7+-day streak number renders brand-yellow (both Home and History
   cards share the component), Home/History/Calendar/Meds otherwise speak
   royal-blue via primary.
2. **F1 — Shapes override kills the 12dp default (vs play-03/04/06).**
   `PilloShapes(10/12/20/24/28)` is passed to `MaterialTheme(shapes=…)`, so all
   29 implicit `Card(` call sites lift to 20dp (medium) at once; explicit radii
   (nav 24dp Surface, hero 28dp) untouched. StatusBadge goes 8dp slab →
   CircleShape pill (play-06 chips).
3. **F2 — preset-first schedule ladder (vs play-03).** MedEditScreen's 4-chip
   FilterChip row is replaced by `SectionCard("Set schedule", eyebrow)` holding
   six full-width `ScheduleRow`s (52dp, 16dp radius, title + subtitle, trailing
   check when selected) ordered simple → complex: 1 time daily / 2 times daily /
   More than 3 times / As needed / Specific days / Every X days. Selection
   rides brand blue (wash + border + white-check disc). DAILY rows set
   `scheduleType = DAILY` + materialize the times count (`takeOneTime` /
   `pickTimes` spread slots across the day, no silent loss); WEEKLY/INTERVAL/PRN
   set the type only, as before. The Times / Days / Repeat groups became their
   own eyebrow SectionCards attached below the ladder (progressive
   disclosure); Days/Repeat only render when selected. Form model and VM wiring
   unchanged.
4. **F3 — MedsScreen grouped by scheduleType + FAB deleted (vs play-06).**
   Active rows bucket into "Every day · n / On specific days · n / Every N days
   · n / As needed · n" (bucket derived from `row.med.schedule.type`; stray
   types merge into "Every day" so nothing vanishes), each with the ux34
   eyebrow+hairline SectionHeader treatment. Archived stays one fold. The ux25
   FAB and its dead pendingDelete/AlertDialog path (old :69, :216-229) are
   removed — the wide '+ Add medication' first-item button is the single add
   affordance; the stale "badge/Edit/Delete" doc-comment at old :249 rewritten
   for ux34 M4 + ux35 F3. Search / no-matches / Active+Archived contracts kept.
5. **F4 — motion (vs play-02/07).** (a) `animateItem()` (280ms default) applied
   to lazy rows: Home PRN cards + DoseRows, Meds active/archived rows, History
   rows. (b) The DoseActionsBlock pair inside DoseRow becomes one
   `AnimatedContent` keyed on `DoseUiStatus` (260ms slide+fade, SizeTransform
   in-place) so Take resolves INTO Taken; the old double-AnimatedVisibility
   crossfade inside the block is gone (block now renders pending/resolved
   directly per status; MISSED keeps 150dp + 'Take now'). (c) Hero empty states
   (Home, Calendar) and the Home/Meds hero items arrive with the celebration
   card's scaleIn identity (280ms). (d) Route transition retuned: enter
   slideInHorizontally `+3it/4 forward / −it/2 back` + 240ms fade, exit
   fadeOut(240ms) + slideOut(160ms, ∓it/3), new popExit mirror; direction
   logic (tabRank/lastTabForward) exactly as shipped. All of the above gated by
   `rememberMotionReduced()` (AccessibilityManager.isReduceMotionEnabled via
   reflection-safe read / Global TRANSITION_ANIMATION_SCALE ≤ 0 / inspection
   mode) collapsing to ~90ms fades.

## Deviations / notes

- MedsScreen FAB removed as the spec demanded (the ux34 report had kept it as a
  deviation; ux35's review entry explicitly resolves that tension). Home's FAB
  stays (spec allows; only Meds duplicates the first-item button).
- `item(..., modifier=)` is NOT available on Compose 1.7.6 `LazyItem`, so
  animateItem() rides the row CONTENT modifiers, not item-level. Header items
  therefore don't animate (rows do) — one modifier, no new system, per spec.
- `AccessibilityManager#isReduceMotionEnabled` is API 33+; the read is wrapped
  (minSdk 26) — old devices keep full motion.
- The MedEdit "Every X days" row title is the 4-type ladder honest wording
  (domain has hours/weeks/months only as N-day counts via `daysText`);
  play-03's "Every X Hours / Days / Weeks / Months" wording is not
  representable without extending Schedule, which the spec forbids.

## Gate

- `./gradlew testDebugUnitTest assembleDebug` -> BUILD SUCCESSFUL; JUnit XML
  parse: **45 tests, 0 failures, 0 errors, 0 skipped** (`--rerun` verified).
- aapt badging: `versionCode='40' versionName='1.39.0-ux35'` (com.hefner.pillo).
- APK `app/build/outputs/apk/debug/app-debug.apk` sha256 4cdbbae98234d537…
- Files touched (12): `app/build.gradle.kts`, `ui/theme/Theme.kt`,
  `ui/components/HeroEmptyState.kt`, `ui/components/StatCard.kt`,
  `ui/util/StatusBadge.kt`, `ui/medit/MedEditScreen.kt`, `ui/meds/MedsScreen.kt`,
  `ui/home/HomeScreen.kt`, `ui/calendar/CalendarScreen.kt`,
  `ui/history/HistoryScreen.kt`, `ui/PilloMainActivity.kt`, `alarm/AlarmActivity.kt`.
- Suite is domain-only (no Compose UI tests exist); visual parity is deferred
  to the next screenshot-grounded review.
