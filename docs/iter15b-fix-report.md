# Iteration 15b fix report (v1.19.0-ux15)

Branch: `ux-hardening` (from baseline a4af3fe / v1.18.0-ux14, v1.19.0-ux15 = versionCode 20)

## Fixes applied

- **O1 (high) — dead READ_PHONE_STATE removed.** `AndroidManifest.xml`: permission dropped (verified absent from built APK via aapt2 badging). `AlarmActivity.isInCall()` kept with its `runCatching` guard + explanatory comment: on API31+ `TelephonyManager.callState` throws SecurityException → returns false → auto-snooze degrades to a no-op instead of silently lying. SettingsScreen description updated to honestly state it "Works on older Android versions" (Android 12+ blocks call-state access for normal apps).
- **O2 (med) — widget picker metadata.** `next_dose_widget_info.xml`: added `android:initialLayout="@layout/next_dose_widget_loading"` (new minimal centered "Pillo…" TextView layout, dark bg), `android:minHeight="40dp"`, `android:description="@string/widget_description"` (was `@string/app_name`). Glance still overrides initialLayout at render; this fixes the blank picker/preview slot.
- **O3 (med) — theme chrome.** `themes.xml`: statusBarColor + navigationBarColor → `@android:color/transparent`; windowBackground `#0F1115` → `?android:colorBackground` (theme parent stays `android:Theme.Material.NoActionBar`; transparent bars + theme-following window background resolve the light/dark chrome mismatch without a hardcoded dark hex). Edge-to-edge rendering not visually verified (no device); compile + existing tests green.
- **O4 (med) — string resources + action icons.** `strings.xml`: added widget_description/widget_title/widget_no_doses/widget_due/widget_take + notification_action_take/skip + notification_title(_snoozed)/notification_tap_action (with `%1$s` placeholders). `AlarmNotifier`: notification titles/text now via `context.getString(...)`; quick actions now `addAction(R.drawable.ic_launcher_foreground, getString(R.string.notification_action_take/skip), pi)` (icon 0 → real icon). **Deferred:** remaining hardcoded UI strings (nav labels, AlarmScreen buttons/chips, widget Glance Texts) — extracted to resources only where needed by notification/widget paths.

## Verification (all executed post-change)

- `./gradlew testDebugUnitTest assembleDebug --no-daemon` → **BUILD SUCCESSFUL** (1m 3s), **27/27 unit tests** (AdherenceTest 6, PrnDedupTest 6, ScheduleTest 9, StockLogicTest 6), 0 failures.
- aapt2 badging head -1: `package: name='com.hefner.pillo' versionCode='20' versionName='1.19.0-ux15' platformBuildVersionName='15' platformBuildVersionCode='35' compileSdkVersion='35' compileSdkVersionCodename='15'`
- APK contains **0** `READ_PHONE_STATE` entries (aapt2 badging grep count = 0).
- APK sha256: `2b264471c30c66336fb5b55638726ada63ba969f04efe1dc8c1c0dd1f3a14854`
- APK size: 19,558,627 bytes.
- `git log -1` at report time: `b52f542 v1.19.0-ux15: drop dead READ_PHONE_STATE (in-call auto-snooze never worked on API31+), widget initialLayout+description, transparent system bars (edge-to-edge), string resources + action icons`
