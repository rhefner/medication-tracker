# Iteration 17b fix report (v1.21.0-ux17, versionCode 22)

Branch: `ux-hardening`. Baseline: v1.20.0-ux16 (21, 618f2ae). Gate command:
`./gradlew testDebugUnitTest assembleDebug --no-daemon`

## Fixes applied (per docs/iter17-review.json)

1. **Q1 MED — home row clipping** (`ui/home/HomeScreen.kt`): DoseRow + PRN row —
   text Column now `Modifier.weight(1f, fill = false)` with `maxLines = 2` +
   `TextOverflow.Ellipsis`; action buttons moved into a dedicated trailing `Row`
   with `Arrangement.spacedBy(4.dp)`; Edit `IconButton` keeps its 48.dp size.
   Take/Skip/Undo + Edit can no longer push each other off ~360dp screens.
2. **Q2 LOW — 48dp targets** (`ui/home/HomeScreen.kt`): `Modifier.heightIn(min = 48.dp)`
   on the "Meds" top-bar TextButton, "Log dose", and Take/Skip/Undo TextButtons.
3. **Q3 MED — back loses edits** (`ui/medit/MedEditScreen.kt` + `MedEditViewModel.kt`):
   VM keeps a `snapshot: MedForm?` of the loaded form and exposes
   `isDirty(f) = snapshot != null && f != snapshot`; screen adds
   `BackHandler(enabled = dirty)` plus dirty-aware top-bar Cancel, both raising a
   "Discard changes?" AlertDialog (Discard → popBackStack via `onDone`, Keep editing
   stays). Deep-link handling deferred as planned.
4. **Q4 MED — race + eager channels** (`PilloApp.kt`, `alarm/AlarmNotifier.kt`):
   `AppContainer` gains `private val rescheduleMutex = Mutex()`;
   `rescheduleAllAndFireMissed()` body wrapped in `rescheduleMutex.withLock { ... }`
   (boot/time-change dispatches and cold-start `container.start()` can no longer
   interleave). `AlarmNotifier.ensureChannels(context)` creates the alarm (`pillo_alarms_v2`,
   default sound) + refill channels if absent — purely additive, does not prune
   custom-sound channels — and is called from `PilloApp.onCreate` before
   `container.start()`; lazy per-post `ensureChannel`/`ensureRefillChannel` paths kept.

## Verification

- Unit tests: **27/27 pass** (aggregate from test-results XMLs, 0 failures).
- `assembleDebug`: BUILD SUCCESSFUL.
- APK: `app/build/outputs/apk/debug/app-debug.apk`, **19,575,015 bytes**,
  sha256 `c836fda1feefc7f7b31191c1f06894abca88be99c47026a1a34e0e31f377ec3a`.
- aapt2 badging (aapt not in PATH; aapt2 from build-tools used, actual run):
  `package: name='com.hefner.pillo' versionCode='22' versionName='1.21.0-ux17'
  platformBuildVersionCode='35'` — matches the intended bump.
