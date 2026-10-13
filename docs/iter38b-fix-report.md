# Iteration 38 fix report — v1.42.0-ux38 (versionCode 43)

Baseline: `cdac181` (docs: correct iter37 APK sha, tag v1.41.0-ux37 = `579b1e4`).
Code commit: this fix; tag `v1.42.0-ux38` (annotated, on the code commit).

Review source: `docs/iter38-review.json` — 6 issues (4 high / 2 med). All 6 shipped.

## Findings (all 6 done)

1. **Issue 0 — the row is the destination on every list (vs play-07/05).**
   ux37 gave History's log rows a destination and stopped there. `RowGroupPanel`
   now takes `PanelRow(modifier, onClick, content)` and draws a real row target:
   the strip becomes `clickable`, `animateItem()` keeps riding the row's own
   modifier, and a 20dp `ChevronRight` sits at the panel's right edge — exactly
   once per row, because it moved OUT of the row content into the panel.
   Consumers, all opening the same destination vocabulary:
   - `ui/components/MedSheet.kt` (new) — the med's life: icon + name + strength,
     next scheduled slots (day-labelled off today), schedule in words, supply,
     and `Edit medication` / `Log past dose` / `Open history`. No new write path:
     its past-dose control routes to the entry ux37 shipped.
   - Home's day buckets and PRN block (`sheetMed = med`) — the rows a user taps
     50× a day stop being inert strips with a buried edit icon.
   - Meds active + archived lists (`sheetMed = row.med`), and `MedRowContent`
     loses BOTH its whole-row `clickable` and its own chevron so one row cannot
     claim the affordance twice.
   - Calendar's selected-day slots keep Take/Skip inline (child buttons hit-test
     first) and gain a row tap into `SlotDetailSheet`.
   - History rows stay `panelRow(...)` (plain content): their own whole-row
     target and `LogDetailSheet` already are the destination, so a second
     chevron would be markup, not interaction.
   - Settings' Data rows stay plain too: they own their own SAF pickers, so a
     chevron would advertise a destination that dialog is not.

2. **Issue 1 — loading is rendered, not declared (vs play-04).**
   `ui/components/SkeletonPanel.kt` (new): a panel-shaped placeholder (rows as
   alpha shapes, 280ms, gated on `rememberMotionReduced`) that Home, History and
   Meds draw while `loading && rows.isEmpty()`. The cold-start window therefore
   never paints the empty-state poster that said "Nothing scheduled" against a
   data set still arriving from Room.
   - `CalendarViewModel.CalendarState` gains `loading: Boolean = true` — the last
     of the four browse screens without one — and `CalendarScreen` suppresses the
     month's heat cells (numbers only, silent) and draws `CalendarSkeletonDays()`
     instead of the selected-day hero until the first `combine` emission.
   - Home's hero CTA and History's are gated so the affordance only appears
     against a confirmed-empty data set.

3. **Issue 2 — the alarm's claims match its behaviour (vs play-02).**
   All five sub-fixes inside `AlarmActivity.kt` / `AlarmScheduler.kt`, with
   ux37's honest log semantics left exactly where they were:
   - **(a)** `cancel(medId, schedule)` tears down the ringing med's whole MAIN
     chain (its NEXT scheduled slot was about to ring behind the promise) and
     `cancelRinging(medId, slotMillis)` also kills the SNOOZE re-fire armed for
     the slot that already passed — the pair `cancel(id, schedule)` is
     forward-looking and therefore blind to. Skip-all's "no more reminders" is
     provable for both halves of the med's own alarm.
   - **(b)** the caption names the others: `Also skipping: Metformin,
     Lisinopril` (count past 2), so the number can be checked against meds the
     user recognises.
   - **(c)** `planIntent()` ships `EXTRA_PLAN_DAY`, `EXTRA_PLAN_SLOTS` and
     `EXTRA_PLAN_MEDS`; `PilloMainActivity` offers them to `home/PlanLaunch.kt`
     (one-shot mailbox, covering both `onNewIntent` and cold-start `onCreate`),
     and Home surfaces the window it was sent to as a dismissible callout naming
     the meds (`Reminders you stepped away from - Metformin, …`), so the visit
     lands on the window the poster counted instead of ordinary Home.
   - **(d)** one deadline line on the poster's own 30s tick: `Will log as missed
     in 12m` → `Logging this as missed`, so the 30-minute EXPIRED write is a
     visible choice rather than a silent event.
   - **(e)** the dock becomes play-02's one decision: `Taken` weighted as the
     primary, `Later` (clock icon) and `Skip (N)` (X icon) as the reference's two
     icon+label controls, and the Reschedule sheet plus the chip strip collapse
     into ONE control routed through `onPlanReminder` →
     `AlarmScheduler.planReminder` (the only writer). It arms a plain MAIN
     reminder at the picked time and writes NO log row — the caption says `Pick
     a time later - logs nothing, reminds then`, and re-tapping the lit chip
     clears it.

4. **Issue 3 — the back-fill tells the same story everywhere (vs play-04/07).**
   - `DoseItem.backfilled` (Home) and `CalSlot.backfilled` (Calendar) now carry
     the flag `LogKinds.isBackdated` already derives; previously `manual` had
     exactly one consumer (Adherence), so two surfaces silently credited
     scheduledAt. Home's day ring excludes back-dosed slots and its row meta
     gains `· Back-dated`; the calendar cell's LATE badge reads `Back-dated`.
     `CalDay` now carries its own slots so the cell states why a day is covered.
   - Access inverted the right way: `Add past dose` shows whenever there is an
     active med to attribute a dose to (including a brand-new empty log), and the
     hero's `Clear filters` branch only fires while filters are on.
   - `LogDetailSheet` states both halves: counted as taken, not in the streak.
   - The day header names the kind of day it is (`4 doses · 2 back-dated`).
   - Toasts name the dose and the bottle: `X logged for Mon, Oct 5 — 14 left -
     not counted in the streak`, on Home and Meds alike.

5. **Issue 4 — the widget speaks the current brand (vs play-01/06/07).**
   `NextDoseWidget.kt` only. The four hardcoded `ColorProvider` pairs were
   pre-ux36 (night canvas neutral grey rather than brand navy `0B1B3F`, and a
   green primary action, which ux37's blue=you-are-here / green=taken contract
   forbids on an action). Now: white / brand-navy day-night pair, and Take wears
   the TAKEN semantic. The false claim about `values-night/glance_colors.xml` and
   `values-night-v31/` is deleted rather than left behind — no `*glance*`
   resource exists, so the palette is honestly declared where it is actually
   applied. Alarm-side decisions (`complete()`, `skipAllUnresolved()`,
   `planReminder()`) now repaint the widget, as `logDose` already did, so a
   snooze/skip no longer leaves "due 8:00 AM" until the next 30-minute tick.

6. **Issue 5 — the panel ladder is real and the lattice is defined (vs play-07/06/03).**
   Closed inside the shared primitives so all five screens inherit it:
   - `Shapes.panel` (resolves to `large`, 24dp) is the panel rung, consumed by
     `RowGroupPanel` + `PanelStrip`, leaving the 17 bare `Card(` sites on
     `medium` (20dp). ux36 documented `chip ≤12 < card 20 < panel 24 < poster 28`
     and shipped the rung empty; now two rungs read as two.
   - `pilloHairline()` (light `#EEF0F3`, dark `#2E3A55`, resolved from
     `PilloBrand.isDark` so a forced themeMode cannot pair the light rule with
     the navy canvas) replaces `outlineVariant` in RowGroupPanel's dividers and
     SectionHeader's rule. The Material3 build in use exposes no extended
     `ColorScheme`/`outlineHairline` — verified against the cached classes — so
     the token lives beside the ladder it belongs to rather than being invented.
   - Lattice: `Arrangement.spacedBy(8.dp)` between groups (Home, Calendar) plus a
     defined `SectionHeader` bottom inset, so eyebrow→panel is deliberately
     tighter than panel→panel.
   - `pilloRowMinHeight()` (new `ui/util/TypeScale.kt`) grows play-07's 56dp row
     floor with the device's font scale, so a two-line dose row at OS scale ≥1.3
     grows instead of clipping inside the panel.

## Files changed

Production (17 modified, 5 new): `alarm/AlarmActivity.kt`, `alarm/AlarmScheduler.kt`,
`ui/PilloMainActivity.kt`, `ui/theme/Theme.kt`,
`ui/components/{RowGroupPanel,SectionHeader,MedSheet*,PastDoseSheet*,SkeletonPanel*}.kt`,
`ui/home/{HomeScreen,HomeViewModel,PlanLaunch*}.kt`,
`ui/meds/{MedsScreen,MedsViewModel}.kt`,
`ui/history/HistoryScreen.kt`, `ui/calendar/{CalendarScreen,CalendarViewModel}.kt`,
`ui/settings/SettingsScreen.kt`, `ui/widget/NextDoseWidget.kt`,
`ui/util/TypeScale.kt*`, `app/build.gradle.kts`. (*new)

## Tests

`./gradlew clean testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL,
**51/51** (51 = the 51 ux37 carried: 45 pre-existing + `Ux37DomainTest`). No new
domain logic shipped that a test would cover: every change is either Compose
layout/state or a wiring change to an existing repository/scheduler path, and the
back-fill flag is derived, not computed, so `LogKinds.isBackdated`'s coverage and
`Ux37DomainTest`'s streak-exclusion test remain the tests for it.

## Notes / deviations

- No domain model changed shape; the two `backfilled` fields are view-model
  projections of the flag `DoseLog.manual` already carries.
- `onPlanReminder` deliberately writes no log row. It is a reminder, so it gets
  reminder semantics — that is the honest version of play-02's "later" control
  and it is the reason the SNOOZE row vocabulary stays clean.
- The widget's palette stayed in-code (with the false resource claim deleted)
  rather than adding `glance_colors.xml` files: adding two files to satisfy a
  comment would be a second source of truth, and the comment was the lie.
