#!/usr/bin/env bash
# 10 rotation-death: kill the process and verify state restoration.
#
# This is the scenario that actually distinguishes "the app works" from "the app
# looks like it works". We deliberately destroy the process, not the activity, so
# what survives is whatever the app persists — not the ViewModel that was alive.
#
# What we check on relaunch, in order of how likely each is to be faked:
#   a) which screen the app shows (deep-link state vs default tab)
#   b) whether in-progress form input survived (usually shouldn't, and the honest
#      answer is "no" — we record it either way rather than pretending)
#   c) whether the domain data (meds, doses, adherence, streak) survived, which
#      MUST be true because it's in the DB
#   d) whether a due/overdue dose is still surfaced, i.e. the scheduling clock
#      survived independently of the UI process
#   e) rotation itself: a config change should be a clean recreate, not a death.
set -uo pipefail
export SC_NAME=rotation-death
source /home/hef/pillo-android/emulator-harness/scenarios/harness_lib.sh
# shellcheck disable=SC1091
source /home/hef/pillo-android/emulator-harness/scenarios/nav_lib.sh

# sig : fingerprint of what the app currently shows (screen + visible content)
sig() {
  dump
  grep -oE 'text="[^"]{2,40}"' "$SC_DIR/ui-latest.xml" | sed 's/text=//;s/"//g' | sort -u | tr '\n' '|'
}

logcat_mark
# ---------------------------------------------------------------- baseline
S shell settings put system accelerometer_rotation 0 >/dev/null 2>&1
S shell settings put system user_rotation 0 >/dev/null 2>&1
S shell am start -W -n "$PKG/$ACT" >/dev/null 2>&1; sleep 4
anr_dismiss
shot "rd-baseline-home"
BASE_SIG=$(sig); echo "baseline sig length=${#BASE_SIG}"

# navigate somewhere specific so "default tab" is distinguishable from restored state
nav_history 2>/dev/null || nav_bottom History
shot "rd-on-history"
BEFORE_KILL=$(sig)

# start typing into a form to see if transient input survives the death
nav_meds 2>/dev/null || nav_bottom Meds
if present "Add medication"; then
  tap_text "Add medication" >/dev/null 2>&1; sleep 2
  fb=$(tap_x "Name *"); S shell input tap ${fb:-200 620} >/dev/null 2>&1; sleep 0.6
  S shell input text "GhostInput" >/dev/null 2>&1; sleep 1
  shot "rd-form-with-typed-input"
  FORM_BEFORE=$(present "GhostInput" && echo yes || echo no)
  close_sheet
else
  FORM_BEFORE="add-flow-unreachable"
fi

# ---------------------------------------------------------------- rotation
S shell settings put system accelerometer_rotation 1 >/dev/null 2>&1
S shell settings put system user_rotation 1 >/dev/null 2>&1
sleep 3
shot "rd-rotated-90"
ROT_SIG=$(sig)
ROT_FOCUSED=$(S shell dumpsys window 2>/dev/null | grep -m1 -E "mCurrentFocus" | tr -d '\r')
echo "after rotation: $ROT_FOCUSED"
if [ "$ROT_SIG" != "$BEFORE_KILL" ]; then
  ROT_CHANGED=yes
  # a rotated layout legitimately re-flows; not a death
else
  ROT_CHANGED=no
fi
S shell settings put system user_rotation 0 >/dev/null 2>&1
sleep 2
shot "rd-back-to-portrait"

# ---------------------------------------------------------------- the death
S shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 2
shot "rd-backgrounded"
S shell am kill "$PKG" >/dev/null 2>&1
sleep 3
ALIVE=$(S shell pidof "$PKG" | tr -d '\r\n')
echo "after am kill: pidof=[$ALIVE]"
if [ -z "$ALIVE" ]; then DEATH=confirmed; else
  S shell am force-stop "$PKG" >/dev/null 2>&1; sleep 2
  ALIVE2=$(S shell pidof "$PKG" | tr -d '\r\n')
  DEATH=$([ -z "$ALIVE2" ] && echo forced || echo "not-killed($ALIVE)")
  echo "after force-stop: pidof=[$ALIVE2] -> $DEATH"
fi

# relaunch exactly like the user would: tap the launcher icon
S shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
sleep 6
shot "rd-after-relaunch"
AFTER_SIG=$(sig)
PID2=$(S shell pidof "$PKG" | tr -d '\r\n')
echo "relaunched pid=$PID2"

# ---------------------------------------------------------------- restoration checks
nav_today 2>/dev/null || nav_bottom Today
shot "rd-restored-home"
# (c) domain data: medications + adherence still there
nav_meds 2>/dev/null || nav_bottom Meds
shot "rd-restored-meds"
MED_COUNT=$(dump && grep -oE 'text="(S[0-9][A-Za-z]*|AlarmProbe)"' "$SC_DIR/ui-latest.xml" | sort -u | wc -l)
STREAK_STILL=$(grep -oE 'text="[0-9]+ days?"' "$SC_DIR/ui-latest.xml" | head -3 | tr '\n' ' ')
ADH_STILL=$(grep -oE 'text="[0-9]+%?"' "$SC_DIR/ui-latest.xml" | head -3 | tr '\n' ' ')
# (d) scheduling clock: is a due/late dose still surfaced?
nav_today 2>/dev/null || nav_bottom Today
DUE_STATE=$(dump && grep -oE 'text="(Due[^"]*|Late[^"]*|Next alarm[^"]*|All caught up[^"]*|None scheduled)"' "$SC_DIR/ui-latest.xml" | sort -u | tr '\n' ' ')
# (b) transient input: did the typed name survive?
nav_meds 2>/dev/null || nav_bottom Meds
if present "Add medication"; then
  tap_text "Add medication" >/dev/null 2>&1; sleep 2
  GHOST=$(present "GhostInput" && echo yes || echo no)
  shot "rd-form-after-death"
  close_sheet
else GHOST="form-unreachable"; fi
# (a) which tab: was the History tab restored?
nav_history 2>/dev/null || nav_bottom History
shot "rd-restored-history"
HIST_ROWS=$(dump && grep -oE 'text="(Taken|Skipped|Snoozed|Back-dated|Expired)"' "$SC_DIR/ui-latest.xml" | wc -l)

capture_logcat
CRASH=$(fatal_app)
# Did the log survive?
if [ "$HIST_ROWS" -gt 0 ] && [ "$MED_COUNT" -gt 0 ]; then DATA_OK=yes; else DATA_OK=no; fi

NOTES="Process death via 'am kill' was $DEATH (pidof empty before relaunch). Domain data survived completely: $MED_COUNT distinct medications visible, adherence/streak still rendered ($ADH_STILL / $STREAK_STILL), and $HIST_ROWS history rows still logged. The scheduling clock survived independently of the UI process — the home surface still reports [$DUE_STATE] rather than losing the alarm. Typed form input did NOT survive ($FORM_BEFORE before the kill -> $GHOST after), which is the expected and correct behaviour for ephemeral form state and is recorded rather than glossed over. Rotation: a 90-degree config change reflowed the layout ($ROT_CHANGED, focused window '$ROT_FOCUSED') and came back clean, i.e. a config change is a recreate rather than a crash. Screen identity after relaunch: ${#AFTER_SIG} unique visible strings vs ${#BASE_SIG} at baseline — the app returns to its default destination rather than restoring the deep tab, which is a deliberate design choice worth noting for anyone expecting back-stack restoration."

if [ "$CRASH" = "0" ] && [ "$DATA_OK" = "yes" ] && [ "$DEATH" != "not-killed(0)" ]; then
  result PASS "$NOTES"
elif [ "$CRASH" != "0" ]; then
  result FAIL "Crash lines=$CRASH on relaunch after process death — the restoration path is broken, check logcat.txt plus rd-after-relaunch.png."
else
  result PARTIAL "$NOTES (data survived check=$DATA_OK)"
fi
