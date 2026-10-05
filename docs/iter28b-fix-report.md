# Iteration 28b — fix verification report

Branch: `ux-hardening` · Build: **BUILD SUCCESSFUL** (`./gradlew testDebugUnitTest assembleDebug --no-daemon`)

## Gate
- Unit tests: **45 tests, 0 failures** (parsed from `app/build/test-results/testDebugUnitTest/TEST-*.xml`)
- APK badging (aapt2 dump badging, head -1):
  `package: name='com.hefner.pillo' versionCode='33' versionName='1.32.0-ux28' platformBuildVersionName='15' platformBuildVersionCode='35' compileSdkVersion='35' compileSdkVersionCodename='15'`
- APK sha256 (first 16): `63d294be8f66f599` · size: **19,643,778 bytes** (`app/build/outputs/apk/debug/app-debug.apk`)

## Fixes applied
1. **C1 (high) AlarmActivity** — verticalScroll now wraps only the identity Column (weight 1f);
   status line + Take/Skip + snooze dock pinned in a fixed bottom Column. Added elapsed line
   under the clock ("Due now / Due N min ago / Due N h M min ago", derived from slotMillis vs now).
   Spacer rhythm normalised to 8/16dp. Pulse circle → `errorContainer`/`onErrorContainer`
   (theme-aware; unused `errorContainerDark` + `Icons` imports removed from AlarmActivity).
2. **C2 (med) NextDoseWidget** — `.cornerRadius(16.dp)` moved **before** `.background(...)` in
   both compact and full branches (Glance clips background to shape only in that order).
3. **C3 (med) HomeScreen celebration** — item gated on `celebrationVisible` (slot collapses after
   6s dismiss, no ghost); restyled to welcome-card parity: primaryContainer Card, leading
   `Icons.Default.Celebration` icon (28dp), headlineSmall SemiBold title + bodyMedium streak
   subtitle, entrance anim ids reused (tween 320 scaleIn+slideIn). Haptic unchanged (fires with
   the visible-gate, single-shot per day).
4. **C4 (med) HomeScreen PRN** — `TextButton("Log dose")` → `FilledTonalButton("+ Log dose")`,
   `heightIn(min=48.dp)`; Edit IconButton kept at 48dp beside it (one filled element owns the row).

## Known caveats
- No unit tests cover these screens (Compose UI not unit-tested in this module); gate = compile + 45 domain tests.
- Widget/circle colour changes verified by code-order fix + compilation, not on-device screenshot.
