# Iteration 37 fix report — v1.41.0-ux37 (versionCode 42)

Baseline: `902d633` (docs: ux-loop ledger iteration 36, tag v1.40.0-ux36 = `9bc8cba`).
Code commit: this fix; tag `v1.41.0-ux37` (annotated, on the code commit).

Review source: `docs/iter37-review.json` — 6 issues (3 high / 3 med). All 6 shipped.

## Findings (all 6 done)

1. **Issue 0 — the panel grammar reaches every list (vs play-04/07).**
   ux36's `RowGroupPanel` lived inside `MedsScreen.kt` and had exactly two call
   sites. It is now `ui/components/RowGroupPanel.kt` with three exports and five
   consumers:
   - `RowGroupPanel(rows: List<Pair<Modifier, @Composable () -> Unit>>)` — one
     `Surface` on `shapes.medium` (the 20dp card rung, same as ux36) whose `Column`
     draws row CONTENT with an `outlineVariant` hairline between adjacent rows and
     none above row 0 or below the last. `animateItem()` rides each row's own
     modifier because Compose 1.7.6 has no `item(modifier =)` overload.
   - `PanelStrip { … }` — the same surface with no internal dividers, for control
     groups (a hairline between a label and its own switches would claim they are
     two rows).
   - `AddRow("+ …", onClick)` — play-07's '+ Add Trackers' row inside a panel.
   Consumers: Home day buckets (`panel-<label>`) and the PRN block (`panel-prn`,
   with a new `PrnRowContent` so the panel owns the radius), History day groups
   (`panel-day-<label>`, `HistoryRowContent`), Calendar selected-day slots
   (`panel-selected-<date>`, `SlotRowContent`), Settings' Data rows (`BackupRow`s),
   Meds (unchanged, now via the shared file). Home's celebration / refill / battery
   / missed cards stay `Card`s — per the fix text those are alerts, not list rows.

2. **Issue 1 — brand consumption finishes (vs play-02/04).**
   No new tokens beyond dark `secondaryContainer`, which the fix text named.
   - `DarkColors` gains `secondaryContainer = DarkBrandBlueContainer (0xFF1B2E5E)`
     / `onSecondaryContainer = DarkBrandBlueOnContainer (0xFFDCE4FF)`, so the dark
     selection disc is blue instead of falling back to grey.
   - `PilloBrand.blueOnSurface` (light `0xFF1C3CA0`, dark `0xFFA9C3FF`) is the
     legible-ink rung: bright brand blue is ~1.6:1 on navy, so "read brand.blue for
     selection" would have shipped invisible ink. Two rungs off one token.
   - Ink sites switched off `colorScheme.primary` (= green in dark): Home's
     today-progress ring, the Due/Upcoming `StatusChip` ink, the DUE row wash, and
     Calendar's selected + today day cells. Green stays the TAKEN semantic —
     `secondary` in dark / `primary` in light at the three Taken sites (Home chip,
     History stripe + `StatusBadge`, Calendar `SlotStatus.TAKEN`) — so blue =
     "you are here / adherence", green = "taken", in both schemes.
   - `isSystemInDarkTheme` remains at 1 site (`ui/theme/Theme.kt`'s themeMode
     resolution); screens keep reading `pilloBrand().isDark`.

3. **Issue 2 — the alarm poster answers the questions play-02 asks.**
   All four sub-fixes in the fix text's order, inside `AlarmActivity.kt`:
   - **(a)** an eye + "View medications" + chevron pill between the clock and the
     dock (`Visibility`/`ChevronRight`, 48dp min), calling `openDayPlan()`: starts
     `PilloMainActivity` and finishes the alarm writing NOTHING. A view is not a
     dose decision, so no row, and the 30-min expiry stays armed so the dose is not
     silently abandoned. The label counts honestly (`View 3 medications`) when
     several slots are unresolved.
   - **(b)** "Skip dose" → **"Skip all"**, resolving the whole window: every active
     non-PRN med's slots in `[slotMillis − 30 min, slotMillis]` with no log row.
     Each one gets its OWN `logDose(SKIPPED)` + `scheduler.cancel` + `Notifier.cancel`
     — the exact row a single Skip used to write, just per slot. Window enumerated by
     the new `Schedule.recentOccurrences(upTo, since)` (bounded walk, `MAX_RECENT_SLOTS
     = 64`, so an INTERVAL med with a long gap can't loop over months). The dock
     caption says what it does ("Skip all logs N doses as skipped").
   - **(b cont)** "Reschedule" is a real action, not a snooze chip: `TimePicker`
     sheet, "Ring then" → `complete(SNOOZED, minutesUntil(h, m))`, reusing the
     existing `scheduler.scheduleSnooze`. A picked clock time already passed today
     means tomorrow (`minutesUntil`), so the promise is never wrong.
   - **(c)** dock unchanged: 56dp buttons, `shapes.large`, pinned under
     `navigationBarsPadding`/`imePadding`, ux33 poster ramp and ux36 theme-safe
     brand tokens untouched.
   - **(d)** the frozen "Due N min ago" is fixed by a 30s Handler tick
     (`TICK_EVERY_MILLIS`, same mechanism as `HomeViewModel`'s) publishing
     `ticker`/`unresolvedSlots` state into the composition, so `overdueMin` and the
     headline branch are recomputed rather than read once.
   Also: the poster's 5 snooze chips now route through `onReschedule`, so one code
   path re-arms the ring.

4. **Issue 3 — every hero has a next action (vs play-01/05/08).**
   Home's "All caught up" gets `ctaLabel = "Add medication"` / `onCta = onAddMed`
   (the deleted FAB's route) and the PRN branch's caption now names the visible
   "+ Log dose" button instead of pointing vaguely "above". Calendar's "Nothing
   scheduled" gets `ctaLabel = "Jump to today"` / `onCta = viewModel.goToday()`.
   Both keep the 280ms scaleIn entrance, so all four heroes stay on cadence.

5. **Issue 4/5 — one add owner per list.**
   Home's `FloatingActionButton` and its import are gone; the first chronological
   day bucket owns a single `AddRow("Add medication", onAddMed)` as row 0
   (`groupLabelIndex[label] == 0`, so exactly one instance). The welcome card and
   the hero CTA are the only other variants, as the fix text scoped. No FAB remains
   anywhere in `app/src/main` (grep: 0), matching play-06/07.

6. **Issue 6 — History becomes a destination (vs play-04's Record).**
   - Row → detail sheet ("View details"): med, scheduled vs logged time, action,
     and it shows a `Back-dated` marker; Undo stays inline and keeps today's gate
     (`scheduledAt > 0 && dayLabel == todayLabel`).
   - "Add past dose" (`AddRow` in the list, available only when there is a window
     and an active med to attribute to): med + day + `TimePicker` sheet →
     `Repository.logManualPastDose`, which writes ONE real `TAKEN` row keyed to the
     picked slot, decrements managed stock exactly like any other take, and
     deliberately does NOT call `scheduler.scheduleNext` (a past entry must not
     re-anchor the future schedule).
   - Streak honesty: `DoseLog.manual` (derived by `LogKinds.isBackdated` — more
     than 1h past its slot, so clock skew is not a back-fill) is filtered out of
     `Adherence.windowDays`' taken credit. History labels it, CSV keeps it, the
     streak does not buy it. The calendar's past-day Take/Skip guard is untouched,
     so the only honest past entry is this one.
   - Share: `Share` icon in History's top bar writes the log CSV to `cacheDir`
     (reuse of `SettingsViewModel.exportCsvTo`) and sends a
     `content://…fileprovider` `ACTION_SEND`; `FileProvider` registered with
     `exported=false`, `grantUriPermissions=true` and `xml/file_paths.xml` exposing
     cache only. No storage permission, no `file://` URI.

## Deviations / notes

- **Test suite grew 45 → 51.** The constraint "45-test suite must stay green" is
  met (all 45 originals pass unchanged); `Ux37DomainTest` adds 6 tests for the two
  brand-new domain rules this iteration introduced (`recentOccurrences` window
  enumeration + manual back-fill streak exclusion), which had no coverage and were
  exactly the parts the alarm/History fixes rest on.
- **The fix text's "(a) … launching the day's plan (startActivity(PilloMainActivity)
  with the day route)"**: the Activity launch is exactly as specified; the "day
  route" is the plain launch. `PilloMainActivity` has no per-day route today (its
  intent extras are `med`/`focus` only), so inventing a deep link would have been
  new architecture outside the fix text's scope. The user lands on the app they were
  in, which is where the day's plan lives.
- **`blueOnSurface` is a second rung of the existing brand-blue token, not a new
  hue.** Bright `brand.blue` fails contrast as dark ink; shipping it per the fix
  text's literal wording would have produced invisible Due-chip ink. The rule is
  documented once in `PilloBrand`.
- **Dark `secondaryContainer` is blue, so `primaryContainer`/`secondary` remain the
  only green fills** — the green "taken" semantic survives on `secondary` in dark
  (Home chip, History stripe, Calendar slot) instead of `primary`.
- `PanelStrip` (not `RowGroupPanel`) is used for Settings' Appearance/Reminders/
  Behavior control groups. The fix said "rows per named section"; a hairline
  between a label and its own switches would divide one control row in two, so the
  divider-free variant exists for that case and is documented at its call site.
- `unresolvedWindow` is cached on the Activity so the ticker's count and the
  "Skip all" enumeration read the same refresh, and the poster never performs DB
  work during composition.
- Compose constraint respected everywhere: `animateItem()` on content modifiers,
  no `item(modifier=)`, `rememberMotionReduced()` untouched (no new motion added;
  the new sheets reuse existing dialog/sheet motion).

## Verification

- `./gradlew testDebugUnitTest assembleDebug` — BUILD SUCCESSFUL, **51/51 tests,
  0 failures, 0 errors** (test-results XML parsed across 8 classes: Adherence 6,
  CsvRoundTrip 7, HistoryFilter 7, PrnDedup 6, ScheduleDst 4, Schedule 9,
  StockLogic 6, Ux37Domain 6). The 45 pre-existing tests are all still present and
  green.
- APK: `app/build/outputs/apk/debug/app-debug.apk`, 20,059,612 bytes,
  sha256 `ec22dacf1ca11a01e86b606da61bf80bc1f6f8588c42ffbe3bba675304811e9f`,
  `versionName="1.41.0-ux37"`, `versionCode=42`.
- Grep audits: `RowGroupPanel` consumers 1 file → 5 screens (Home 2, History 1,
  Calendar 1, Settings 1, Meds 2 via shared file); `FloatingActionButton` in
  `app/src/main` → 0 (was 1 in Home); `isSystemInDarkTheme` outside `ui/theme/` →
  0; `View medications` / `Skip all` / `Reschedule` now present (were 0 hits);
  `HeroEmptyState` ctaLabel sites: Home 1, Calendar 1, Meds 2, History 1 — all four
  screens have CTA-bearing heroes.
- Screenshots were not regenerated in this run (no device/emulator/`adb` in the
  loop's environment); verification is build + tests + grep-level token audits and
  the play-NN references cited per fix.
