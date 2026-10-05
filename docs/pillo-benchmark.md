# Pillo (xyz.rtrvr.pillo) — benchmark feature set

Reference: Google Play listing + user reviews (researched 2026-10-03). Rating 4.8★, 500K+ downloads.

## Core mechanics (must-have parity)
1. **Persistent alarm**: full-screen alarm that KEEPS RINGING until user acts; survives reboot; exact alarms.
2. **Snooze flexibility**: by time (5/10/15/30/60), by location, "until after a meal"; configurable default.
3. **One-tap dose logging**: taken/skipped/late; adherence streaks; full dose log & history.
4. **Flexible schedules**: daily, specific days, custom intervals, PRN (as-needed), multi-dose/day, tapering, multiple strengths per Rx.
5. **Refill tracking**: stock counts, decrement on take, refill reminders/thresholds.
6. **Med management**: notes, dosage details, med list organization, edit/archive.

## Secondary features (Pillo has; candidates for our roadmap)
7. Health trackers: BP, glucose/HbA1c, weight, water, mood, temp, SpO2, health diary.
8. Drug interaction/safety checkers (drug-drug, drug-food, allergy, side effects, dose spacing, meal status, driving mode).
9. Caregiver support: notify someone when a dose is missed; manage dependents' meds.
10. Widgets: Med Cabinet widget, Log History widget.
11. Gamified character ("Pillo buddy"), adherence rewards, charity points.
12. Appointments/doctor management.
13. Privacy: data on device, backup + cross-device sync.

## What users HATE about Pillo (our design wins)
- Ads hijacking the alarm sound; pop-up ads.
- Un-dismissable hard reminders during calls (no off switch) → we have auto-snooze-in-call.
- Subscription paywall for core features → we are free/local.

## Known deliberate deferrals in our v1.4.0
- Location snooze, "until after meal" snooze, tapering schedules, multiple strengths per Rx
- Health trackers, interaction checkers, caregivers, widgets, gamification, sync/backup

## Deliberately out of scope (as of ux19)
Health trackers, interaction checkers, caregiver notify, gamification, sync/backup beyond CSV export/import, additional widgets (Med Cabinet, Log History), location/meal snooze, tapering schedules, multi-strength dosing — local-first scope; revisit on user request. (NextDose widget shipped in iter12.)
