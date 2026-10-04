# Iteration 11 fix report — v1.15.0-ux11 (2026-10-04)

Branch `ux-hardening`. All five iter11-review.json findings fixed.

## K1 (low) — stale PRN scheduledAt comments
`PilloDatabase.kt` (entity index comment + `scheduledAt` KDoc) and `Repository.kt`
(`logDose` KDoc) now state PRN rows key on `actionAtMillis` (unique per action),
not the removed `-1` sentinel. Comment-only.

## K2 (medium) — dead PRN undo in the UI
- `HistoryScreen.kt`: Undo gate is now `if (row.log.scheduledAt > 0)` — PRN rows
  (PRN undo is supported by `undoDose` — the (medId, actionAtMillis) row deletes and
  restores stock).
- `HistoryViewModel.undo`: comment fixed ("scheduled or PRN — PRN rows key on their
  action millis"); passes `log.scheduledAt` (unchanged, which is correct for PRN rows
  since scheduledAt mirrors actionAt).

## K3 (high) — idempotent medication re-import
`SettingsViewModel.importCsv`: each med row now looks up `findMedByName(r[0])` first.
Existing name → `existing.copy(...)` reuses the row's `id` (upsert via REPLACE on the
autoGenerate PK, updated fields applied); new name → fresh `MedicationEntity`.
Re-import no longer duplicates medications.

## K4 (medium) — snackbar/result gating
- `Repository.logDose` → `Boolean` (true = row written, false = deduped by the slot
  guard or the PRN double-tap window). Same for `undoDose` (true = row deleted).
- `HomeViewModel` take/skip/takePrn: success snack only when written; else
  "Already logged". `undo`: "Entry reverted" only when deleted, else "Nothing to undo".
- `CalendarViewModel.setSlot`/`undo`: same gating ("Already logged" / "Nothing to undo").
- `AlarmActivity.complete` and `AlarmReceiver` quick-log call the Booleans but ignore
  the result (no snackbar there) — compiles unchanged.

## K5 (medium) — round-trip-safe CSV
- `exportCsv`: `scheduledAt` and `takenAt` are written as RAW EPOCH MILLIS (the
  minute-precision display formatting is gone entirely — no zone/format round-trip).
  PRN rows export with scheduledAt == takenAt (matches the PRN log shape). Section
  headers (`# medications`, `# dose_log`) and RFC-4180-style quoting unchanged.
- `importCsv`: parses the two time columns with `toLongOrNull()` (unparseable rows are
  skipped). Column order `scheduledAt,takenAt,med,action,prn` matches the export
  exactly; import + export were rewritten together so export→import preserves the
  exact (medId, scheduledAt) key — no same-minute collapse, PRN rows re-import with
  `prn=true` intact so Adherence still filters them out of the scheduled count.

## Version
`app/build.gradle.kts`: versionCode 15 → 16, versionName 1.14.0-ux10 → 1.15.0-ux11.

## Verification (all run post-change, JDK 17 toolchain, --no-daemon)
- Gate `./gradlew testDebugUnitTest assembleDebug`: **BUILD SUCCESSFUL**; 27/27 unit
  tests, 0 failures (Adherence 6, PrnDedup 6, Schedule 9, StockLogic 6).
- APK `aapt2 dump badging` head-1: `package: name='com.hefner.pillo'
  versionCode='16' versionName='1.15.0-ux11'`
- APK sha256: `5539bd53c3179d4ec39b68534d10136a52a6cfc08a59f1c3ec89ed39209fbb6d`
- APK size: 17,852,586 bytes
- `git log -1` before commit: `843a60d docs: ux-loop ledger iteration 10` (baseline
  HEAD for this iteration).
