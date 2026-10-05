# Iteration 31b fix report (v1.35.0-ux31, versionCode 36)

## Gate
- `./gradlew testDebugUnitTest assembleDebug --no-daemon` → BUILD SUCCESSFUL (exit 0)
- Unit tests: **45 tests, 0 failures** (7 test classes; unchanged count — no test files touched, all compile green)

## F1 (HIGH) — battery-optimization guidance
- **SettingsScreen** (Reminders card): new "Battery optimization" row after the sound row —
  title + "Allow alarms to fire reliably on aggressive OEMs" subtitle + trailing TextButton
  ("Check" / "Already exempt ✓"). Checks `PowerManager.isIgnoringBatteryOptimizations`;
  when exempt → snack "Battery optimization already exempt ✓", otherwise launches
  `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` with `package:` Uri (runCatching-wrapped,
  snack fallback on devices without the screen).
- **HomeScreen**: errorContainer banner above the dose list when NOT ignoring battery
  optimization: Warning icon, "Alarms may be blocked" (SemiBold) + bodySmall explainer,
  "Allow" (deep-link intent) and "Dismiss". Dismissal persists via new
  `SettingsStore.Snapshot.batteryOptDismissed` key (`setBatteryOptDismissed`), surfaced
  through `HomeState.batteryOptDismissed` — not just session-scope.

## F2 (MED-HIGH) — alarm sound preview
- Alarm-sound row gained a Preview/Stop TextButton. `RingtoneManager.getRingtone` in
  `remember(previewUriString)`; empty setting previews `getDefaultUri(TYPE_ALARM)`
  (default is stored as empty string — verified in SettingsStore). Toggle play/stop,
  auto-stop after 10s and on `DisposableEffect.onDispose` (no API<28 playback-done
  callback exists; `setOnPlaybackCompletionListener` is API 28+ and was avoided in favor
  of the bounded window + dispose-stop). All play/stop calls runCatching-wrapped.

## F3 (MED) — next-alarm countdown
- (a) "None scheduled" now `onSurfaceVariant` + `FontWeight.Normal` (was SemiBold/onSurface).
- (b) Armed label now "Due in 45m · 2:15 PM" (was "MedName in 45m"): built in
  `HomeViewModel.build` with Due now / Due in Xm / Due in Xh Ym prefix + clock time via
  `TimeFmt.format` honoring 12/24h setting.
- (c) **Live tick: already present and verified.** The VM's 30s `tick` MutableStateFlow is
  a member of the 4-way `combine` feeding `state`, and `build()` re-reads
  `ZonedDateTime.now()` on every emission — so the countdown recomputes every 30s.
  No extra LaunchedEffect/produceState added (would have been a second redundant clock).

## F4 (MED) — med search
- MedsScreen: `OutlinedTextField` under the pinned TopAppBar — Search leading icon,
  Clear (Close) trailing IconButton when non-empty, placeholder "Search medications".
  Query state `rememberSaveable`; filter in composable over `state.rows` by
  name/strength/amount `contains(query, ignoreCase)`; Active + Archived sections
  recompute over the filtered subset; empty-filter shows "No matches for \"query\""
  with clear-search hint.

## Artifact
- `app/build/outputs/apk/debug/app-debug.apk`
- aapt2 badging head -1: `package: name='com.hefner.pillo' versionCode='36' versionName='1.35.0-ux31' platformBuildVersionName='15' platformBuildVersionCode='35' compileSdkVersion='35' compileSdkVersionCodename='15'`
- sha256: `fc5367250bcf7a3400bf991eeb62ac2432ba3f1c2cfccc0aed83999444cfe1fe`
- size: 19,676,546 bytes

## Files touched
- app/src/main/java/com/hefner/pillo/ui/settings/SettingsScreen.kt (F1a, F2)
- app/src/main/java/com/hefner/pillo/ui/home/HomeScreen.kt (F1b, F3a/b)
- app/src/main/java/com/hefner/pillo/ui/home/HomeViewModel.kt (F3b label, F1b state)
- app/src/main/java/com/hefner/pillo/ui/meds/MedsScreen.kt (F4)
- app/src/main/java/com/hefner/pillo/data/SettingsStore.kt (batteryOptDismissed key)
- app/build.gradle.kts (versionCode 36 / versionName 1.35.0-ux31)
