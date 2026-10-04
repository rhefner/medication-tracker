# Iteration 6 — second-pass fix report (v1.10.0-ux6, versionCode 11)

Branch `ux-hardening`. Addresses findings 1–5 of `docs/iter6-review.json`, cheap/high-value
parts only. Deferred by scope: Room schema version bump / migration / exportSchema, the
persistent armed-alarm registry (deterministic cancel-by-rebuild implemented instead),
and `db.withTransaction` wrapping.

## C1 (HIGH) — Chain keeper self-starvation → fixed
`alarm/AlarmScheduler.kt` `scheduleChainKeeper()`:
- Re-arm now happens **only** if the keeper PendingIntent is absent (`FLAG_NO_CREATE`
  probe) or the persisted arm timestamp is >23 h old. The "last armed at" timestamp is
  persisted in `SharedPreferences("pillo_alarms")` key `keeper_armed_at` (a fresh
  process without a stored timestamp re-arms once, then stops sliding the horizon).
- `setRepeating` replaced with a **single** `setExactAndAllowWhileIdle` 24 h tick
  (exact, Doze-piercing).
- `AlarmReceiver.onReceive` CHAIN_KEEPER branch now arms the NEXT tick from the tick
  itself (via `scheduler.scheduleChainKeeper()` before `restartAlarms()`), so the chain
  renews from the tick, not from every incidental re-arm. With the <23 h freshness
  guard, a tick that has already fired is correctly re-armed at the next tick.

## C2 (HIGH) — staleness false-negative + catch-up holes → fixed
- `alarm/AlarmReceiver.handle`: staleness now compares the armed slot instant against
  `occurrencesOn` over **slotDate-1 … slotDate+1** (3-day window) with a widened
  ±12 h tolerance per candidate, instead of same-day-only with ±2 h. Kills the
  east/west >2 h travel false-negative (CET-armed slot landing in Denver now counts
  as fresh) and clock-jitter false-positives.
- `data/Repository.rescheduleAllAndFireMissed`: catch-up eligibility widened from
  `25 min..2 h` to `25 min..4 h`. ≤45 min overdue → ring immediately (as before);
  45 min..4 h overdue → insert a **SKIPPED** `DoseLogEntity` with
  `scheduledAt = slot, actionAt = now, prn = false` so the slot is honestly accounted
  in History/Adherence instead of vanishing. (No dedicated `MISSED` action exists in
  `DoseAction`; per task instruction, `SKIPPED` was used — the task's fallback path.)

## C3 (MED-HIGH) — sound chain → fixed
- `data/SettingsStore`: new `isPlayableSound()` probe (default-alarm URI short-circuit,
  then `RingtoneManager.getRingtone`, then `ContentResolver.openInputStream` — each in
  `runCatching`). Applied **on save** (`setAlarmSoundUri` stores "" instead of an
  unresolvable URI → falls back to default) and **on read** (`refresh()` drops a
  persisted-but-now-unresolvable URI to "").
- `alarm/AlarmNotifier`: (a) `ensureChannel` deletion filter narrowed to the
  `pillo_alarms_custom_` prefix — the base `pillo_alarms_v2` channel is now never
  deleted (previously a custom sound wiped the default channel app-wide).
  (b) Channel ids: `pillo_alarms_custom_` + first 16 hex chars of SHA-256(uri) —
  collision-resistant vs the old 32-bit `String.hashCode` scheme (no more second
  sound inheriting the first sound's channel).
  (c) Comment fix: per-notification `setSound(Uri, USAGE_ALARM)` is ignored on API 26+
  (channel owns the sound); comment corrected.
- `PilloApp/AppContainer`: `start()` now runs `settings.refresh()` **before**
  `rescheduleAllAndFireMissed()` inside one sequential coroutine launch (was two
  concurrent `scope.launch` calls). Boot catch-up can no longer read the empty
  default `alarmSoundUri`.

## C4 (MED) — crash containment + deterministic cancel → fixed
- `PilloApp.kt`: `AppContainer.scope` = `SupervisorJob() + Dispatchers.Default +
  CoroutineExceptionHandler` (logs, process survives). `AlarmReceiver` builds a
  fallback scope with the same CEH+SupervisorJob when the app process is cold.
- `alarm/BootReceiver.onReceive`: `restartAlarms()` wrapped in `runCatching` +
  `goAsync()` with `pending.finish()` in `finally` — a corrupt/locked DB at boot
  degrades to "no re-arm", no process kill, no crash-retry loop.
- `alarm/AlarmScheduler.cancel(medId, schedule?)`: besides the in-process `armed` set,
  now rebuilds candidate PendingIntents **deterministically** from (medId, next 4
  schedule slots, MAIN+SNOOZE) via the same `requestCode`/intent-data derivation as
  `scheduleNext` and cancels each with AlarmManager — cancellation works after a
  process restart without the in-memory registry. `Repository.saveMedication`/
  `deleteMedication` thread the schedule/entity in (deleteMedication now fetches the
  entity before deleting the row).

## C5 (MED) — PRN dedup correctness → fixed
- `data/PilloDatabase.kt` `lastPrnLog`: added `AND action = 'TAKEN'` — a skipped PRN
  slot can no longer block a later legitimate PRN dose.
- `domain/PrnDedup.isDuplicate`: `abs(delta) <= window` → **signed** `0 <= delta <=
  window`, so a future-dated previous log (clock rolled back) never blocks a real
  dose. Documented in KDoc. Silent-drop behavior kept per task scope (60 s window).
- `test/.../PrnDedupTest.kt`: rewritten to the signed-window contract; old test that
  asserted `abs()` semantics (`t0 - 30_000` = duplicate) **reversed** to assert
  future-dated-last is NOT a duplicate; +2 tests added (identical timestamp,
  custom window width). 4 → 6 tests.

## Verification
1. `./gradlew testDebugUnitTest assembleDebug --no-daemon` → **BUILD SUCCESSFUL in 1m6s**
   (JAVA_HOME=jdk, ANDROID_HOME=sdk, --no-daemon).
2. Unit tests: **27/27 green, 0 failures, 0 errors, 0 skipped** (was 25: Adherence 6,
   PrnDedup 4→6, Schedule 9, StockLogic 6). Per-class XML: all `failures="0" errors="0"`.
3. `aapt dump badging app-debug.apk` (build-tools 35.0.1):
   `package: name='com.hefner.pillo' versionCode='11' versionName='1.10.0-ux6'`
4. `app-debug.apk`: sha256
   `de1d0725bfc261776d2c621c997d2296a7f23f1eb16bc13c41d107575e213442`, 17 836 198 bytes.

## Deferred (documented, not attempted)
- Room v2 schema: unique index on (medId, scheduledAt) + `withTransaction` + exportSchema.
- Persistent armed-alarm registry (superseded for cancel by the rebuild; still
  process-scoped for `scheduleNext` bookkeeping).
- Silent PRN-drop UI feedback (snackbar/undo) left per task scope.
