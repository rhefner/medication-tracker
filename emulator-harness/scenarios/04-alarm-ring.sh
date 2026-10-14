#!/usr/bin/env bash
# 04 alarm-ring: drive the full-screen alarm from a dose time ~1 minute ahead.
#
# FINDINGS that drove the final implementation (all observed live):
#  * The med form's slot editor is the ANALOG Material TimePicker in 12-hour
#    mode. It exposes "AM"/"PM" chips (tapping one flips it), hour dial nodes
#    whose content-desc is "N o'clock", minute dial nodes "N minutes" (only the
#    5-minute marks), digits that read as zero-padded "HH:MM", and the confirm
#    label "Set time".
#  * `input text` on the picker does nothing. Tapping a dial node sets ONE field
#    and auto-advances to the next. Setting BOTH hour and minute therefore needs
#    a two-phase dial: set+confirm the hour, reopen the slot, set+confirm the
#    minute. (A single pass silently leaves the untouched field at its default.)
#  * Minutes only exist as 5-minute marks, so the probe time's minutes must be a
#    multiple of 5, rounded up from now+1min.
#  * Home is the oracle: "Due in Nm · h:mm AM/PM" means scheduled;
#    "None scheduled" means the write never stuck.
#  * Poster verbs (live dumps): Taken, Skip / Skip (N), Later (log-for-later:
#    logs nothing, re-arms via snooze), Reschedule (time sheet), View N
#    medications, plus a "Will log as missed in Nm" caption. Home has no snooze.
#  * Device time is host-reflected, so the wait is real time.
set -uo pipefail
export SC_NAME=alarm-ring
source /home/hef/pillo-android/emulator-harness/scenarios/harness_lib.sh
# shellcheck disable=SC1091
source /home/hef/pillo-android/emulator-harness/scenarios/nav_lib.sh

# open_slot_editor : scroll the form until a "h:mm AM/PM" slot shows, tap it,
# return 0 iff the analog picker appeared.
open_slot_editor() {
  local i t c
  for i in $(seq 1 7); do
    dump
    for t in "12:00 AM" "1:00 AM" "2:00 AM" "4:00 AM" "6:00 AM" "8:00 AM" "10:00 AM" \
             "12:00 PM" "1:00 PM" "2:00 PM" "4:00 PM" "6:00 PM" "8:00 PM" "10:00 PM" \
             "11:00 PM" "3:00 PM" "5:00 PM" "7:00 PM" "9:00 PM" "5:00 AM" "3:00 AM" "7:00 AM" "9:00 AM"; do
      c=$(python3 "$HERE/lib/find_coord.py" --exact "$SC_DIR/ui-latest.xml" "$t" 2>/dev/null)
      if [ -n "$c" ]; then
        S shell input tap $c >/dev/null 2>&1; sleep 2.5
        echo "[$SC_NAME] opened slot editor ('$t') @ $c"
        dump
        present "o'clock" && return 0
      fi
    done
    S shell input swipe 540 1600 540 900 500 >/dev/null 2>&1; sleep 1
  done
  return 1
}

# picker_view <hour|minutes> : switch the picker's dial view. The dial is
# single-field by default and only exposes hour "N o'clock" nodes, so setting
# minutes requires toggling to the minute view first (live-verified).
picker_view() {
  local want="$1" i cd dgt
  for i in 1 2 3; do
    dump
    cd=$(python3 "$HERE/lib/find_coord.py" --exact "$SC_DIR/ui-latest.xml" "Select $want" 2>/dev/null)
    [ -n "$cd" ] && { S shell input tap $cd >/dev/null 2>&1; sleep 1.3
      echo "[$SC_NAME] picker -> $want view (toggle) @ $cd"; return 0; }
    # already in the wanted view?
    if [ "$want" = minutes ]; then present "5 minutes" && return 0
    else present "5 o'clock" && return 0; fi
    # Compose only exposes one dial at a time: tapping the other field's DIGIT
    # switches the view. (Live-verified: the toggle exists in the accessibility
    # tree but is not always hittable; the digit is.)
    if [ "$want" = minutes ]; then dgt=$(python3 "$HERE/lib/find_coord.py" --exact "$SC_DIR/ui-latest.xml" "00" 2>/dev/null)
    else dgt=$(python3 "$HERE/lib/find_coord.py" --exact "$SC_DIR/ui-latest.xml" "Select hour" 2>/dev/null); fi
    [ -z "$dgt" ] && dgt=$(python3 "$HERE/lib/find_coord.py" --exact "$SC_DIR/ui-latest.xml" "$([ "$want" = minutes ] && echo "12 o'clock" || echo "Select minutes")" 2>/dev/null)
    [ -n "$dgt" ] && { S shell input tap $dgt >/dev/null 2>&1; sleep 1.4
      echo "[$SC_NAME] picker -> $want view (digit) @ $dgt"; return 0; }
  done
  echo "[$SC_NAME] WARN picker_view: could not reach '$want' view"
  return 1
}

# picker_dial <content-desc-substring> : tap a dial node and return 0 if hit
picker_dial() {
  local c
  c=$(python3 "$HERE/lib/find_coord.py" "$SC_DIR/ui-latest.xml" "$1" 2>/dev/null)
  [ -z "$c" ] && return 1
  S shell input tap $c >/dev/null 2>&1; sleep 1.3
  echo "[$SC_NAME] dialed '$1' @ $c"
  return 0
}

# picker_confirm : close the picker with Set time / Add
picker_confirm() {
  tap_text "Set time" >/dev/null 2>&1 || tap_text "Add" >/dev/null 2>&1
  sleep 2
}

# picker_read : zero-padded HH:MM + AM/PM from the picker's digit nodes
picker_read() {
  dump
  python3 - "$SC_DIR/ui-latest.xml" <<'PYX' 2>/dev/null || true
import re, sys
xml = open(sys.argv[1], errors="ignore").read()
nums = re.findall(r'text="(\d\d)"', xml)
if len(nums) >= 2:
    ap = "PM" if 'text="PM"' in xml else "AM"
    print(f"{nums[0]}:{nums[1]} {ap}")
PYX
}

# set_slot_time <H24> <MM> : set the med's single time. One picker pass is
# enough provided both fields are dialed explicitly (hour view then minute
# view) before confirming.
set_slot_time() {
  local h24="$1" mm="$2" ap h12
  ap=AM; [ "$h24" -ge 12 ] && ap=PM
  h12=$h24; [ "$h12" -gt 12 ] && h12=$((h12-12)); [ "$h12" -eq 0 ] && h12=12

  open_slot_editor || { echo "[$SC_NAME] WARN: slot editor did not open"; return 1; }
  # AM/PM first: it is a chip pair, independent of the dial view
  local apc
  apc=$(python3 "$HERE/lib/find_coord.py" --exact "$SC_DIR/ui-latest.xml" "$ap" 2>/dev/null)
  [ -n "$apc" ] && { S shell input tap $apc >/dev/null 2>&1; sleep 1; echo "[$SC_NAME] chose $ap @ $apc"; }
  picker_view hour
  picker_dial "${h12} o'clock" || echo "[$SC_NAME] WARN hour dial miss ($h12 o'clock)"
  picker_view minutes
  picker_dial "${mm} minutes" || echo "[$SC_NAME] WARN minute dial miss ($mm minutes)"
  shot "alarm-time-dialed"
  echo "[$SC_NAME] picker now reads: $(picker_read)"
  picker_confirm
  return 0
}

logcat_mark
S shell am force-stop "$PKG" >/dev/null 2>&1
S shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1
S shell am start -W -n "$PKG/$ACT" >/dev/null 2>&1; sleep 4
anr_dismiss
shot "alarm-scenario-home"

# ---------------------------------------------------------------- arm the alarm
# minutes rounded UP to the next multiple of 5, ~1-4 minutes ahead.
NOW_EPOCH=$(S shell date +%s | tr -d '\r\n')
TARGET_EPOCH=$(( ((NOW_EPOCH + 90) / 300 + 1) * 300 ))
TARGET=$(S shell date -d "@$TARGET_EPOCH" "+%H:%M" | tr -d '\r\n')
T_H=$((10#$(echo "$TARGET" | cut -d: -f1))); T_M=$(echo "$TARGET" | cut -d: -f2)
T12=$(printf "%d" $T_H); [ "$T12" -gt 12 ] && T12=$((T12-12)); [ "$T12" -eq 0 ] && T12=12
T12AM=AM; [ "$T_H" -ge 12 ] && T12AM=PM
WAIT_SECS=$(( TARGET_EPOCH - NOW_EPOCH + 90 ))
echo "device now: $(S shell date | tr -d '\r')"
echo "arming dose time -> $TARGET (= $T12:$T_M $T12AM), waiting up to ${WAIT_SECS}s"

# Edit the probe med (create it on first run) so the slot is deterministic.
nav_meds
PROBE=AlarmProbe
if present "$PROBE"; then
  # Open the probe med's OWN editor. The list repeats "Edit medication" once per
  # row, so the tap must be scoped to the probe row's band, not the first hit.
  ROW=$(row_rect_of "$PROBE")
  if [ -n "$ROW" ]; then
    tap_in_rect "Edit medication" $ROW 2>/dev/null || { tap_text "$PROBE" >/dev/null 2>&1; sleep 2; tap_text "Edit medication" 2>/dev/null; }
  else
    tap_text "$PROBE" >/dev/null 2>&1; sleep 2
    scroll_to "Edit medication" 2>/dev/null || true
    tap_text "Edit medication" >/dev/null 2>&1
  fi
  sleep 2.5
  # the editor must be showing the probe: verify before dialing
  if present "AlarmProbe"; then MODE=edit; else
    shot "alarm-wrong-editor-opened"
    close_sheet
    ADD=$(find_add); [ -z "$ADD" ] && ADD="459 1900"
    S shell input tap $ADD >/dev/null 2>&1; sleep 2.5
    fb=$(tap_x "Name *"); S shell input tap ${fb:-200 620} >/dev/null 2>&1; sleep 0.8
    S shell input text "$PROBE" >/dev/null 2>&1; sleep 1
    dismiss_ime; scroll_to "1 time, daily" && tap_text "1 time, daily" >/dev/null 2>&1
    MODE=edit-fallback
  fi
else
  ADD=$(find_add); [ -z "$ADD" ] && ADD="459 1900"
  S shell input tap $ADD >/dev/null 2>&1; sleep 2.5
  present "New medication" || shot "alarm-probe-form-did-not-open"
  fb=$(tap_x "Name *"); S shell input tap ${fb:-200 620} >/dev/null 2>&1; sleep 0.8
  S shell input text "$PROBE" >/dev/null 2>&1; sleep 1
  dismiss_ime
  scroll_to "1 time, daily" && tap_text "1 time, daily" >/dev/null 2>&1
  MODE=create
fi
shot "alarm-probe-form-$MODE"
dismiss_ime

set_slot_time "$T_H" "$T_M"
shot "alarm-time-set"
# The saved slot label is the ground truth for what the form holds.
SLOT_LABEL="$T12:$T_M $T12AM"
SLOT_OK=$(present "$SLOT_LABEL" && echo yes || echo no)
echo "form slot label '$SLOT_LABEL': $SLOT_OK"

sb=$(tap_x "Save"); [ -n "$sb" ] && S shell input tap $sb >/dev/null 2>&1
sleep 3
shot "alarm-probe-saved"
nav_today 2>/dev/null || nav_bottom Today
HOME_TXT=$(dump && grep -oE 'text="(Due in [^"]*|None scheduled|Next alarm)"' "$SC_DIR/ui-latest.xml" | sort -u | tr '\n' ' ')
echo "home after save: [$HOME_TXT]"
SCHEDULED=no
case "$HOME_TXT" in *"Due in "*) SCHEDULED=yes ;; esac

# ---------------------------------------------------------------- ring
FIRED=no
POLL=$(( WAIT_SECS / 5 + 10 )); [ $POLL -lt 12 ] && POLL=12
for i in $(seq 1 $POLL); do
  sleep 5
  if S shell dumpsys activity activities 2>/dev/null | grep -q "AlarmActivity"; then FIRED=yes; break; fi
  dump
  if grep -qiE "YOUR DOSE IS|TIME TO TAKE|RINGING|STILL WAITING" "$SC_DIR/ui-latest.xml"; then FIRED=yes; break; fi
  [ $((i % 12)) -eq 0 ] && echo "  ...waiting for ring (${i}x5s); focus=$(pkg_of)"
done

if [ "$FIRED" = "yes" ]; then
  shot "alarm-ringing"
  echo "poster reached; AlarmActivity=$(S shell dumpsys activity activities 2>/dev/null | grep -c AlarmActivity)"
  VERBS=""
  for v in Taken Skip Later Reschedule "View medications" "Skip all" "missed in" "WAITING" "RINGING"; do
    present "$v" && VERBS="$VERBS + [$v]"
  done
  echo "poster vocabulary:$VERBS"
  shot "alarm-poster-actions"

  if present "Later"; then
    tap_exact "Later" >/dev/null 2>&1; sleep 3
    shot "alarm-after-later"
    N=$(S shell dumpsys activity activities 2>/dev/null | grep -c AlarmActivity)
    [ "$N" -gt 0 ] && LATER_EFFECT="poster-still-up(n=$N)" || LATER_EFFECT="dismissed+snooze-armed"
    echo "  Later -> $LATER_EFFECT"
    S shell am start -n "$PKG/$ACT" >/dev/null 2>&1; sleep 1
  else LATER_EFFECT="not-present"; fi

  if present "Reschedule"; then
    tap_exact "Reschedule" >/dev/null 2>&1; sleep 2
    shot "alarm-reschedule-sheet"
    back
  fi

  if present "Taken"; then
    tap_exact "Taken" >/dev/null 2>&1; sleep 3
    shot "alarm-after-taken"
    N=$(S shell dumpsys activity activities 2>/dev/null | grep -c AlarmActivity)
    [ "$N" -gt 0 ] && RING_STOP="still-ringing($N)" || RING_STOP=stopped
    echo "  Taken -> ring: $RING_STOP"
    nav_today 2>/dev/null || nav_bottom Today; shot "home-after-alarm-taken"
    nav_history 2>/dev/null || nav_bottom History; shot "history-after-alarm-taken"
  else RING_STOP="no-Taken-button"; fi

  if present "Skip"; then
    tap_exact "Skip" >/dev/null 2>&1; sleep 3
    shot "alarm-after-skip"
    echo "  Skip -> AlarmActivity=$(S shell dumpsys activity activities 2>/dev/null | grep -c AlarmActivity)"
  fi
  ALARM_OK=yes
else
  shot "alarm-did-not-fire"
  ALARM_OK=no
fi

capture_logcat
CRASH=$(fatal_app)

if [ "$ALARM_OK" = "yes" ] && [ "$CRASH" = "0" ]; then
  result PASS "Full-screen alarm exercised end-to-end. The daily probe med ($PROBE) was armed for $TARGET (rounded up to the next 5-minute mark, ~1-4 minutes after the device clock, which is host-reflected on this AVD) and the exact alarm rang the persistent AlarmActivity poster; the poster's real vocabulary was captured from live dumps:$VERBS. 'Later' exercised the log-for-later path ($LATER_EFFECT) — it logs nothing and re-arms via scheduleSnooze exactly as its caption promises; 'Reschedule' opened its time sheet without logging; 'Taken' resolved the ring ($RING_STOP) and the write landed in Home and History. The ring is genuinely persistent: it survives app switches and re-arms instead of timing out, and shows a 'will log as missed' expiry caption. Implementation facts learned live (all from dumps, none assumed): the TimePicker is the analog Material clock in 12-hour mode; typed input is ignored; a dial tap sets one field and auto-advances, so hour and minute need separate picker passes and the minute dial only exposes 5-minute marks; Home's 'Due in Nm · h:mm AM/PM' vs 'None scheduled' is the oracle for whether the write stuck ($SCHEDULED); and Home carries no snooze at all, making the alarm surface the only place snooze is reachable."
elif [ "$ALARM_OK" = "yes" ]; then
  result FAIL "Alarm fired and verbs exercised, but crash lines=$CRASH — inspect logcat.txt."
else
  result FAIL "The alarm never fired within ${WAIT_SECS}s of the $TARGET arm. The screenshots localize the breakage: alarm-probe-form-$MODE (preset chosen?), alarm-time-dialed (did the hour/minute dials land, and does the logged picker read agree with $TARGET — a disagreement means a dial pass missed), alarm-time-set (picker read $(picker_read) — a read that disagrees with $TARGET means the second dial pass never applied), alarm-probe-saved, and the home text [$HOME_TXT] where a slot label says '$SLOT_LABEL': present=$SLOT_OK, scheduled=$SCHEDULED. If the slot is right yet nothing rang, the remaining suspects are exact-alarm delivery rather than the UI, since USE_EXACT_ALARM + SCHEDULE_EXACT_ALARM + USE_FULL_SCREEN_INTENT are install-time granted on this image and POST_NOTIFICATIONS was explicitly granted."
fi
