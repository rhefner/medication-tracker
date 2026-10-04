# Iteration-2 fix batch report (v1.6.0-ux2, versionCode 7)

Branch: `ux-hardening` · Date: 2026-10-04 · Gate: `./gradlew testDebugUnitTest assembleDebug --no-daemon`

## Fixes implemented

### G1 HIGH — silent actions on Calendar & History
- **CalendarViewModel**: added `data class Snack(message, undoMedId=-1, undoSlot=-1)` + `MutableSharedFlow<Snack>(extraBufferCapacity=8)`. `setSlot()` now emits `"$med.name taken"` / `"$med.name skipped"` with undo ids; `undo()` emits `"Entry reverted — stock restored"`.
- **CalendarScreen**: added `SnackbarHost` to its Scaffold + `LaunchedEffect` collector with `actionLabel = "Undo"` wired to `viewModel.undo(undoMedId, undoSlot)` (copied verbatim from HomeScreen pattern).
- **HistoryViewModel**: same Snack flow (message only). Emits **only from `undo()`** — not from the state-building `combine` (per spec) — with `"Entry reverted — stock restored"`.
- **HistoryScreen**: SnackbarHost + collector (feedback only, no action label; inline per-row Undo unchanged).

### G2 MEDIUM — silent delete
- **MedsViewModel**: added Snack flow; `delete(id)` now reads the name via `getEntity(id)` before deletion and emits `"Deleted <name> — schedule and history removed"`.
- **MedsScreen**: snackbarHost + collector showing the delete message (no undo, per scope).
- **MedEditScreen delete path**: deferred per task option — it immediately pops (`LaunchedEffect(saved) { if (saved) onDone() }`), so a snackbar there would never be visible; feedback is delivered on MedsScreen, which stays mounted.

### G3 MEDIUM — refill cards dead
- **HomeScreen**: refill warning Card now has `Modifier.fillMaxWidth().clickable { onEditMed(med.id) }` — tap-to-edit restored.

### G4 MEDIUM — History ignored 12/24h clock
- **HistoryViewModel**: `combine` now takes a 3rd flow (`container.settings.flow`, same pattern as HomeViewModel). `HistoryState` gained `clock24h: Boolean`. `timeLabel` formatted via `TimeFmt.format(log.actionAt, settings.clock24h)`; hardcoded `HH:mm` `timeFmt` DateTimeFormatter removed.
- Also removed the dead `private val timeFmt` in MedEditScreen.kt (unused, was hardcoded HH:mm).

### G5 MEDIUM — dead 'Archived' AssistChip
- Created **`ui/util/StatusBadge.kt`**: `@Composable fun StatusBadge(label: String, color: Color, modifier: Modifier = Modifier)` — Surface+Text non-interactive badge, copied from HomeScreen's StatusChip implementation.
- MedsScreen: `AssistChip(onClick = {}, …)` → `StatusBadge("Archived", MaterialTheme.colorScheme.onSurfaceVariant)`; AssistChip import dropped.
- HomeScreen StatusChip refactored to delegate to `StatusBadge(label, color)` (optional refactor done); HistoryScreen row badges also converted to `StatusBadge`.

### G6 MEDIUM — interval anchor re-anchored on every edit
- **MedEditViewModel**: `MedForm` gained `anchorEpochDay: Long? = null`, populated at load from `med.schedule.anchor?.toEpochDay()`. `save()` now uses `if (type == INTERVAL) f.anchorEpochDay?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now() else null` — editing preserves the original anchor; only new meds (or schedules with no prior anchor) anchor to today.

## Verification

### 1. Build gate
`cd /home/hef/pillo-android && ./gradlew testDebugUnitTest assembleDebug --no-daemon` →
```
BUILD SUCCESSFUL in 56s
44 actionable tasks: 13 executed, 31 up-to-date
```
(One interim failed compile from a missing `padding` import in StatusBadge.kt — fixed and re-run.)

### 2. Unit tests — 20 tests, all green (0 failures, 0 errors, 0 skipped)
```
<testsuite name="com.hefner.pillo.AdherenceTest" tests="5" skipped="0" failures="0" errors="0"
<testsuite name="com.hefner.pillo.ScheduleTest" tests="9" skipped="0" failures="0" errors="0"
<testsuite name="com.hefner.pillo.StockLogicTest" tests="6" skipped="0" failures="0" errors="0"
```

### 3. APK badging (aapt2, build-tools 35.0.1, head -2)
```
package: name='com.hefner.pillo' versionCode='7' versionName='1.6.0-ux2' platformBuildVersionName='15' platformBuildVersionCode='35' compileSdkVersion='35' compileSdkVersionCodename='15'
minSdkVersion:'26'
```

### 4. APK artifact
```
app/build/outputs/apk/debug/app-debug.apk
sha256: 731d4bf84e58161ac2996cb5c44ce5f8d22b4497b66a479e0bd9d0374e04e34e
size:   17819754 bytes
```

## Files changed
- `app/build.gradle.kts` — versionCode 7 / versionName 1.6.0-ux2
- `app/src/main/java/com/hefner/pillo/ui/util/StatusBadge.kt` — NEW (shared badge)
- `ui/calendar/CalendarViewModel.kt`, `ui/calendar/CalendarScreen.kt` — G1
- `ui/history/HistoryViewModel.kt`, `ui/history/HistoryScreen.kt` — G1 + G4 (+ StatusBadge)
- `ui/meds/MedsViewModel.kt`, `ui/meds/MedsScreen.kt` — G2 + G5
- `ui/home/HomeScreen.kt` — G3 + G5 (StatusChip delegates to StatusBadge)
- `ui/medit/MedEditViewModel.kt` — G6
- `ui/medit/MedEditScreen.kt` — dead timeFmt removal
