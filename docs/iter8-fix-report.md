# Iteration 8 — Data-safety hardening (v1.12.0-ux8, versionCode 13)

Branch `ux-hardening`, baseline v1.11.0-ux7 (c417648).

## F1 — Room schema v2 with real migration + unique index
- `data/PilloDatabase.kt`: `@Database` version 1 → 2, `exportSchema = true`; schema
  JSON exported to `app/schemas/com.hefner.pillo.data.PilloDatabase/2.json`
  (ksp arg `room.schemaLocation` added in `app/build.gradle.kts`).
- `DoseLogEntity` now declares `Index(medId, scheduledAt, unique = true)` — DB-level
  dedup backstop. `insertLog` switched to `OnConflictStrategy.REPLACE` so a
  concurrent double-write on the same slot replaces instead of throwing.
- `MIGRATION_1_2`: first `DELETE ... WHERE id NOT IN (SELECT MAX(id) ... GROUP BY
  medId, scheduledAt)` (collapses legacy duplicates, incl. repeated PRN rows at
  scheduledAt = -1, keeping the newest), then `CREATE UNIQUE INDEX IF NOT EXISTS
  index_dose_logs_medId_scheduledAt`.
- `fallbackToDestructiveMigration()` removed; `.addMigrations(MIGRATION_1_2)` only.

## F2 — Transactional log+stock writes
- `Repository` now takes the `PilloDatabase` (dao obtained from it; `PilloApp.kt`
  wiring updated) and wraps:
  - `logDose`: dedup-check → insert → stock decrement in one `db.withTransaction`
    (refill notification fired after commit);
  - `undoDose`: log delete + stock restore in one transaction;
  - `saveMedication` / `deleteMedication`: DB writes in a transaction, alarm
    teardown outside it.

## F3 — Deterministic cancel survives restart
- Verified already satisfied since ux7: `AlarmScheduler.cancel(medId, schedule)`
  takes the schedule and deterministically rebuilds the next-4-slot MAIN/SNOOZE
  PendingIntents (codes/data derived purely from medId+slot+kind), and both
  `deleteMedication` and inactive-`saveMedication` pass the schedule. No change
  needed beyond moving the reads/writes into a transaction (F2).

## Verification
- `./gradlew testDebugUnitTest assembleDebug --no-daemon` → BUILD SUCCESSFUL;
  27 unit tests (6+6+9+6 across Adherence/PrnDedup/Schedule/StockLogic), 0 failures.
- aapt: `package: name='com.hefner.pillo' versionCode='13' versionName='1.12.0-ux8' ...`
- app-debug.apk sha256 `128a2ecf9b2e9ec5974e4ed855cf21e02623ed76d2baeb03ace220ebd6eec325`, 17,852,586 bytes.
