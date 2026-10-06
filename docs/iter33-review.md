# Iteration 33 — merged findings (flow reviewer + screenshot-grounded reviewer)

User mandate: all reviews grounded in the real-Pillo set (docs/reference/pillo/). Fix priority order below; items 1-4 mandatory, 5-8 stretch.

## 1. HIGH (correctness) Missed doses vanish at midnight
HomeViewModel.kt:109-110: an unlogged slot shows MISSED only while it is today's; yesterday's misses never reach History and adherence drops with no visible cause.
FIX: on Home, derive a deadened "Missed yesterday" banner (error-tint, tap -> History) from yesterday's unresolved slots. Minimum viable: VM adds yesterday MISSED list to state; Home renders banner above the dose list, below summary.

## 2. HIGH (vs play-02) Alarm screen is a flat form, not a poster
AlarmActivity.kt: flat background, 16sp coaching line, green scheme; play-02 is full-bleed saturated gradient + huge UPPERCASE headline + speaker chip + round bottom actions.
FIX: full-bleed royal-blue gradient (Brush.linearGradient) behind identity block; huge uppercase headline ~34sp Black "TIME TO TAKE YOUR MEDS" (overdue variant: "YOUR DOSE IS WAITING") with one yellow-emphasis word; pale circular speaker icon chip; round the action dock 24dp off-white. Keep dock insets from iter29. Theme-aware: in light theme keep contrast (dark-blue gradient, white text) regardless of scheme - gradient is deliberate decorative, audit it.

## 3. HIGH (vs play-04) Calendar adherence heat invisible
CalendarScreen.kt L164-227: 5dp dot <=0.55 alpha under 13sp numeral, no legend, no card.
FIX: day-sized filled circle ~28dp behind numeral, 4-step alpha ramp .15/.45/.75/1 by ratio bucket; 4-swatch legend row (0/50/99/100%) under grid; wrap month header + grid + legend in one rounded Card.

## 4. HIGH (correctness) Skip hides its semantics
Alarm dock + Home DoseRow: bare "Skip" silently+permanently logs SKIPPED, no re-fire, no undo from alarm.
FIX: alarm button label "Skip dose" + caption under dock "Logged as skipped - won't remind again"; Home snackbar after skip: "Skipped - won't remind again".

## 5. MEDIUM (energy, vs play-02/04) Home Today flat mono-white stack
FIX: DUE rows primary-wash fill + 16sp SemiBold name; MISSED rows error-tint fill; section headers become count-badge chips ("Due 3"); celebration headline gets one yellow-emphasis word.

## 6. MEDIUM (vs play-03) Schedule editor leads with enum jargon
FIX minimum: humanize chip labels ("Once daily", "Specific days", "Every N days", "As needed") via a label map; stretch: vertical preset list in rounded panel. Do minimum only.

## 7. MEDIUM (flow) History flat wall
FIX: day group header rows "Wed, Oct 3 - 4 doses" before each day group (reuse SectionHeader style, non-sticky).

## 8. MEDIUM (flow) Stock decrement invisible
FIX: post-log snackbar includes remaining stock ("Taken - 11 left") from post-decrement count; DoseRow trailing stock chip when count <= threshold, error tint.

## Verification
docs/iter33b-fix-report.md: test count, aapt head -1, sha256, size, git log -1.
