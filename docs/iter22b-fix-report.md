# Iteration 22b — fix report (ux-hardening, v1.26.0-ux22)

Follow-up to the first ux22 commit (68e8988), which was pushed prematurely with a
red build. This change set makes the four ux22 work items actually compile and pass
the gate.

## Gate
- `./gradlew testDebugUnitTest assembleDebug --no-daemon` → **BUILD SUCCESSFUL**
- Unit tests: **45/45, 0 failures** (7 classes: Adherence, CsvRoundTrip, HistoryFilter, PrnDedup, ScheduleDst, Schedule, StockLogic)
- `aapt2 dump badging` (build-tools 34.0.0): `versionCode='27' versionName='1.26.0-ux22'`
- APK: `app/build/outputs/apk/debug/app-debug.apk`, 19,609,069 bytes,
  sha256 `4682b048f87bcf37d5402833a8953b0b8b4b9216aa68a10d8389876ac224440b`

## Fixes since 68e8988
1. **W1 dynamic color** — verified: `PilloTheme` builds its scheme via
   `useDynamic = dynamicColor && SDK_INT >= S`; dynamicLight/DarkColorScheme for main
   + alarm UI; SettingsStore `dynamicColor` pref (default **false**, brand green kept);
   settings toggle hidden < API 31. (First ux22 commit built fine; kept.)
2. **W2 widget** — rewritten against Glance 1.1.1 sources (verified against the
   exact sources jar):
   - `SizeMode.Responsive(setOf(DpSize…))` with a compact ≤40dp-height layout
     (name+time only, no Take button) and a full layout (label + name + due-time + Take).
   - Solid rounded container: `background(WidgetBackground).cornerRadius(16.dp)`;
   - Take button tinted via `ButtonDefaults.buttonColors(backgroundColor = WidgetPrimary,
     contentColor = WidgetOnPrimary)`; text/background/button colors via `ColorProvider(day,
     night)` pairs from `androidx.glance.color.ColorProvider` (2-arg factory; the `unit`
     package only has the 1-arg overload).
   - Widget keeps the **brand green** day/night palette regardless of the dynamic-color
     toggle: the toggle drives Compose `dynamic*ColorScheme` in the app UI only. The
     widget render path would need the setting resolved at compose time and the widget
     process has no guaranteed PilloApp instance, so no dynamic route was wired there.
   - `LocalSize` guard: compact layout selected by `LocalSize.current.height <= 40.dp`
     inside `provideContent` (suspend data load → `provideContent` → layouts).
3. **W3 themed icon** — `ic_launcher_monochrome.xml` added (pill glyph, white fill,
   scaled 0.9 inside the safe zone); `<monochrome>` layer added to `ic_launcher.xml`
   **and** new `ic_launcher_round.xml`; `android:roundIcon` added to the manifest
   (minSdk 26 → anydpi-v26 only, no PNG fallbacks needed).
4. **W4 celebrations** — day-complete card + streak milestone line in HomeScreen:
   - condition: all today's groups resolved (no DUE/MISSED) and ≥1 TAKEN → "🎉 Day
     complete!"; `streak >= 7 && streak % 7 == 0` adds "🔥 N-day streak!" (or stands
     alone when the day isn't complete);
   - one-shot per day: `rememberSaveable(todayKey)` dismissed-flag + `AnimatedVisibility`
     scaleIn/slideIn; auto-dismiss after 6s; haptic (LongPress) on show.
   - **Root cause of the red build fixed**: the celebration block had been embedded
     inside a `run {}` inside LazyColumn content (composable calls from non-composable
     scope + wrong `animation.slide.slideInVertically` import). Hoisted state logic to
     composable scope above `Scaffold`; the card emits via `if (celebrationText != null)
     item(key = "celebration") { AnimatedVisibility(...) }`.
5. **Version** — versionCode 26→27, versionName 1.26.0-ux22.

## Deferred / noted
- Celebration day-gate is per-process (rememberSaveable) — acceptable per spec; a
  SettingsStore `lastCelebratedDate` pref would make it per-day-permanent.
- Widget stays brand-green; if Material You on the widget is ever wanted, plumb the
  `dynamicColor` pref (e.g. direct SharedPreferences read in provideGlance) and wrap
  content in `GlanceTheme(colors = if (dynamic) GlanceTheme.colors else WidgetBrandScheme)`
  — default GlanceTheme colors map to the system dynamic tokens on Android 12+.

(HEAD before this fix: 68e8988 — the premature red build. This report accompanies the fix commit.)
