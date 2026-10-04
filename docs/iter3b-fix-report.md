# Iteration 3b fix report — v1.7.0-ux3 (versionCode 8)

Branch `ux-hardening`, on top of `09ed606` (docs: ux-loop ledger iteration 2).

## H1 — Full untruncated dose history

Problem: History/Home/Calendar truncated the dose-log row set at the query window,
so rows older than the window were invisible (missing rows in History, wrong
slot-status on Calendar, and a risk of mis-attributed adherence if older logs existed).

Changes:
- `ui/history/HistoryViewModel.kt`: `observeLogsSince(now - 31d)` → `observeLogsSince(0L)`
  — the ROWS list is now complete (all-time). LazyColumn handles the length.
  The adherence percent/streak still uses the 30-day window via `Adherence.windowDays`
  default `window = 30` (Pillo's 30-day metric, unchanged by design).
- `ui/home/HomeViewModel.kt`: same switch to `observeLogsSince(0L)` for the full log
  set used in slot-status lookup; the adherence window itself remains 30 days.
- `ui/calendar/CalendarViewModel.kt`: `observeLogsSince(now - 100d)` → `now - 365d`.
- `Adherence.windowDays(meds, logs, today, zone, window)` already accepted an explicit
  `window` — verified it works beyond 30 (no hidden cap).
- `data/PilloDatabase.kt`: no DAO change needed — `observeLogsSince(:since)` with
  `since = 0L` already returns all rows (`actionAt >= 0`).

Test added: `AdherenceTest."windowDays supports windows longer than 30 days"` —
40 days of perfect adherence inside a `window = 45` window:
`windowDays(size 45)` → `currentStreak == 40` and `percent == 100`. (Test count 20 → 21.)

## H2 — Refill threshold notification

- `alarm/AlarmNotifier.kt`:
  - new channel `REFILL_CHANNEL_ID = "pillo_refills"` (IMPORTANCE_DEFAULT,
    name "Refill reminders", no alarm sound) + `ensureRefillChannel(context)`.
  - `showRefill(context, medName, stock)`: title "Refill <medName>", text
    "<stock> left — time to reorder", small icon `ic_launcher_foreground`,
    `setAutoCancel(true)`, CATEGORY_REMINDER; notification id =
    `(medName.hashCode() and 0x7FFFFFFF) or 0x10000000` — offset range, cannot
    collide with alarm ids derived from `medId and 0x7FFFFFFF`.
- `data/Repository.logDose()`: after stock decrement, if `oldStock > threshold &&
  newStock <= threshold` (crossing event only) → `AlarmNotifier.showRefill(...)`,
  inside the same coroutine. Old stock is re-read via `dao.getMed(med.id)`
  before `updateStock` (fresh DB value, not the stale domain snapshot).
  Undo (`undoDose`) restores stock but does not re-notify.
- Effect: `StockLogic.needsRefill` (Home banner) and the new notification share the
  same threshold semantics; the notification fires exactly once per crossing.

## Verification (all run after the edits)

1. **Build gate**: `./gradlew testDebugUnitTest assembleDebug --no-daemon` →
   **BUILD SUCCESSFUL** (58s). Unit tests: **21/21 green, 0 failures/errors**
   (AdherenceTest 6 + ScheduleTest 9 + StockLogicTest 6) — expected 21+, met.
2. **APK badging** (`aapt2 dump badging`, build-tools 35.0.1):
   `package: name='com.hefner.pillo' versionCode='8' versionName='1.7.0-ux3'` —
   matches the bump in `app/build.gradle.kts` (7/"1.6.0-ux2" → 8/"1.7.0-ux3").
3. **APK**: `app/build/outputs/apk/debug/app-debug.apk`
   sha256 `3d614db57e879bb01936db13b94dc1fb96c37efcdfa1b3df40f0738ac3ed6ad8`,
   17,819,754 bytes.

## Notes / caveats

- `HistoryViewModel`/`CalendarViewModel` state construction is pure JVM-logic and was
  verified by inspection + the new unit test; no emulator instrumentation run.
- `docs/iter3-review.json` (concurrent reviewer's file) untouched.
