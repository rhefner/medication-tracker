# Iteration 33 fix report — v1.37.0-ux33 (versionCode 38)

Worker was interrupted after all edits; parent completed: 2 compile fixes
(HomeViewModel pair-destructure for skip/Prn after logDive signature change),
apostrophe cleanup, version bump, final gate.

## Findings (all 8 done)

1. **Missed-yesterday banner** — HomeViewModel exposes yesterday's unresolved
   missed slots; Home renders an error-tinted "Missed yesterday" banner
   (tap → History). Misses no longer vanish at midnight.
2. **Poster alarm (vs play-02)** — full-bleed Brush.linearGradient identity
   panel, huge uppercase "TIME TO TAKE YOUR MEDS" headline, theme-audited.
3. **Calendar heat + legend (vs play-04)** — 28dp day-sized heat circles on a
   4-step alpha ramp, legend row, carded grid.
4. **Honest skip** — alarm dock caption "Logged as skipped - won't remind
   again"; Home skip snackbar says the same.
5. **State-tinted Home rows** — errorContainer/primaryContainer vocabulary.
6. **Humanized schedule labels** — "Once daily" / "Specific days" / etc.
7. **History day groups** — per-day header rows with dose counts.
8. **Stock-aware snacks** — "Taken - N left" from post-decrement count.

## Gate (parent-run, final)

- BUILD SUCCESSFUL; tests 45 passed, 0 failed
- aapt: versionCode='38' versionName='1.37.0-ux33'
- APK 19,692,930 bytes
- sha256 68d33541365aa3dcb5ec6291901a0c4f9e41b4a9013c78113d665c3bffeddf05

Deferred: none from the mandatory set; no stretch items skipped
(all 8 landed).

Parent verification: per-finding grep audit (F1-F8 counts 1-8 matches),
aapt badging, JUnit XML parse, sha256.
