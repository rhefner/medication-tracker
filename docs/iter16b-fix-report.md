# Iteration 16b fix report (v1.20.0-ux16, 2026-10-04)

Branch `ux-hardening`, on top of 40a3d3d (v1.19.0-ux15). Fixes applied per docs/iter16-review.json.

## Fixes

1. **[P1] Calendar slot-key collision** — `CalendarViewModel.kt`: `logsBySlot` now keyed by `medId to scheduledAt` (was `scheduledAt` alone), both lookup sites (month day-loop `taken` count, `selSlots` status) look up `logsBySlot[med.id to slot]`. A log from med A at 08:00 can no longer mark med B's untaken 08:00 slot as Taken.
2. **[P2] Silent editor save failure** — `MedEditViewModel.save()` no longer silently returns: sets `saveError` ("Name is required" / "Pick at least one day" / "Invalid amount" / "Invalid interval length" / "Invalid stock count" / "Invalid refill threshold"); cleared on any field change (`update`) and at the top of each save attempt. `MedEditScreen` shows it as inline red `Text` at the top of the form; Save button stays always enabled (`enabled = form.loaded` only) — error feedback over disabled guess.
3. **[P3] History filters** — `HistoryViewModel`: `filterMedId`/`filterStatus` StateFlows folded into the `combine` (5 flows); filtering applied to the row list only (streak/adherence stay global); `StatusFilter` enum incl. PRN. `HistoryScreen`: two scrollable FilterChip rows — per-med (All + distinct med names from state) and per-status (All/Taken/Skipped/Snoozed/Expired/PRN). Default null/null = previous unfiltered behavior.
4. **[P4] Calendar past/future gating** — `CalendarViewModel`: MISSED status restricted to `sel == today` (past days render a read-only Missed badge; no action path). `CalendarScreen.SlotRow`: new `actionsEnabled = state.selected == state.today` — Take/Skip hidden off today (past backfill and future pre-logging blocked); Undo stays available on logged slots; today unaffected.

## Verification

- Gate: `./gradlew testDebugUnitTest assembleDebug --no-daemon` → **BUILD SUCCESSFUL** (1m 3s, first attempt after one import fix).
- Tests: **27/27 pass, 0 failures** — AdherenceTest 6, PrnDedupTest 6, ScheduleTest 9, StockLogicTest 6.
- APK: `app/build/outputs/apk/debug/app-debug.apk`
  - sha256: `acd50dc99e7d4d153814ab1e189f1a67ba5958d3d8532c9e22dbcadfe16463c7`
  - size: 19,558,631 bytes (build-tools 35.0.1 toolchain)
- Version bump: versionCode 21, versionName "1.20.0-ux16".
