# Iteration 18b — fix report (v1.22.0-ux18)

## Fixes applied (all 4 from iter18-review.json)

- **R1 (MED) export off-main** — `SettingsViewModel.exportCsv` is now `suspend fun … = withContext(Dispatchers.IO)` (mirrors `importCsv`); the two `runBlocking` DB reads are gone. `SettingsScreen` export launcher wraps the call in `scope.launch { runCatching { viewModel.exportCsv(...) } }` like the import launcher, so the snackbar still reports success/failure.
- **R2 (MED) unbounded history** — `HistoryViewModel` now streams `observeLogsSince(System.currentTimeMillis() - 90d)` instead of `0L` (window computed once at VM construction). Filters unchanged (they operate on the windowed list). UI unchanged per brief (no info line in header).
- **R3 (LOW) import N+1 + export order** — `PilloDao` gained `getAllMedsOrdered()` (`SELECT * FROM medications ORDER BY name COLLATE NOCASE`); `Repository.getAllMeds()` (export path) and `importAll` now use it, so export row order is deterministic. `importAll` preloads `medMap` once from `getAllMedsOrdered().associateBy { it.name }` and uses/updates that map for med upserts and log-row resolution (per-row `findMedByName` removed; new meds re-keyed with the DB-assigned id from `upsertMed`).
- **R4 (LOW) DST edges** — `Schedule` gained a private `resolve(ldt, zone)`: gap → `transition.instant` (fire at the start of the gap, not an hour late); overlap → `withEarlierOffsetAtOverlap()` (pinned to first wall-clock pass, deterministic). Non-transition times pass through plain `atZone` — ScheduleTest runs on UTC (no transitions) and still passes unchanged.

## Verification

- Gate: `./gradlew testDebugUnitTest assembleDebug --no-daemon` → **BUILD SUCCESSFUL**, **27 tests / 0 failures** (AdherenceTest 6, PrnDedupTest 6, ScheduleTest 9, StockLogicTest 6).
- `aapt2 dump badging` head -1: `package: name='com.hefner.pillo' versionCode='23' versionName='1.22.0-ux18' platformBuildVersionName='15' platformBuildVersionCode='35' compileSdkVersion='35' compileSdkVersionCodename='15'`
- APK: `app/build/outputs/apk/debug/app-debug.apk` — 19,575,019 bytes
- sha256: `6dbbe68ce7f7fdc96c18f51e0ee946909ad1c692c2f267f9aab71ba02c06bb08`

## Notes / residuals

- 90-day window is computed per-VM-instance (process start), not per-subscription; a process alive >90d would widen the window (acceptable at phone-uptime scale).
- `dao.getAllMeds()` (unordered, used by `rescheduleAllAndFireMissed`) kept intact per brief; only export/import paths switched to the ordered query.
- R3 log-row matching still keys on med *name* (unchanged behavior), but via the preloaded map — name-rename mis-attribution would need a medId-keyed CSV column, out of scope here.
