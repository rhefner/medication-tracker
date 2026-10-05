# Iteration 21b fix report (v1.25.0-ux21, v1.24.0-ux20-pizzazz → 1.25.0-ux21)

Base commit: `13ab4db`. Branch: `ux-hardening`. Evidence source: `docs/iter21-review.json`.

## Fixes applied

### V1 (HIGH) — alarm screen contrast, `alarm/AlarmActivity.kt`
- (a) Gradient start `primaryContainer` → `MaterialTheme.colorScheme.surfaceVariant` (light `DDE5DA` / dark `252A31`): visible-but-soft wash in BOTH themes, no pale-on-pale.
- (b) Med name `Color.White` → `MaterialTheme.colorScheme.onBackground` (34sp kept).
- (c) Pulse now scale 0.92→1 (`scaleX/scaleY` in `graphicsLayer`) alongside the alpha 0.85→1 on the same 1200ms reverse repeat.
- (d) Taken button `primaryDark`/White → `colorScheme.primary`/`onPrimary` (theme-aware both schemes).

### V2 (MED) — DoseRow crossfade squeezes name column, `ui/home/HomeScreen.kt`
- Actions pair (Take/Skip ⇄ Undo+chip) moved into one 132dp-min slot that overlaps in place: new private `DoseActionsBlock` composable wraps a `Box(widthIn(min = 132.dp), contentAlignment = CenterEnd)` holding both `AnimatedVisibility` layers, so trailing width doesn't change on swap and the name column can't be squeezed sideways.
  - Impl note: an inline `Box { AnimatedVisibility(...) }` inside the actions `Row` fails to compile — `RowScope`'s same-named `AnimatedVisibility` members shadow the plain global overload (Kotlin `@DisallowImplicitReceiver`). Hence the extraction to a receiver-free composable. Resolved-layer `Row` gets `fillMaxWidth()` + a 4dp spacer so the chip right-aligns within the slot.
- Ring track `Color(0x1F888888)` → `MaterialTheme.colorScheme.outlineVariant`, hoisted to `val trackColor` outside the `Canvas` lambda.

### V3 (MED) — status accent system
- (a) `ui/calendar/CalendarScreen.kt` `SlotRow`: bare status `Text` → shared `StatusBadge(label, color)` (already public in `ui/util/StatusBadge.kt` — the intended shared-chip file; no new file needed since it exists and both screens already used/now use it).
- (b) Distinct hues everywhere: Skipped → `outline` (was onSurfaceVariant) in Home `StatusChip`, Calendar `SlotRow` chip, and History row badges; Snoozed → `tertiary` (History); Expired → `error` (kept, now honest-pair with Late/Missed=error); Taken/Due → primary; Upcoming → onSurfaceVariant (kept, no longer duplicates Skipped).
- (c) History rows: 4dp leading stripe `Box(fillMaxHeight().width(4.dp).background(statusColor))` inside each row Card (Row uses `height(IntrinsicSize.Max)` + `spacedBy(8.dp)`).

### V4 (MED) — app bar scroll + summary hierarchy, `ui/home/HomeScreen.kt` (+Calendar/History)
- (a) Home summary card: `containerColor = primaryContainer` / `contentColor = onPrimaryContainer`; percent+streak Text `bodyMedium` → `headlineSmall`.
- (b) `TopAppBarDefaults.enterAlwaysScrollBehavior(rememberTopAppBarState())` wired into `TopAppBar(scrollBehavior = …)` + `nestedScroll(connection)` on the LazyColumn in **all three** screens (Home, Calendar, History) — same simple pattern everywhere, no deferrals.

## Gate + artifact
- `./gradlew testDebugUnitTest assembleDebug --no-daemon`: **BUILD SUCCESSFUL**, 45/45 unit tests, 0 failures (`test-results/testDebugUnitTest` XML count).
- `aapt dump badging` (build-tools 35.0.1, head -1): `package: name='com.hefner.pillo' versionCode='26' versionName='1.25.0-ux21' platformBuildVersionName='15' platformBuildVersionCode='35' compileSdkVersion='35' compileSdkVersionCodename='15'`
- APK: `app/build/outputs/apk/debug/app-debug.apk` — 19,591,399 bytes
- SHA256: `1aa226db9a09ec25776e19c1c03fbb004174f2bcce5659c9133217ea0d023ae1`
- Build commit (pre-commit): `13ab4db` (HEAD before this commit) → committed as v1.25.0-ux21, pushed to origin/ux-hardening.

## Notes / deferred
- `IntrinsicSize` lives in `androidx.compose.foundation.layout` (enum, use `.Max`) — not `androidx.compose.ui.unit`.
- Alarm pulse + gradient changes are visual-only; no alarm logic (ringing/expiry/snooze) touched.
- Calendar `SlotRow` keeps its read-only badge + Take/Skip/Undo behavior unchanged apart from chip + hues.
