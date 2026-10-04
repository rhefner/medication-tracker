# Iteration 4 — reliability fixes (v1.8.0-ux4, versionCode 9)

Branch `ux-hardening`. Resolves all five findings in `docs/iter3-review.json`.

## A1 — alarm chain dies silently (HIGH)
`alarm/AlarmReceiver.kt`:
- `handle()` now arms the **next occurrence BEFORE** posting the notification
  (`scheduler.scheduleNext(...)` runs first), so a throw during notify can never
  leave the chain unarmed.
- `onReceive` catch is no longer empty: logs `Log.w(TAG=…)` **and** schedules a
  safety re-arm via `scheduleSnooze` at now+5 min (same slot key, so the
  staleness/tolerance check on the re-fire tolerates the shifted instant).
- New `ACTION_CHAIN_KEEPER`: a 24 h repeating inexact alarm
  (`AlarmScheduler.scheduleChainKeeper()`, armed/refreshed from
  `AppContainer.rescheduleAllAndFireMissed` → app start + boot receiver) whose
  receiver re-runs `rescheduleAllAndFireMissed`. A chain that died silently is
  revived within ≤24 h even if the app is never opened.

## A2 — no timezone re-arm (HIGH)
- `AndroidManifest.xml`: BootReceiver intent-filter now also listens for
  `android.intent.action.TIMEZONE_CHANGED` and `android.intent.action.TIME_SET`
  → `PilloApp.restartAlarms()` → full `rescheduleAllAndFireMissed` re-arm pass.
- `BootReceiver.kt` accepts those two extra actions (`Intent.ACTION_TIME_CHANGED`
  is the platform constant for `TIME_SET`).
- `AlarmReceiver.handle` staleness check relaxed: a MAIN firing is "fresh" if any
  `occurrencesOn(slotDate)` moment is within **±2 h** of the armed slot (was an
  exact epoch-millis match), so DST-gap/timezone-shifted firings notify instead
  of being dropped.

## A3 — custom sound ignored on notify path (MED-HIGH)
`alarm/AlarmNotifier.kt`:
- `show(...)` takes `soundUri: String? = null`; callers pass it — `AlarmReceiver.handle`
  reads `container.settings.snapshot.alarmSoundUri`, and `Repository.rescheduleAllAndFireMissed`
  passes `settings.snapshot.alarmSoundUri`.
- Channel id is now **versioned per sound uri**: base `pillo_alarms_v2` (old
  `pillo_alarms` deleted on upgrade) plus `pillo_alarms_v2_<uriHash>` variants;
  `ensureChannel` deletes channels bound to a different sound and creates the
  variant with `USAGE_ALARM` AudioAttributes, and the builder also gets
  `setSound(uri, USAGE_ALARM)` (deprecated Int overload; channel carries attrs).

## A4 — PRN double-tap drains stock (MED)
- `domain/PrnDedup.kt`: pure `isDuplicate(lastActionAtMillis, actionAtMillis, window)`
  — dedup window 60 s, abs-delta (tolerates clock skew).
- `Repository.logDose`: for `prn=true`, queries `dao.lastPrnLog(medId)` (new DAO
  query, `prn = 1 ORDER BY actionAt DESC LIMIT 1`) and returns inside the window.
- `PrnDedupTest.kt`: 4 unit tests (inside-window, outside-window, no-previous,
  negative-skew).

## A5 — delete/disable leaves armed alarm + pinned notification (MED)
- `AlarmScheduler`: per-med `armed` registry (medId → (slot, kind) set); new
  `cancel(medId)` cancels every tracked PendingIntent via rebuilt `pendingIntent`.
- `Repository.deleteMedication`: `scheduler.cancel(id)` + `AlarmNotifier.cancel(context, id)`
  before the DAO delete.
- `Repository.saveMedication`: dead identical branches collapsed — active+live
  schedule → `scheduleNext`; inactive/PRN/dormant → `cancel` alarm + notification.

## Verification (exact outputs)
1. `./gradlew testDebugUnitTest assembleDebug --no-daemon` → **BUILD SUCCESSFUL in 57s**.
   Test XMLs: AdherenceTest 6, PrnDedupTest 4, ScheduleTest 9, StockLogicTest 6 =
   **25 tests, 0 failures, 0 errors** (21 baseline kept, 4 added).
2. `aapt2 dump badging app-debug.apk` line 1:
   `package: name='com.hefner.pillo' versionCode='9' versionName='1.8.0-ux4' …`
3. APK `app/build/outputs/apk/debug/app-debug.apk`:
   sha256 `33f815865949899a201d968893988a730367ee22ea9740fd39d8d2cb3a952b56`,
   17,819,810 bytes.
4. Known limitation: `cancel(medId)` only sees alarms armed during the current
   process lifetime (no on-disk arm ledger) — the 24 h chain keeper covers the
   cross-restart case.
