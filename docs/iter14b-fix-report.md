# Iteration 14b fix report (v1.18.0-ux14)

Branch `ux-hardening`, baseline 22ee686 (v1.17.0-ux13, versionCode 18).

## Fixes implemented (from docs/iter14-review.json)

- **N1 (MED) — stale alarms when no next slot.** `AlarmScheduler.scheduleNext` now calls
  `cancel(medId, schedule)` in the null-`nextOccurrenceAfter` branch instead of a plain
  `return`, so an expired/shape-changed schedule tears down its armed MAIN/SNOOZE alarms.
- **N2 (MED) — armed-slots persistence.** Armed `(slot, kind)` pairs are mirrored per medId
  into SharedPreferences (key `armed_<medId>`, comma-separated `slot:kind` entries, FIFO cap
  of 32) on every `arm()`; `cancel()` merges the persisted pairs into the cancel candidates
  and clears the key, so cross-restart cancels (delete/disable/expire) reach snooze
  re-fires armed by a previous process.
- **N3 (MED) — settings race at cold start.** `AlarmActivity.onCreate`'s lifecycleScope
  block now awaits `container.settings.refresh()` before reading the snapshot, so a
  boot/keeper-launched alarm UI cannot ring with stale defaults (system sound/theme/12h).
  `container.start()` already awaited refresh for `restartAlarms` (verified, unchanged).
- **N4 (LOW) — adherence percent rounding.** `Adherence.percent` uses
  `Math.round(taken * 100.0 / scheduled).toInt().coerceAtMost(100)` (nearest percent, doc
  contract). `coerceIn(0, scheduled)` in `windowDays` left as-is (data-error guard).
  `AdherenceTest` expectation updated 87 → 88 (7/8 = 87.5% rounds to 88).

## Verification

- `./gradlew testDebugUnitTest assembleDebug --no-daemon` → **BUILD SUCCESSFUL**, 27 tests, 0 failures.
- APK: `app/build/outputs/apk/debug/app-debug.apk` — 19,553,918 bytes
- SHA-256: `dac0cf390dc3a54fa8dada60c12563545f9e2c07bfaa6567c94998ba99cf8e51`
- aapt badging head -1: `package: name='com.hefner.pillo' versionCode='19' versionName='1.18.0-ux14' platformBuildVersionName='15' ...`
- Baseline commit before this work: `22ee686 docs: ux-loop ledger iteration 13`
