# Iteration 25b — fix verification (ux25, v1.29.0-ux25)

Gate: `./gradlew testDebugUnitTest assembleDebug --no-daemon` → **BUILD SUCCESSFUL**
- Unit tests: 45/45 (7 test classes, `failures="0"` `errors="0"` in all `TEST-*.xml`)

## Z1 — welcome card personality (HomeScreen.kt)
- `Card` now uses `primaryContainer` container + `onPrimaryContainer` content (matches celebration/summary cards).
- Leading `Icons.Default.Medication` 28dp, onPrimaryContainer tint.
- "Step 1 of 2" eyebrow (`labelMedium`) above "Welcome to Pillo" (`headlineSmall`, SemiBold).
- Entrance: `AnimatedVisibility` with `scaleIn(0.85f, tween 320) + slideInVertically(tween 320)` driven by `welcomeVisible` flip (same recipe/ids as celebration card).
- Buttons: filled `Button` CTA + `TextButton` Dismiss.

## Z2 — Meds empty state + FAB (MedsScreen.kt)
- Empty state → centered `Column`: 💊 40sp, "No medications yet" (titleMedium SemiBold), "Add your first med to get started" (bodyMedium, onSurfaceVariant), filled `Button("Add medication") { onEditMed(0L) }`.
- `FloatingActionButton(Icons.Filled.Add, "Add medication")` → `onEditMed(0L)`, mirrors Home FAB (MedsScreen took `onEditMed: (Long) -> Unit`; 0L = new med, same route as Home's `edit?medId=0`).

## Z3 — med rows matched to dose rhythm (MedsScreen.kt)
- Icon gutter 12dp → 10dp (`padding(end = 10.dp)`), matches DoseRow.
- Stacked texts condensed to DoseRow two-line pattern: line 1 name (SemiBold, maxLines 2 + ellipsis), line 2 `Row`-less single `Text` bodySmall "strength · amount · schedule (· Stock n)", maxLines 1 + ellipsis.
- Trailing actions in one `Row(widthIn(min = 132.dp), spacedBy(4.dp))`: Active/Archived `StatusBadge` + 48dp Edit `IconButton` + 48dp Delete `IconButton` (like DoseActionsBlock slot).
- `SectionHeader("Active")` / `SectionHeader("Archived")` (labelMedium SemiBold, primary, top 8dp) — rows arrive active-first so the split was trivial; split keyed so headers/rows never interleave.

## Z4 — nav icon selected-state swap (PilloMainActivity.kt)
- All 5 `NavigationBarItem`s now swap: `if (selected) Filled else Outlined`.
- Verified in material-icons-extended 1.7.6 AAR: `outlined/Home`, `outlined/CalendarMonth`, `outlined/Medication`, `outlined/Settings`, `automirrored/outlined/ListAlt` all present → Outlined.Medication exists (task hint was stale); ListAlt pair uses `Icons.AutoMirrored.Filled/Outlined.ListAlt`. Kotlin resolves `Icons.Filled/Outlined/AutoMirrored.*` by **direct import**, not `Icons`-receiver navigation (unlike Java) — the pre-existing unqualified `Icons.Outlined.CalendarMonth` had been shadowed by `androidx.compose.material.icons.outlined.CalendarMonth` import; all pairs now use imported qualified refs (both variants of each pair imported).
- Content-icon weight: `Icons.Outlined.Delete` (Meds delete button) → `Icons.Default.Delete`.

## Artifact
- `aapt2 dump badging`: `package: name='com.hefner.pillo' versionCode='30' versionName='1.29.0-ux25'`
- APK: `app/build/outputs/apk/debug/app-debug.apk`
- sha256: `f8659675986a1338eedde8611c8fb0c5202d960a2dc7f83a7c908bb3d48921eb`
- size: 19,625,453 bytes
