# Iteration 23b fix report — v1.27.0-ux23

Branch `ux-hardening`, base commit 60bc19f (v1.26.0-ux22). All four iter23-review findings addressed.

## Fixes applied

### X1 — MedEditScreen.kt: section cards + inline errors
- Flat 12dp column regrouped into 3 section Cards (`SectionCard(title)` = Card > Column(padding 14dp, spacedBy 12dp), header `labelMedium` SemiBold):
  **Medication** (name/strength/amount/notes/color/icon) · **Schedule** (type chips/times/interval days/anchor days/Active switch) · **Supply** (stock switch/units/refill threshold).
- `vm.saveError` is a single mutable String (checked MedEditViewModel:110-118). Field-mapped messages (Name required, Invalid amount/interval/stock/refill threshold, Pick at least one day) now render via one `InlineErrorRow` style (ErrorOutline 16dp icon + error-coloured text) directly under the offending field, plus `isError = true` on the matching OutlinedTextField. Unmapped messages stay in the same style just above the Save button (bottomBar). WEEKLY empty-days text no longer recolours the "Days of week" label (the ad-hoc 2nd error style).
- Icon-picker swatch duplicated twice inline → one `IconEntry` composable. Schedule FilterChips gained `heightIn(min = 48.dp)`.

### X2 — SettingsScreen.kt: structure + dead layout + chip density
- SectionHeaders (labelMedium SemiBold, primary) added above card groups: **Appearance**, **Reminders**, **Behavior**, **Data** (CSV export/import moved from loose TextButtons into a card under Data).
- Dead one-child "Alarm sound" Row(SpaceBetween) → label + current-value Column: title bodySmall value line (picked file's last path segment, else "System default alarm sound") in bodySmall onSurfaceVariant.
- `heightIn(min = 48.dp)` added to all FilterChips (Theme ×3, Clock ×2, Snooze ×5).
- **Deferred (noted):** per-row leading Icons skipped per task allowance ("skip icons if time").

### X3 — HomeScreen.kt: PRN + refill card rhythm
- PRN cards: leading `MedIcons.icon(med.iconKey)` tinted with the med colour (`Color(med.colorArgb…)` fallback primary, same pattern as DoseRow) + `StatusBadge("PRN", outline)` before Log-dose; vertical padding 8dp → 10dp to match DoseRow.
- Refill cards: full `errorContainer` fill → `surfaceVariant` container (onSurfaceVariant content) + leading `Icons.Default.Warning` in error colour; refill count text keeps error colour.

### X4 — AlarmActivity.kt: snooze pills
- FilterChips → pill `Surface(onClick, shape = CircleShape, color = secondaryContainer)` with SemiBold labelLarge labels — visually distinct from the outlined Skip button above.
- Pill matching `snoozeDefault` renders selected-style: primaryContainer + onPrimaryContainer; `snoozeDefault` plumbed into `AlarmScreen` as a parameter. Caption line "Default N min · change in Settings" under the row.
- Edge fades kept: 24dp `Brush.horizontalGradient` transparent→surfaceVariant overlays at both edges of the scrolling pill row (30/60 off-screen hint on ~360dp).

## Verification (gate)
- `./gradlew testDebugUnitTest assembleDebug --no-daemon` → **BUILD SUCCESSFUL** (45 unit-test methods across 7 classes; 45 actionable tasks, matching the 45-test gate).
- aapt2 badging head -1: `package: name='com.hefner.pillo' versionCode='28' versionName='1.27.0-ux23' platformBuildVersionName='15' compileSdkVersion='35'`
- APK: `app/build/outputs/apk/debug/app-debug.apk` — 19,609,065 bytes (18.7 MB)
- sha256: `ecb09cf2d1497694b9eb0ea3800ad9f927730696257c86a2ac106cef9bcbb2d3`
- Remaining compiler warnings are pre-existing deprecations (FLAG_SHOW_WHEN_LOCKED, FLAG_TURN_SCREEN_ON, getParcelableExtra), not introduced here.
