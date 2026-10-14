#!/usr/bin/env bash
# ux45 FSI clean retest (per runs/ux45/NEXT.md protocol):
#   fresh pm clear -> arm single dose ~2.5min ahead (next 5-min mark) ->
#   screen OFF -> wait for due+25s -> verify AlarmActivity raised (dumpsys)
#   -> wake, capture lockscreen/poster state.
# Fixes the ux45 pollution: no TIME_SET clock freeze; single fresh med only.
set -uo pipefail
export SC_NAME=fsi-retest
export EVID_ROOT=/home/hef/pillo-android/emulator-harness/runs/ux45
source /home/hef/pillo-android/emulator-harness/scenarios/harness_lib.sh
# shellcheck disable=SC1091
source /home/hef/pillo-android/emulator-harness/scenarios/nav_lib.sh

# ---- picker helpers (verbatim from 04-alarm-ring.sh) ----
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
picker_view() {
  local want="$1" i cd dgt
  for i in 1 2 3; do
    dump
    cd=$(python3 "$HERE/lib/find_coord.py" --exact "$SC_DIR/ui-latest.xml" "Select $want" 2>/dev/null)
    [ -n "$cd" ] && { S shell input tap $cd >/dev/null 2>&1; sleep 1.3
      echo "[$SC_NAME] picker -> $want view (toggle) @ $cd"; return 0; }
    if [ "$want" = minutes ]; then present "5 minutes" && return 0
    else present "5 o'clock" && return 0; fi
    if [ "$want" = minutes ]; then dgt=$(python3 "$HERE/lib/find_coord.py" --exact "$SC_DIR/ui-latest.xml" "00" 2>/dev/null)
    else dgt=$(python3 "$HERE/lib/find_coord.py" --exact "$SC_DIR/ui-latest.xml" "Select hour" 2>/dev/null); fi
    [ -z "$dgt" ] && dgt=$(python3 "$HERE/lib/find_coord.py" --exact "$SC_DIR/ui-latest.xml" "$([ "$want" = minutes ] && echo "12 o'clock" || echo "Select minutes")" 2>/dev/null)
    [ -n "$dgt" ] && { S shell input tap $dgt >/dev/null 2>&1; sleep 1.4
      echo "[$SC_NAME] picker -> $want view (digit) @ $dgt"; return 0; }
  done
  echo "[$SC_NAME] WARN picker_view: could not reach '$want' view"
  return 1
}
picker_dial() {
  local c
  c=$(python3 "$HERE/lib/find_coord.py" "$SC_DIR/ui-latest.xml" "$1" 2>/dev/null)
  [ -z "$c" ] && return 1
  S shell input tap $c >/dev/null 2>&1; sleep 1.3
  echo "[$SC_NAME] dialed '$1' @ $c"
  return 0
}
picker_confirm() {
  tap_text "Set time" >/dev/null 2>&1 || tap_text "Add" >/dev/null 2>&1
  sleep 2
}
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
set_slot_time() {
  local h24="$1" mm="$2" ap h12
  ap=AM; [ "$h24" -ge 12 ] && ap=PM
  h12=$h24; [ "$h12" -gt 12 ] && h12=$((h12-12)); [ "$h12" -eq 0 ] && h12=12
  open_slot_editor || { echo "[$SC_NAME] WARN: slot editor did not open"; return 1; }
  local apc
  apc=$(python3 "$HERE/lib/find_coord.py" --exact "$SC_DIR/ui-latest.xml" "$ap" 2>/dev/null)
  [ -n "$apc" ] && { S shell input tap $apc >/dev/null 2>&1; sleep 1; echo "[$SC_NAME] chose $ap @ $apc"; }
  picker_view hour
  picker_dial "${h12} o'clock" || echo "[$SC_NAME] WARN hour dial miss ($h12 o'clock)"
  picker_view minutes
  picker_dial "${mm} minutes" || echo "[$SC_NAME] WARN minute dial miss ($mm minutes)"
  shot "fsi-time-dialed"
  echo "[$SC_NAME] picker now reads: $(picker_read)"
  picker_confirm
  return 0
}

# ============================ scenario body ============================
logcat_mark
echo "[$SC_NAME] fresh state: pm clear $PKG"
S shell pm clear "$PKG" >/dev/null 2>&1
S shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1
S shell am start -W -n "$PKG$ACT" >/dev/null 2>&1
# cold start can lag; wait until the app actually owns the focus
for i in $(seq 1 10); do
  grep -q pillo <(S shell dumpsys window 2>/dev/null | grep mCurrentFocus) && break
  sleep 2; S shell am start -W -n "$PKG$ACT" >/dev/null 2>&1
done
sleep 3
anr_dismiss
shot "fsi-fresh-home"

# exact-text tap: tap_x's contains-mode hits the container whose content-desc
# ends with 'Add medication' and taps the card middle instead of the button
tap_exact() {
  local c
  dump
  c=$(python3 "$HERE/lib/find_coord.py" --exact "$SC_DIR/ui-latest.xml" "$1" 2>/dev/null)
  [ -z "$c" ] && return 1
  S shell input tap $c >/dev/null 2>&1
  return 0
}

# hero CTA or + button into the med form; ANR-safe retry (System UI ANRs on
# this image right after cold start and eats the first tap)
enter_form() {
  local i
  for i in 1 2 3; do
    anr_dismiss
    present "Name \*" && return 0
    if present "Add your first medication"; then
      tap_exact "Add your first medication" || tap_x "Add your first medication"
    elif present "Add medication"; then
      tap_exact "Add medication" || tap_x "Add medication"
    else
      ADD=$(find_add); [ -z "$ADD" ] && ADD="459 1900"
      S shell input tap $ADD >/dev/null 2>&1
    fi
    sleep 3
  done
  present "Name \*"
}
enter_form || true
shot "fsi-form-attempted"
fb=$(tap_x "Name *"); S shell input tap ${fb:-200 620} >/dev/null 2>&1; sleep 0.8
S shell input text "FSIRetest" >/dev/null 2>&1; sleep 1
dismiss_ime
shot "fsi-form-filled"

# arm: next 5-minute mark >= now+150s (~2.5min), real device clock only
NOW_EPOCH=$(S shell date +%s | tr -d '\r\n')
TARGET_EPOCH=$(( ((NOW_EPOCH + 150) / 300 + 1) * 300 ))
TARGET=$(S shell date -d "@$TARGET_EPOCH" "+%H:%M" | tr -d '\r\n')
T_H=$((10#$(echo "$TARGET" | cut -d: -f1))); T_M=$(echo "$TARGET" | cut -d: -f2)
WAIT_SECS=$(( TARGET_EPOCH - NOW_EPOCH + 25 ))
echo "[$SC_NAME] device now epoch=$NOW_EPOCH; arming dose $TARGET; will wait ${WAIT_SECS}s incl. +25s grace"
set_slot_time "$T_H" "$T_M"
shot "fsi-time-set"

sb=$(tap_x "Save"); [ -n "$sb" ] && S shell input tap $sb >/dev/null 2>&1
sleep 3
shot "fsi-saved"
nav_today 2>/dev/null || nav_bottom Today
HOME_TXT=$(dump && grep -oE 'text="(Due in [^"]*|None scheduled|Next alarm)"' "$SC_DIR/ui-latest.xml" | sort -u | tr '\n' ' ')
echo "[$SC_NAME] home after save: [$HOME_TXT]"
SCHEDULED=no; case "$HOME_TXT" in *"Due in "*) SCHEDULED=yes ;; esac

# screen OFF (only if awake), then wait for due+grace polling AlarmActivity
WK=$(S shell dumpsys power | grep -o 'mWakefulness=[A-Za-z]*' | head -1)
echo "[$SC_NAME] power before: $WK"
case "$WK" in *Awake*) S shell input keyevent 26 >/dev/null 2>&1; sleep 2 ;; esac
S shell dumpsys power | grep -o 'mWakefulness=[A-Za-z]*' | head -1 > "$SC_DIR/power-off.txt"
cat "$SC_DIR/power-off.txt"
shot "fsi-screen-off"

FIRED=no; FIRED_AT=""
END=$(( $(date +%s) + WAIT_SECS + 20 ))
while [ "$(date +%s)" -lt "$END" ]; do
  if S shell dumpsys activity activities 2>/dev/null | grep -q "AlarmActivity"; then
    FIRED=yes; FIRED_AT=$(date +%H:%M:%S); break
  fi
  sleep 5
done
echo "[$SC_NAME] FSI raised (screen off): FIRED=$FIRED at $FIRED_AT"
S shell dumpsys activity activities 2>/dev/null | grep -E "AlarmActivity|topResumedActivity" | head -4 > "$SC_DIR/activities-at-fire.txt"
cat "$SC_DIR/activities-at-fire.txt"
S logcat -d 2>/dev/null | grep -iE "fullScreenIntent|FullScreenNotif|AlarmActivity" | tail -20 > "$SC_DIR/logcat-fsi.txt"

# wake and capture what is on screen (lockscreen/poster/launcher)
S shell input keyevent 224 >/dev/null 2>&1; sleep 2   # WAKEUP
S shell input keyevent 82 >/dev/null 2>&1; sleep 1.5  # unlock swipe if keyguard
shot "fsi-after-wake"
dump
POSTER=$(grep -cE 'text="(Taken|Skip|Later|Reschedule)"' "$SC_DIR/ui-latest.xml" || true)
AA=$(S shell dumpsys activity activities 2>/dev/null | grep -c AlarmActivity)
echo "[$SC_NAME] after wake: poster-verbs=$POSTER AlarmActivity-refs=$AA"

NOTES="fresh pm clear; single med FSIRetest @$TARGET (next 5-min mark, no clock freeze); screen off before due; FSI raised=$FIRED at ${FIRED_AT:-never} (window due+25s); poster verbs on wake=$POSTER; scheduled-flag=$SCHEDULED; see activities-at-fire.txt + logcat-fsi.txt"
if [ "$FIRED" = yes ] && [ "$SCHEDULED" = yes ]; then result PASS "$NOTES"
elif [ "$SCHEDULED" = yes ]; then result PARTIAL "$NOTES"
else result FAIL "$NOTES"; fi
