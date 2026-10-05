# Iteration 30b — fix report (v1.34.0-ux30)

All four iter30-review.json mediums applied on branch `ux-hardening`.

## E1 — Widget tappable everywhere (NextDoseWidget.kt)
- Compact (≤40dp) Box now ends with `.clickable(actionStartActivity(PilloMainActivity::class.java))`
  after `cornerRadius/background` (same order as the Take wiring's container chain).
- Full-layout `next == null` branch: the container modifier is built in a `val` and gets the same
  `clickable(actionStartActivity(...))` only when `next == null`, so the empty state taps through
  to the app while the with-dose layout keeps its Take button wiring exactly as before.
- Verified against the actual glance-appwidget/glance 1.1.1 AARs (classes.jar): `GlanceModifier.clickable(Action)`
  (glance-core `action/ActionKt`) and `actionStartActivity(Class<T>)` (appwidget `action/StartActivityActionKt`)
  both exist; the (Context) ComponentName form was NOT needed — Class overload used.

## E2 — History undo gating + snackbar vocabulary
- HistoryScreen: inline `Undo` TextButton now renders only when `row.log.scheduledAt > 0 &&
  row.dayLabel == todayLabel`. `todayLabel` = `LocalDate.now()` formatted with the same
  `"EEE, MMM d"` pattern HistoryViewModel uses to build `LogRow.dayLabel` — exact string match,
  no locale/format drift. Older rows show the status badge only (no delete existed, so none added).
- SettingsScreen `showSnack`: `showSnackbar(msg, duration = SnackbarDuration.Short)` — matches
  History/Home/Calendar/Meds (all now Short).
  Note: positional 2-arg `showSnackbar(msg, SnackbarDuration.Short)` failed compilation in this
  Compose version (resolved to the single-arg member); the named `duration =` form compiles
  and matches HistoryScreen's existing call style.

## E3 — Backup rows (SettingsScreen.kt, Data card)
- Two ListItem-style rows (`BackupRow` private composable, new): leading `Icons.Default.Upload` /
  `Icons.Default.FileDownload` (verified present in material-icons-extended 1.7.6 — the
  `automirrored` variants do not exist in that artifact), title + `bodySmall` `onSurfaceVariant`
  subtitle ("Schedules + dose log as CSV" / "Merges into your current list — nothing is deleted"),
  ≥56dp min height, whole row clickable.
- Import confirm: `Import CSV?` AlertDialog with body "Merges into your current list. Nothing is
  deleted." and Cancel/Continue; Continue launches the SAF picker (previous behaviour moved behind it).
- Failure text humanized: `getOrElse { "Import failed — check the file is a Pillo export" }` — raw
  exception message no longer reaches the snackbar.

## E4 — Welcome eyebrow (HomeScreen.kt)
- "Step 1 of 2" → "Getting started" (the dangling two-step promise). Step-2 card deliberately NOT
  built — deferred until a real second step is designed; comment in code says so.

## Verification
- `./gradlew testDebugUnitTest assembleDebug --no-daemon`: BUILD SUCCESSFUL (51s)
- Unit tests: **45 tests, 0 failures/errors** (7 test classes, unchanged count)
- `aapt2 dump badging` head -1: `package: name='com.hefner.pillo' versionCode='35' versionName='1.34.0-ux30' ...`
- APK: app/build/outputs/apk/debug/app-debug.apk — 19,660,162 bytes
- sha256: `f4076a76ea5ab4a50543620241d1a9d4269242f4708a2b7513928a36e3b282b4`
