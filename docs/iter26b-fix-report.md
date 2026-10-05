# Iteration 26b fix report (v1.30.0-ux26)

Date: 2026-10-05 · Branch: `ux-hardening` · Baseline: v1.29.0-ux25 (30, 22a04a7) → v1.30.0-ux26 (31)

## Fixes applied

### A1 — Shared StatCard (unified adherence/streak)
- New `ui/components/StatCard.kt`: one composable, identical labels ("Adherence"/"Current streak",
  "🔥 N days"), count-up (percent tween 800, streak tween 600), and ONE tint rule
  (`streak >= 7 → primaryContainer`, else `surface`) used on BOTH screens.
- HomeScreen summary card rewritten to use `StatCard(percent, streak, leading = Next-alarm column,
  ring = TodayProgressRing)` — shared slots (`RowScope` leading lambda + trailing ring) so the
  Home card keeps its Next-alarm block and ring beside the unified stats.
- HistoryScreen: the old two-card row (streak card + bare "30-day adherence" card) replaced by a
  single full-width `StatCard(percent, streak)` — Home and History now share vocabulary, values,
  animation, and tint rule. Home no longer permanently tints primaryContainer; the tint is now
  the single `streak>=7` rule on both screens.
- Shared-composable route taken (no per-file copies).

### A2 — Nav indicator animation
- PilloMainActivity NavigationBar: each of the 5 items' icon wrapped in
  `animateFloatAsState(if (selected) 1.1f else 1f, tween(200))` + `Modifier.scale(scale)`;
  label/indicator color animates via NavigationBarItem defaults.

### A3 — Notification icons
- New `ic_stat_pill.xml` (24dp white capsule at 45° via group rotation) → `setSmallIcon` on both
  the alarm and refill notifications (was `ic_launcher_foreground` ×2).
- New `ic_stat_check.xml` / `ic_stat_skip.xml` (16dp white vectors) → Take/Skip `addAction` icons.
- All `ic_launcher_foreground` references removed from AlarmNotifier.kt (0 remaining).

### A4 — Hierarchy demotion (onSurfaceVariant)
- HomeScreen: refill line (bodySmall + onSurfaceVariant), dose time + strength sub-lines (×2),
  empty-state subtitle. SettingsScreen: dynamic-color caveat, auto-snooze caveat, build footnote.
- Titles/buttons/action labels untouched.

## Verification
- `./gradlew testDebugUnitTest assembleDebug --no-daemon` → **BUILD SUCCESSFUL**, **45 tests**
  (8 test classes; XML result count = 45, 0 failures).
- aapt2 (build-tools 34.0.0) compiled `ic_stat_pill.xml` OK (`drawable_ic_stat_pill.xml.flat`,
  1244 B); all three icons packaged in APK (`res/drawable/ic_stat_{pill,check,skip}.xml`).
- APK: `app-debug.apk` 19,627,398 B · sha256 `f72fdd0642874f732c7e0be68e62f39eece0d139d9905e38c0f6aae7c56b6c62`
- Version: versionCode 31, versionName "1.30.0-ux26".
