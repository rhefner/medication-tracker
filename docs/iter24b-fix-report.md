# Iteration 24b — fix report (v1.28.0-ux24)

Branch `ux-hardening`, parent commit 190128c (v1.27.0-ux23). All four iter24-review.json items addressed; first/robust option chosen where the reviewer offered two.

## Y1 (MED) — medium top bars + subtitles
- `HistoryScreen.kt`: `TopAppBar` → `MediumTopAppBar`, subtitle line `${state.rows.size} doses · last 90 days` under the title (90-day window confirmed in `HistoryViewModel.historyWindowSince`). `pinnedScrollBehavior` (no floating bar), `containerColor = surface`.
- `CalendarScreen.kt`: `MediumTopAppBar` with the visible-month label (`state.month.format(monthFmt)`) as subtitle — the label the screen already computes. `pinnedScrollBehavior`, `containerColor = surface`.
- Note: material3 1.3.1 `MediumTopAppBar` has no `supportingText` slot, so the subtitle is nested as a second `bodySmall` `Text` inside `title` (renders under the title in expanded state). Home keeps `enterAlways` per brief.

## Y2 (MED) — calendar heat cells
- (a) 3-dot repeat removed; heat-tint Box behind the day number via `primary.copy(alpha = 0.55f * taken/total, capped 0.55f)`. `CalDay` exposes `taken` **and** `total` (option (a) path, not the total/3 fallback (b)).
- (c) Today = filled `secondaryContainer` disc + number (removed the 1.5dp ring); selected stays `primaryContainer` (takes precedence), empty stays transparent.
- (d) Weekday header `S M T W T F S` → `Sun Mon Tue Wed Thu Fri Sat` at 10sp.

## Y3 (LOW) — flame streak
- `HomeScreen.kt`: summary column split — `Adherence $shownPercent%` stays headlineSmall; added `🔥 ${shownStreak}-day streak` line with its own `animateIntAsState(tween(600), label = "homeStreak")` count-up.
- `HistoryScreen.kt`: streak card now `🔥 $shownStreak days` with `animateIntAsState(tween(600))`; card `containerColor = primaryContainer` when `state.streak >= 7`, else `surface`.

## Y4 (LOW) — Meds nav promotion
- `PilloMainActivity.kt`: 5th `NavigationBarItem` "Meds" (route `meds`) between Calendar and History, `Icons.Filled.Medication` (extended-icons on classpath; ListAlt reserved by History), `launchSingleTop` nav like the peer tabs. Home's "Meds" TextButton kept per brief.
- `MedsScreen.kt`: fixed `TopAppBar` → `pinnedScrollBehavior` + `containerColor = surface`, `nestedScroll` wired on the LazyColumn.

## Verification
- Gate: `./gradlew testDebugUnitTest assembleDebug --no-daemon` → **BUILD SUCCESSFUL**, **45 tests / 0 failures** (test-results XML sum).
- `aapt2 dump badging` head -1: `package: name='com.hefner.pillo' versionCode='29' versionName='1.28.0-ux24' platformBuildVersionName='15' ...`
- APK: `app/build/outputs/apk/debug/app-debug.apk`
  - sha256 `9a8d6cad6e34b9acb44d4d9fc3479c3648f81e2e7fec0758d6225fa5b08b0bb7`
  - size 19,609,069 bytes (~18.7 MiB)
- `git log -1` after commit: see commit "v1.28.0-ux24: …" pushed to origin/ux-hardening.
