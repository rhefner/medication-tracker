# Real Pillo reference set (visual ground truth)

These 8 images are the REAL Pillo app (xyz.rtrvr.pillo), captured from its
Google Play listing. Every UX reviewer and fixer in the iteration loop MUST
look at these before proposing or applying UI changes. Emulate the useful
visual/interaction patterns; do not invent from imagination.

## Visual vocabulary of the real Pillo

- **Brand canvas:** deep navy background; app surfaces are off-white/white.
- **Accents:** warm yellow for emphasis words ("Track", "Complex", "Health
  Tracker"), bright royal blue for actions/selection/adherence, coral red
  reserved for warnings/negation.
- **Shape language:** large rounded corners everywhere — cards, panels,
  buttons, chips, phone-frame mockups. Nothing square.
- **Voice:** playful, direct coaching — "Don't delay, take your meds now!",
  "TIME TO TAKE PILLS". Friendly mascot (blue pill character with big eyes).
- **Alarm screen (play-02):** bold blue-gradient full-screen card, huge white
  uppercase title, speaker icon, "View medications" affordance, and two
  bottom actions (Skip all ✕ / Reschedule ⏰). Urgency + playfulness, not
  a plain dialog.
- **Habit timer (play-07):** big circular countdown ring with huge numerals,
  "Remind you again in", pale-blue "+ 1 min" snooze chip, speech bubble with
  mascot, pagination dots for onboarding.
- **Dose history (play-04):** monthly adherence calendar inside a white card;
  color-intensity circles encode % adherence; legend below; chevron month
  nav; "View details" progressive disclosure; "Record" screen header with a
  compact share button and profile chip ("Me").
- **Schedule setup (play-03):** preset-first selection list inside a big
  white rounded panel — "1 time, Daily" … "More than 3 times, Daily", "As
  Needed", "Specific Days of the Week", "Every X Hours / Days / Weeks /
  Months". Progressive complexity: simple options first.
- **Trackers list (play-06):** card per tracker (icon + name + schedule
  meta + chevron); "+ Add Trackers" wide outlined action on top.
- **Onboarding (play-01/05/08):** benefit-first hero headlines, mascot
  illustration, trust bar ("No Sign-up | 100% Private").

## Bar for our app

Our Compose app should feel this friendly and confident: bold accent
typography, big rounded cards, color-intensity data encoding, preset-first
flows, playful-but-clear alarm language. Basic Material defaults read as a
failure at review time.
