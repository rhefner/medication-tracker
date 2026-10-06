# Iteration 32b — fix report (ux32, v1.36.0-ux32)

Baseline: v1.35.0-ux31 (36, 3f9a21b). Clean start (previous interrupted attempt's
unwired imports/state were reverted before this work, per task note).

## Fixes

### G1 (high) — refill deep-link to Supply card
- Route now `edit?medId={medId}&focus={focus}` (optional `focus`, default empty → null).
  `PilloMainActivity` passes it through; `HomeScreen.onEditMed` widened to
  `(Long, String?)` — refill card taps pass `"stock"`, edit-pencil taps pass `null`.
- `MedEditScreen(medId, focus, onDone)`: on `focus == "stock"` and `form.loaded`,
  `LaunchedEffect` (250 ms delay) scrolls the form `formScroll` to `maxValue`
  (Supply card is last) and `FocusRequester.requestFocus()` on **Units left**
  (guarded with `runCatching`, only when stock tracking is on). One-shot via
  `focusDone` flag.
- Numeric keyboard (`KeyboardOptions(keyboardType = Number)` + `singleLine`) added to
  Units left, Refill at, and the interval Days field (all previously lacked it).

### G2 (high) — MISSED renders distinctly from DUE
- `DoseActionsBlock` pending layer: MISSED now shows a small error-tinted
  `Text("Missed")` (labelSmall, `colorScheme.error`) above the buttons and the Take
  button relabels to **"Take now"**. Slot widens 132dp → 150dp for MISSED only.
- Dead code rewired: the unreachable `StatusChip('Missed')` branch (resolved layer
  guarded on `listOf(TAKEN, LATE, SKIPPED)`) — MISSED never enters the resolved
  layer; the badge moved into the pending layer where it actually renders.
  `StatusChip` kept for genuinely-resolved statuses (Upcoming fallback intact).

### G3 (medium) — tap-to-edit time chips
- Chip body tap no longer deletes: it opens the TimePicker prefilled to that chip's
  time (`editingTime`/`pickerInitial` state), OK (`"Set time"`) replaces it in place.
- Removal moved onto the trailing Close icon only (32dp Box + `semantics`
  contentDescription `"Remove <time>"` — name names the time, e.g. "Remove 8:00 AM").
- `+ Add time` prefills the dial with the last-added time (`times.maxOrNull()`) or 8:00.

### G4 (medium) — interval presets + date anchor
- FilterChip row `1d / 2d / 3d / 7d` sets `daysText` (exact-match selection);
  the numeric Days field stays (digit-filtered, max 3 chars, numeric keypad).
- "Starts" row: current anchor (`form.anchorEpochDay` ?: today) formatted
  "Each interval restarts from EEE, MMM d, yyyy" + trailing calendar `IconButton`
  opening `DatePickerDialog` (UTC epoch-day round-trip; OK sets
  `anchorEpochDay` via `form.copy` — no new VM setter needed, the form-state
  pattern already covers it).
- Bonus per spec: "Next: EEE MMM d · h:mm a" preview line under both.

## Verification (gate)

- `./gradlew testDebugUnitTest assembleDebug --no-daemon` → **BUILD SUCCESSFUL**,
  **45 tests, 0 failures** (Adherence 6, CsvRoundTrip 7, HistoryFilter 7, PrnDedup 6,
  ScheduleDst 4, Schedule 9, StockLogic 6).
- aapt2 badging head -1:
  `package: name='com.hefner.pillo' versionCode='37' versionName='1.36.0-ux32' platformBuildVersionName='15' platformBuildVersionCode='35' compileSdkVersion=35`
- APK: `app/build/outputs/apk/debug/app-debug.apk` — sha256
  `8b90925aaa915dfe2673f20260605a1e4eea5a8f0cceaa8451ddc4147f278829`, 19,692,934 bytes.

Notes: TimePicker `is24Hour` param kept explicit (`settings.clock24h`), matching the
ux29 D3 finding. Anchor deferral was **not** needed — the picker wired through the
existing `MedForm.anchorEpochDay` field in < 20 lines.
