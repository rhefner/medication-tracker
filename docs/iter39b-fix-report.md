# Iteration 39 fix report — v1.43.0-ux39 (versionCode 44)

Baseline: `659f9cd` (docs: ux38 ledger/report final sha, tag v1.42.0-ux38 = `cf10519`).
Code commit: `191c39f`; tag `v1.43.0-ux39` (annotated, on the code commit).

Review source: `docs/iter39-review.json` — 5 issues (3 high / 1 med / 1 low). All 5 shipped.

## Findings (all 5 done)

1. **Issue 0 — the poster's "later" has one answer, and the log it used to hide has a
   control (vs play-02).**
   ux38 collapsed the chip strip and the reschedule sheet into `onPlanReminder` and
   left `onReschedule = complete(SNOOZED, …)` wired to the composable with zero call
   sites — a third, row-stamping verb whose only effect was to make the poster's own
   caption (`logs nothing, reminds then`) falsifiable one keystroke away. play-02
   measures as one card and exactly two controls.
   - `AlarmScreen` loses the `onReschedule` parameter and its argument; the poster now
     routes "later" through the reminder verb only.
   - The SNOOZED row ux38 left with no reachable writer comes back as a labelled
     sibling control: `Snooze {default} min — logs this dose as snoozed`, routed to
     `complete(DoseAction.SNOOZED, snoozeMinutes = default)` via `snoozeAndLog`. It is
     a separate caption on a separate line, so the chip strip's "logs nothing, reminds
     you then" claim is no longer contradicted by an adjacent verb, and History's
     'Snoozed' status has a real writer behind a deliberate tap (ux38's note that the
     reminder verb "deliberately writes no log row" stays true — for the reminder verb).
   - The chip ladder reads Settings: `listOf(snoozeDefault) + SettingsStore.SNOOZE_OPTIONS`
     (distinct, sorted). The poster's private `SnoozeOptions = 5/10/15/30/60` is deleted
     — ux38 documented "two vocabularies for one choice" and shipped both of them.

2. **Issue 1 — "View N medications" hands over the window, not a card about it
   (vs play-02).**
   ux38 wrote the whole handoff plumbing and then never read it: `highlightedSlots` was
   only ever an effect KEY, the rows underneath stayed plain, and `clearPlanWindow()`
   reset `planSlots` but not `planMeds`, so the next `stateIn` emission re-lit the
   callout 'Done' had just dismissed.
   - Home's day-bucket rows now consume the slot set as DATA: a matching dose wears
     Home's existing DUE wash (`DoseRow(steppedAway = dose.slotMillis in stepped)`)
     plus one short `Stepped away` chip in the meta line. The list the poster counted is
     the list the poster marks.
   - `clearPlanWindow()` clears `planSlots`, `planMeds` **and** the new `planDay`
     together, and `HomeViewModel.onHomeLeft()` is called from the Home route's
     `DisposableEffect`, so "the first interaction anywhere clears it" is true on
     leaving Home and not just on the card's two taps.
   - `EXTRA_PLAN_DAY` stops being decoration: `planIntent()` writes it only when the
     ringing slot is not today, `PlanLaunch` carries it as a third read-once field, and
     Home's callout states the day when (and only when) it is not today. `HomeState`
     gains `highlightedDayLabel`.
   - The callout survives as the caption over an already-marked list, which is the half
     ux38's post-cap commit left as a card with a bell.

3. **Issue 2 — the shared row owns its own legibility (vs play-07).**
   play-07's row is icon + name + ONE short meta + chevron at ~59dp. Ours put prose
   facts (` · Back-dated`) inside a Box that only ever gets a min-height, with a
   chevron that had no reservation of its own and a `scaledFontSize` primitive that
   ux38's own comment promised and never shipped.
   - `StatusBadge` gains a named variant set (`StatusVariant`: Taken / Late / BackDated
     / Snoozed / Skipped / Missed / Due / Upcoming / Expired) with the app's hue
     semantics resolved once, and a `StatusBadge(variant)` overload. Home's dose row and
     History's log meta render Back-dated as a chip instead of an appended sentence,
     which is what `CalendarScreen` already did — conformance, not invention.
   - `RowGroupPanel`'s target row reserves its affordance column with the rule the file
     already owned on the other path (`Spacer(width = 10.dp)` before the chevron), and
     the divider/AddRow insets route through `pilloRowInset()`. Home's meta lines take
     `maxLines = 1` + `TextOverflow.Ellipsis`.
   - `TypeScale` ships the scaled type ux38 omitted: `pilloScaledSp()` plus
     `pilloRowLabel()` (15sp) / `pilloRowMeta()` (13sp) / `pilloRowValue()` (14sp),
     scaling with `LocalDensity.fontScale` under the same rule as `pilloRowMinHeight`.
     The DoseRow label/value/meta use them, so OS scale 1.3 now grows the glyphs and the
     box from one number instead of only the box.
   - `CalendarScreen`'s dead `dayBackfilled` value is lit: a small error-hue dot in the
     cell's corner, so the month grid states what the day panel already states.
   - `DoseUiStatus` gains `SNOOZED`, `statusFor` maps `DoseAction.SNOOZED` to it instead
     of laundering a pending dose as DUE, `StatusChip` renders it on the tertiary hue,
     and the pending action layer (Take/Skip) treats it as unresolved — a reminder is
     not a decision.

4. **Issue 3 — the widget's number is the plan the user made (vs play-01/04).**
   "Next dose" is the app's only promise with no assertion behind it, and ux38's
   `planReminder` repainted the widget BEFORE arming, so the redraw carried the pre-plan
   schedule; the plan itself was invisible to `NextDoseCalc` by construction; and
   re-tapping the lit chip `cancel`ed the med's whole chain and built nothing back.
   - `planReminder`'s clear branch is `scheduleNext(medId, schedule, now)`, exactly as
     `complete()` does, so ending the poster no longer disarms tomorrow.
   - The repaint moved below the scheduler write, mirroring `logDose`'s post-write hook
     in `complete()`.
   - `AlarmScheduler` records the plan in prefs (`planned_<medId>`, cleared by
     `cancel`) and exposes `plannedReminders()`; `NextDoseCalc` takes
     `min(scheduled candidates, live plans)` so an earlier-than-schedule reminder wins,
     and the widget says which kind it is — `due 8:00` for a schedule,
     `reminds 3:47` for the user's own plan.
   - Skip-all's chain extras (ux38 issue 2 (a)) are untouched; the enumeration still
     resolves the window's rows and `cancelRinging` handles the ringing med's alarm.

5. **Issue 4 — the ladder is constants and the lattice has one owner (vs play-07/06/03).**
   ux38 shipped `shapes.panel` as `get() = large` — an alias, not a number — so "the
   panel is 24dp" was a fact about the word `large`, which is also what the poster's
   dock asked for. Two rungs, one name, no way to change either.
   - `PilloRadius` (chip 12 / preset 16 / card 20 / panel 24 / poster 28) is the ladder,
     and `PilloShapes` is built from it. `shapes.panel` resolves through
     `RoundedCornerShape(PilloRadius.panel)` rather than aliasing `large`, and
     `.card` / `.poster` / `.preset` get named getters.
   - Consumers route through them: `RowGroupPanel` + `PanelStrip` + `SkeletonPanel`
     (panel), the alarm dock and the floating nav bar (`shapes.panel`, not `large`),
     `MedEditScreen`'s preset rows (`shapes.preset`, replacing two `RoundedCornerShape(16.dp)`
     literals), and the 8dp lattice via `pilloGroupGap()` on all five group stacks —
     Meds joins from 10dp and Settings from 12dp, so the drift the review named is gone.
   - `pilloRowInset()` (14dp) is the row's one inset, used by the divider, the chevron
     and `AddRow`.
   - `ShapeLadderTest` asserts the rungs, their order, and that the panel is not the
     poster, so a shape is a tested fact rather than a documented habit.

## Files changed

Production (17 modified, 0 new): `alarm/AlarmActivity.kt`, `alarm/AlarmScheduler.kt`,
`ui/PilloMainActivity.kt`, `ui/theme/Theme.kt`, `ui/components/RowGroupPanel.kt`,
`ui/components/SkeletonPanel.kt`, `ui/home/{HomeScreen,HomeViewModel,PlanLaunch}.kt`,
`ui/history/HistoryScreen.kt`, `ui/calendar/CalendarScreen.kt`, `ui/medit/MedEditScreen.kt`,
`ui/meds/MedsScreen.kt`, `ui/settings/SettingsScreen.kt`, `ui/util/StatusBadge.kt`,
`ui/util/TypeScale.kt`, `ui/widget/NextDoseWidget.kt`, `app/build.gradle.kts`.

Tests (4 new, 0 modified): `Ux39AlarmVerbsTest` (6), `PlanDayHandoffTest` (4),
`NextDosePrecedenceTest` (4), `ShapeLadderTest` (5).

## Tests

`./gradlew clean testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, **70/70**
(51 carried from ux38 unchanged + 19 new: 6 + 4 + 4 + 5). APK debug sha `414633b2…`.

The new tests are plain Kotlin with no Compose and no Robolectric, on the
`Ux37DomainTest` pattern.

## Notes / deviations

- **The scheduler's arm/cancel bookkeeping is not unit-tested, and this report says so
  rather than inventing a stub.** `planReminder`/`cancelRinging` touch `AlarmManager`
  and `SharedPreferences`; the JVM suite has no legitimate stand-in for either, and a
  hand-built fake `AlarmManager` would assert the fake. `Ux39AlarmVerbsTest` pins the
  half that is pure — what the verbs write to the row table and which schedule state
  survives a clear — and `NextDosePrecedenceTest`/`PlanDayHandoffTest` pin the
  precedence and day-label rules built on top of them. The review's wording "arms
  exactly one (medId, atMillis, KIND_MAIN) pair after cancel" is therefore covered by
  reading, not by an assertion; that is the iteration's honest test surface.
- **Issue 0's resolution took the labelled-control branch of the fix's fork**, not the
  delete-SNOOZED branch. Deleting the log kind would have removed History's 'Snoozed'
  status and ux21's V3b hue to keep a caption true, which is the smaller app; one
  honestly-labelled control keeps both.
- `DoseUiStatus.SNOOZED` is additive. `HomeViewModel`'s ring/exclusion arithmetic
  treats it as pending, matching how a snoozed slot actually behaves (unresolved until
  the reminder rings), and no other screen switches on the enum.
- The 8dp lattice now includes `SkeletonPanel`'s inner rhythm, which the review called
  out as 14dp; the row inset stays 14dp because that is the row's anatomy, not the
  lattice's gap.
- `EXTRA_PLAN_DAY` was made real rather than deleted because the day genuinely can
  differ from `LocalDate.now()` around DST and after midnight; deleting the extra would
  have thrown away an argument that is sometimes informative.
- Compose stays 1.7.6, `rememberMotionReduced` gates are untouched (no new motion was
  introduced), and theming still resolves through `themeMode` → `PilloBrand.isDark` —
  the one new brand-reading primitive (`StatusVariant.color()`) goes through
  `pilloBrand().isDark`, so a forced themeMode cannot pair the dark hue set with the
  light canvas.
