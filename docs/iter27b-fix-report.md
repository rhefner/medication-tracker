# Iteration 27b — fix report (ux-hardening, v1.31.0-ux27)

Baseline: v1.30.0-ux26 (31) @ 7641522 → v1.31.0-ux27 (32).

## Fixes applied

### B1 — StatCard cramming (medium)
`ui/components/StatCard.kt` + Home usage. Added `twoRow: Boolean = false`. Home now
passes `twoRow = true`: Row1 = Next-alarm leading + Today ring, Row2 = Adherence % +
streak (12dp gutter between rows). Percent and streak texts (and the Next-alarm
value) gained `maxLines = 1` + `TextOverflow.Ellipsis`. History keeps the single-row
default (`twoRow` untouched there).

### B2 — Calendar cells (medium)
`ui/calendar/CalendarScreen.kt` + `CalendarViewModel.kt`:
- (a) `clickable` moved onto the outer cell Box (full `weight(1f)`×`aspectRatio(1f)`
  hit box) with `heightIn(min = 48.dp)` floor; padding/disc moved inside the cell.
- (b) Heat tint is now a 5dp dot BELOW the day number (primary alpha ramp ≤.55 kept),
  so it can never collide with the today (secondaryContainer) / selected
  (primaryContainer) disc fills.
- (c) `AssistChip("Today")` beside the month title (shown when viewing a non-current
  month) → `viewModel.goToday()` jumps to the current month and selects today.
- (d) `nextMonth()` clamped: refuses to advance past current month + 12.

### B3 — History action slot (medium)
`ui/history/HistoryScreen.kt` rows restructured to mirror Home's DoseRow: leading
4dp stripe + `Column(weight(1f))` {medName maxLines=1 Ellipsis; day·time bodySmall
maxLines=1 Ellipsis} + trailing `Row(widthIn(min = 132.dp), spacedBy(4.dp))` holding
the Undo TextButton (when `scheduledAt > 0`, undo callback wiring unchanged) and the
StatusBadge.

### B4 — Dose icon chip (low)
New shared `ui/components/MedIconChip.kt`: `MedIconChip(iconKey, colorArgb, size =
44.dp, dimmed = false)` — 44dp circular backing at tint α .14, 22dp glyph at full
alpha. Tint rule: custom colour used only if its alpha channel ≥ 0.5, else falls back
to `colorScheme.primary`. `dimmed` dims the WHOLE chip (graphicsLayer α .6 on the
Box, 300ms tween), not the glyph. Converted sites (4): Home DoseRow, Home PRN cards,
Calendar SlotRow, Meds MedRowCard. The old per-site `tint = Color(colorArgb)…` +
per-glyph `graphicsLayer` alpha hacks are gone.

## Verification
- `./gradlew testDebugUnitTest assembleDebug --no-daemon` → **BUILD SUCCESSFUL in 1m 7s**, 45 tasks.
- Unit tests: **45/45 passed, 0 failures** (7 classes × testcases in test-results XML; 6+7+7+6+4+9+6 = 45).
- `aapt2 dump badging` head -1: `package: name='com.hefner.pillo' versionCode='32' versionName='1.31.0-ux27' platformBuildVersionName='15' platformBuildVersionCode='35' compileSdkVersion='35' compileSdkVersionCodename='15'`
- APK: `app-debug.apk` **sha256 `67a682860a5fd4c166ccdd4214e02a8b13a832a26e569aa93e4e87afeba4225b`**, **19,643,778 bytes**.
- `git log -1`: (see commit created with this report).
