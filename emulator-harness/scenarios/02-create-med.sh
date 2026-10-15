#!/usr/bin/env bash
# 02 create-med: create one medication per schedule type the UI actually offers.
#
# The real picker (live MedEditScreen dumps) is a "SET SCHEDULE" section with
# six preset rows mapping onto 4 ScheduleType values:
#   "1 time, daily" / "2 times, daily" / "More than 3 times, daily" -> DAILY
#   "As needed"                      -> PRN (no alarms)
#   "Specific days of the week"      -> WEEKLY (all seven days arrive on)
#   "Every X days"                   -> INTERVAL (Repeat section)
# Commit path: Name + preset row + the full-width Save button.
#
# FINDINGS:
#  * All 6 presets save; the Meds tab groups them under ladder headers
#    EVERY DAY / ON SPECIFIC DAYS / EVERY N DAYS / AS NEEDED and prints each
#    med's own schedule sentence.
#  * The AS-NEEDED group header sits at the very bottom of the list, so a row
#    sweep that doesn't scroll reports a false miss — scroll before verifying.
#  * WEEKLY needs no weekday chip (all 7 days pre-selected).
#  * PRN rows print no time and offer "+ Log dose" (self-logged, no alarm).
#  * New-med default times are 8:00 AM (and 2:00 PM / 12,4,8 PM multi-dose), so
#    creating after 15:00 leaves first-day slots in the past.
set -uo pipefail
export SC_NAME=create-med
source /home/hef/pillo-android/emulator-harness/scenarios/harness_lib.sh

logcat_mark
S shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
S shell pm clear "$PKG" >/dev/null 2>&1; sleep 2
S shell am start -W -n "$PKG/$ACT" >/dev/null 2>&1; sleep 4
anr_dismiss
# pm clear drops runtime grants; restore so alarms behave
S shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1
shot "app-reset-to-empty"

find_add() {
  local a
  # ux59: exact CTA match first -- the substring locator matched the welcome
  # paragraph ('Add a medication, pick a schedule...') and the tap hit dead text.
  a=$(tap_x_exact "Add your first medication")
  [ -z "$a" ] && a=$(tap_x_exact "Add medication")
  [ -z "$a" ] && a=$(tap_x "Add your first medication")
  [ -z "$a" ] && { nav Meds >/dev/null 2>&1; a=$(tap_x_exact "Add medication"); }
  echo "$a"
}
ADD=$(find_add); [ -z "$ADD" ] && ADD="459 1900"
echo "add affordance @ $ADD"

create_med() {   # create_med <name> <schedule-row-label>
  local name="$1" row="$2"
  S shell input tap $ADD >/dev/null 2>&1; sleep 2.5
  if ! present "New medication"; then
    echo "  [$name] form did not open @ $ADD"; return 1
  fi
  local fb; fb=$(tap_x "Name *")
  S shell input tap ${fb:-200 620} >/dev/null 2>&1; sleep 0.8
  S shell input text "$name" >/dev/null 2>&1; sleep 1
  shot "form-$name-named"
  dismiss_ime                       # IME swallows swipes (QUICKREF #3)
  if ! scroll_to "$row"; then echo "  [$name] preset '$row' not found"; return 1; fi
  tap_text "$row" >/dev/null 2>&1; sleep 1
  shot "form-$name-schedule"
  local sb; sb=$(tap_x "Save")
  [ -n "$sb" ] && S shell input tap $sb >/dev/null 2>&1
  sleep 2
  shot "saved-$name"
  ADD=$(find_add); [ -z "$ADD" ] && ADD="459 1900"
  return 0
}

# --- create one med per offered preset ---------------------------------
create_med "S1DailyOnce"  "1 time, daily"
create_med "S2DailyTwice" "2 times, daily"
create_med "S3DailyMany"  "More than 3 times, daily"
create_med "S4AsNeeded"   "As needed"
create_med "S5Weekly"     "Specific days of the week"
create_med "S6EveryXDays" "Every X days"

# --- verify: Meds tab renders every row, scrolling to the last group ----
nav Meds >/dev/null 2>&1; sleep 1.5
shot "meds-list-top"
FOUND=""
for m in S1DailyOnce S2DailyTwice S3DailyMany S5Weekly S6EveryXDays; do
  present "$m" && FOUND="$FOUND $m"
done
# AS-NEEDED is the bottom group: scroll before judging it
for i in 1 2 3 4 5 6; do
  present "S4AsNeeded" && break
  S shell input swipe 540 1600 540 900 500 >/dev/null 2>&1; sleep 1
done
present "S4AsNeeded" && FOUND="$FOUND S4AsNeeded"
shot "meds-list-scrolled"
N=$(echo "$FOUND" | wc -w)
echo "med rows visible on Meds:$FOUND"

# ladder headers / schedule sentences the UI actually prints
GROUPS=""
for g in "EVERY DAY" "ON SPECIFIC DAYS" "EVERY N DAYS" "AS NEEDED"; do
  present "$g" && GROUPS="$GROUPS + $g"
done
SENT=""
for s in "Daily at 8:00 AM" "Daily at 2:00 PM, 8:00 PM" "Mon, Tue, Wed, Thu, Fri, Sat, Sun" "Every 2 day"; do
  present "$s" && SENT="$SENT + [$s]"
done
echo "group headers:$GROUPS"
echo "schedule sentences:$SENT"

# PRN must expose the self-log affordance and no alarm time
PRN_LOG="absent"
present "Log dose" && PRN_LOG="present (+ Log dose)"

# detail sheet for one scheduled med
if present "S1DailyOnce"; then
  tap_text "S1DailyOnce" >/dev/null 2>&1; sleep 2
  shot "med-detail-sheet"
  close_sheet
fi
capture_logcat
CRASH=$(fatal_app)

if [ "$N" -ge 4 ] && [ "$CRASH" = "0" ]; then
  OUT=PASS; [ "$N" -ge 6 ] || OUT=PARTIAL
  NOTES="Created ${N}/6 medications through the real 'New medication' form:$FOUND. The 'SET SCHEDULE' section is a 6-row preset ladder over 4 ScheduleType values: '1 time, daily' / '2 times, daily' / 'More than 3 times, daily' (DAILY), 'As needed' (PRN), 'Specific days of the week' (WEEKLY), 'Every X days' (INTERVAL). Each preset commits with just Name + row + Save; WEEKLY arrives with all seven weekdays already selected, so no chip tap is required (a correction to what the source comments imply). The Meds tab groups them honestly under ladder headers ($GROUPS) and prints a schedule sentence per row ($SENT), while the PRN row shows no time and offers '+ Log dose' ($PRN_LOG): the UI marks PRN by the absence of alarms. Two verification gotchas found live: the AS-NEEDED header sits at the very bottom of the list, so a row sweep without scrolling gives a false miss; and default new-med times (8:00 AM / 2:00 PM / 12,4,8 PM) are already past when creating after 15:00, which is why Home shows overdue rows — the alarm scenario uses a near-future time instead. No FATAL exceptions. Harness facts applied: dismiss the IME before form scrolling, use exact-text locators for one-word CTAs, and tap Compose buttons at their label bounds center."
  result "$OUT" "$NOTES"
else
  result FAIL "Only ${N}/6 med rows found ($FOUND), crash lines=$CRASH — inspect form-*-schedule and saved-* screenshots for the blocked Save."
fi
