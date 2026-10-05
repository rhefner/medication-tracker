# Iteration 29b fix report (v1.33.0-ux29)

Branch `ux-hardening`, parent review: `docs/iter29-review.json`.

## Fixes applied

### D1 (HIGH) — Alarm dock insets + rhythm — `AlarmActivity.kt`
- Pinned bottom dock Column now `Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp)` — Take/Skip/snooze can never sit under the navbar or IME (was bare `padding(20.dp)`).
- Spacing normalized to 8/16: outer 20dp→16dp, trailing spacer before the "Default N min" footnote 12dp→8dp (interior 16/8 kept). Removed the last 12/20 steps from the dock.
- Landscape: identity column keeps `weight(1f) + verticalScroll`; the dock is a fixed-height sibling below it, so on short (landscape) screens the identity block shrinks/scrolls and the dock keeps its full height — structurally safe, no further change needed.

### D2 (MED) — Editor chip rhythm — `MedEditScreen.kt`
- Dropped `heightIn(min = 48.dp)` from ScheduleType and day-of-week FilterChips (M3 default 32dp chip height; chip default minimum keeps the touch target).
- Day-pill horizontal scroll row wrapped in the alarm's edge-fade Box pattern: 56dp-min Box, row `align(CenterStart)` with 8dp horizontal padding, two 24dp `Brush.horizontalGradient` transparent→surfaceVariant overlays.
- Reminder times converted to dismissible `AssistChip`s (label = formatted time, `trailingIcon` = `Icons.Default.Close`, contentDescription "Remove time"; chip click removes the time) + a `FilledTonalButton` "+ Add time" pill (48dp min height, horizontally scrollable row). Same `vm.update` callbacks as before.

### D3 (MED) — Time picker dialog — `MedEditScreen.kt` (~L448)
- Raw `TimePicker` in the AlertDialog text slot kept but placed in a `Column { TimePicker(...) }` (M3 dialog content slot), confirm = `Button("Add")` / dismiss = `TextButton("Cancel")` in `confirmButton`/`dismissButton`.
- `rememberTimePickerState(12, 0, settings.clock24h)`: verified against `material3-release.aar` 1.3.1 (BOM 2024.12.01) via `javap` — there is exactly ONE overload `rememberTimePickerState(int, int, boolean, …)`; `is24Hour` is NOT deprecated in this version (the locale-based `TimeFormat.is24HourFormat` is an internal helper, not a replacement overload), so the three-arg form is the non-deprecated one and is kept, honoring `clock24h`.

### D4 (MED) — Swatch a11y — `MedEditScreen.kt` (Color row)
- Each swatch: outer `Box(44.dp)` carries `selectable(selected = isSelected, role = Role.RadioButton, onClick = …)` + `semantics { contentDescription = "Color ${idx+1}" }` (no color-name list exists in the codebase — only raw ARGB longs in `MedEditViewModel.PilloColors` — so "Color 1..7"); inner 36dp Box keeps fill + 3dp primary selection ring and sits inside the clickable area, so TalkBack announces label + checked state and visual/active states agree.

## Verification

- Gate: `./gradlew testDebugUnitTest assembleDebug --no-daemon` → **BUILD SUCCESSFUL** (first run failed on a missing `Brush` import; fixed, second run green).
- Tests: **45/45, 0 failures** (Adherence 6, CsvRoundTrip 7, HistoryFilter 7, PrnDedup 6, ScheduleDst 4, Schedule 9, StockLogic 6).
- `aapt dump badging app-debug.apk | head -1`:
  `package: name='com.hefner.pillo' versionCode='34' versionName='1.33.0-ux29' platformBuildVersionName='15' …`
- APK: `app/build/outputs/apk/debug/app-debug.apk` — 19,643,782 bytes, sha256 `2142fec3832929939ca088428501207bd177abc2132b92b7ad290b9350316ff2`.
- Pre-verify HEAD: `e6278db` (v1.32.0-ux28 baseline).
