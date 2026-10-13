# Iteration 34 fix report — v1.38.0-ux34 (versionCode 39)

Baseline: `aec21f6` (docs: ux-loop ledger iteration 33, tag v1.37.0-ux33).
Code commit: `20f922e`; tag `v1.38.0-ux34` (annotated, on the code commit).
Previous fixer (deleg_ef0f813e) died after landing one untracked partial file
(`HeroEmptyState.kt`, missing `withStyle` import — the TextCase defect the
handoff warned about was already gone); it was salvaged and rewritten. No
other tracked files had been touched.

## Findings (all 4 done)

1. **H1 — SectionCard title renders (vs play-03/04).** `SectionCard`
   (MedEditScreen.kt) drew only `content`; the editor was anonymous slabs.
   Now: first card carries a primary uppercase `labelLarge` eyebrow +
   `HorizontalDivider` hairline (play-04 header rhythm), the rest get
   `titleMedium` titles. The 7-field Medication wall splits into **Details**
   (Name / Strength / Dose amount / Notes — 4 fields) and **Appearance**
   (Color + Icon); the Schedule card gains **Times / Days / Repeat**
   `SubHeader` groups. All previously-landed card content (ux23 X1a, ux29 D2a/
   D4, ux32 G3/G4, ux33 F6) is preserved verbatim.
2. **H2 — Hero empty states (vs play-01/05/08).** New shared component
   `ui/components/HeroEmptyState.kt`: 28dp-radius card, royal-blue
   `Brush.linearGradient` wash using the ux33 alarm's poster ramp
   (0xFF16337E -> 0xFF2E5BE6; dark ramp 0xFF0B1B3F -> 0xFF16337E), 26sp Black
   UPPERCASE headline with one yellow-emphasis word (0xFFFFE45C / dark
   0xFFFFE082), icon in a 60dp pale-circle chip, full-width FilledTonalButton
   CTA. Replaces the emoji+caption empties on Home ("ALL CAUGHT UP" /
   "ALL CAUGHT UP FOR NOW", emphasis "caught"), Calendar ("NOTHING
   SCHEDULED", emphasis "Nothing") and Meds ("YOUR MEDS LIVE HERE", emphasis
   "meds" + Add CTA). TalkBack: whole hero reads as one line via
   `semantics { contentDescription }`.
3. **M3 — Floating nav + real transition.** `PilloMainActivity`: stock
   `NavigationBar` -> floating `Surface(24dp radius, 8dp h/v inset, 8dp
   shadow)` with a 72dp `Row`; each item is a `weight(1f)` cell with the icon
   on a 44dp `primaryContainer` CircleShape pill and the label visible ONLY
   when selected (transparent ink otherwise — keeps the 5-slot layout stable).
   Selected icon keeps the ux26 scale-1.1 cue. Route switch: the symmetric
   fade+1/20-vertical near-no-op is replaced by direction-aware
   `slideInHorizontally(+-it/8)` + fade (240ms), entering page fades+slides
   -1/10 out. Direction comes from a tabRank jump tracker (home<calendar<
   meds<history<settings) — `edit` routes keep the last rank (rank 99).
   `showBar=!route.startsWith("edit")` gate untouched.
4. **M4 — Med rows (vs play-06 tracker card).** `MedRowCard` trailing slot:
   status chip + 20dp filled `ChevronRight` (row already navigates);
   the two 48dp Edit/Delete IconButtons removed — Delete is the bottom
   TextButton of the edit screen (unchanged from prior behavior; the
   row-level AlertDialog path stays only for legacy wiring). LazyColumn gets
   a wide 48dp-min OutlinedButton "+ Add medication" (`key=add-medication`)
   as the FIRST item, so the affordance no longer lives only on the FAB; the
   FAB stays (home-consistent). Search, no-matches state, Active/Archived
   headers, 10dp gutter + two-line body rhythm untouched.

## Deviations / notes

- Meds FAB kept alongside the new wide add button (spec didn't ask to remove
  it; removing would regress the ux25 Z2b add-affordance consistency).
- Unselected nav labels use `Color.Transparent` ink rather than a removed
  node: the 5-cell weight layout stays identical between selections (no
  jump), and the spec's "label only when selected" reads visually.
- `docs/iter34-review.json` was untracked when this worker started; it lands
  with the ledger commit.

## Gate

- `./gradlew testDebugUnitTest assembleDebug` -> BUILD SUCCESSFUL; JUnit XML
  parse: **45 tests, 0 failures, 0 errors, 0 skipped** (`testDebugUnitTest`).
- aapt badging: `versionCode='39' versionName='1.38.0-ux34'` (com.hefner.pillo).
- APK `app/build/outputs/apk/debug/app-debug.apk` 19,709,318 bytes, sha256
  e7d1f36815568c99…
- Files touched: `app/build.gradle.kts`, `PilloMainActivity.kt`,
  `MedEditScreen.kt`, `MedEditScreen.kt`→`SectionCard`/`SubHeader`,
  `MedsScreen.kt`, `HomeScreen.kt`, `CalendarScreen.kt`,
  + new `ui/components/HeroEmptyState.kt`.
- No regression sweep beyond compile+45 unit tests: the suite is domain-only
  (no Compose UI tests exist); visual parity is deferred to the screenshot
  review lens.
