#!/usr/bin/env bash
# Shared adb harness helpers for the Pillo phase-1 scenario matrix.
# Evidence contract: runs/iter1/<scenario>/ -> NN-step.png screenshots,
# ui-<NN>.xml per-step dumps, ui.xml final dump, logcat.txt,
# result.json {scenario, steps:[{action,shot}], outcome, notes}.
# Sourced, never executed directly.
export PATH=/home/hef/.local/android-toolchain/sdk/platform-tools:$PATH
ADB=/home/hef/.local/android-toolchain/sdk/platform-tools/adb
SER=emulator-5570
PKG=com.hefner.pillo
ACT=.ui.PilloMainActivity
A="adb -s $SER"
APK=/home/hef/pillo-android/app/build/outputs/apk/debug/app-debug.apk

: ${EVID_ROOT:=/home/hef/pillo-android/emulator-harness/runs/iter1}
SC_NAME=${SC_NAME:?SC_NAME must be exported before sourcing harness_lib.sh}
SC_DIR="$EVID_ROOT/$SC_NAME"
mkdir -p "$SC_DIR"
HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
STEP=0
: > "$SC_DIR/.steps.jsonl"
: > "$SC_DIR/ui-index.jsonl"
: > "$SC_DIR/ui-latest.xml"

S()  { $A "$@" 2>/dev/null; }
Sx() { $A "$@" 2>&1; }

# _find <xml-file> <needle> : coords of first node whose text/content-desc
# contains needle. The locator lives in lib/find_node.py as a real script file
# because `python3 - <args>` mis-binds sys.argv under this harness's bash and
# silently returns empty coordinates.
_find() {
  local f="$1" n="$2"
  [ -f "$f" ] || return 1
  python3 "$HERE/lib/find_node.py" "$f" "$n" 2>/dev/null
}

# dismiss ANR / "isn't responding" dialogs that appear on this headless image
anr_dismiss() {
  if S shell uiautomator dump /sdcard/_a.xml >/dev/null 2>&1 &&
     S pull /sdcard/_a.xml /tmp/_a.xml >/dev/null 2>&1; then
    if grep -q "isn't responding" /tmp/_a.xml; then
      local b
      b=$(_find /tmp/_a.xml "Wait")
      if [ -n "$b" ]; then
        S shell input tap $b >/dev/null 2>&1; sleep 2; return 0
      fi
      S shell input keyevent 4 >/dev/null 2>&1; sleep 1
    fi
  fi
  return 0
}

# dump : refresh ui-latest.xml without a screenshot (for element location)
# _dumpnode <dest> : fresh UI dump into <dest>. ux45 harness repair: a failed
# uiautomator dump used to leave the PREVIOUS /sdcard/ui.xml in place, and the
# pull happily restored it — 09-fontScale then analyzed the wrong screen and
# reported 0 overlaps (false-negative). Now the remote file is removed first and
# the pull is verified to contain nodes before it replaces <dest>.
_dumpnode() {
  local dest="$1" tmp="$1.tmp" i
  for i in 1 2 3; do
    S shell rm -f /sdcard/ui.xml >/dev/null 2>&1
    S shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    S pull /sdcard/ui.xml "$tmp" >/dev/null 2>&1
    if [ -s "$tmp" ] && grep -q '<node' "$tmp" 2>/dev/null; then
      mv -f "$tmp" "$dest"; return 0
    fi
    sleep 1.5
  done
  rm -f "$tmp" 2>/dev/null
  return 1
}

dump() { _dumpnode "$SC_DIR/ui-latest.xml"; }

# shot <label> : screencap -> NN-step.png + ui-NN.xml, journal the step
shot() {
  local label="$1" n
  STEP=$((STEP+1)); n=$(printf %02d "$STEP")
  S exec-out screencap -p > "$SC_DIR/${n}-step.png"
  _dumpnode "$SC_DIR/ui-$n.xml" || true
  cp -f "$SC_DIR/ui-$n.xml" "$SC_DIR/ui-latest.xml" 2>/dev/null
  # ux45 harness repair: an unchanged frame is a finding, not evidence of action —
  # say so inline instead of letting byte-identical before/after pairs pose as proof.
  PREV_N=$(printf %02d $((10#$n-1)))
  [ -f "$SC_DIR/${PREV_N}-step.png" ] && cmp -s "$SC_DIR/${PREV_N}-step.png" "$SC_DIR/${n}-step.png" \
    && echo "[$SC_NAME] note: step $n frame is byte-identical to $PREV_N (no visible change)"
  python3 "$HERE/lib/journal.py" "$SC_DIR" "$label" "$n"
  echo "[$SC_NAME] step $n: $label"
}

# tap_text <needle> : tap center of first node whose text/content-desc contains needle
tap_text() {
  local n="$1" b
  dump
  b=$(_find "$SC_DIR/ui-latest.xml" "$n")
  if [ -z "$b" ]; then echo "[$SC_NAME] WARN tap_text: '$n' not found"; return 1; fi
  S shell input tap $b >/dev/null 2>&1; sleep 1.4
  echo "[$SC_NAME] tapped '$n' @ $b"; return 0
}

# text_tap_any a b c : tap the first needle that exists in the live dump
text_tap_any() {
  local t
  for t in "$@"; do if tap_text "$t" 2>/dev/null; then echo "[$SC_NAME] (matched '$t')"; return 0; fi; done
  return 1
}

# tap_exact <label> : tap the node whose text equals <label> exactly (needed when
# the same word appears inside longer strings, e.g. the dialog's bare "Allow")
tap_exact() {
  local n="$1" b
  dump
  b=$(python3 "$HERE/lib/find_exact.py" "$SC_DIR/ui-latest.xml" "$n" 2>/dev/null)
  if [ -z "$b" ]; then echo "[$SC_NAME] WARN tap_exact: '$n' not found"; return 1; fi
  S shell input tap $b >/dev/null 2>&1; sleep 1.4
  echo "[$SC_NAME] tapped (=) '$n' @ $b"; return 0
}

# dismiss_ime : the soft keyboard swallows swipe gestures on this image, so
# scroll attempts silently do nothing while a field has focus (see QUICKREF #3)
dismiss_ime() {
  S shell input keyevent 111 >/dev/null 2>&1; sleep 0.8
}

# scroll_to <needle> : dismiss IME, then swipe until needle appears (max 8 tries)
scroll_to() {
  # ux45 harness repair: '1 time, daily' (schedule presets) was unreachable — the
  # fixed 700px down-swipe either overshot the chip inside the form's scroll or
  # never reached it, and there was no way back. Now: variable stride, then a
  # bounded up-swipe recovery pass before giving up.
  local n="$1" i=0
  present "$n" && return 0
  dismiss_ime
  while [ $i -lt 6 ]; do
    S shell input swipe 540 1600 540 900 500 >/dev/null 2>&1
    sleep 1
    present "$n" && return 0
    i=$((i+1))
  done
  # overshoot recovery: shorter swipes, then walk back up
  for i in 1 2 3; do
    S shell input swipe 540 1400 540 1000 400 >/dev/null 2>&1; sleep 1
    present "$n" && return 0
  done
  for i in 1 2 3; do
    S shell input swipe 540 1000 540 1500 400 >/dev/null 2>&1; sleep 1
    present "$n" && return 0
  done
  echo "[$SC_NAME] WARN scroll_to: '$n' not reachable"; return 1
}

# present <needle> : 0 if needle is in the live dump (case-insensitive).
# Retries up to 3 times: Compose animations and in-flight screen transitions
# can legitimately miss a dump, and a single miss reads as "not in the app".
present() {
  local i
  for i in 1 2 3; do
    dump
    grep -qi "$1" "$SC_DIR/ui-latest.xml" && return 0
    [ $i -lt 3 ] && sleep 1
  done
  return 1
}
assert_text() { present "$1"; }

# type_text <x> <y> <text> : focus field at x,y then type (spaces -> %s)
type_text() {
  local x="$1" y="$2" t="$3"
  S shell input tap "$x" "$y" >/dev/null 2>&1; sleep 0.6
  S shell input text "$(echo "$t" | sed 's/ /%s/g')" >/dev/null 2>&1; sleep 0.8
  echo "[$SC_NAME] typed '$t' at $x,$y"
}

# tap_x <needle> : print center coords of a needle (no tap)
tap_x() {
  dump
  _find "$SC_DIR/ui-latest.xml" "$1"
}

# tap_x_exact <text> : coords of a node whose text EQUALS the needle.
# ux59: substring locators kept hitting the welcome paragraph instead of the
# CTA ('Add a medication, pick...' vs 'Add your first medication') and the
# create-med opener tap landed on dead text -- form never opened (6/6 in
# runs/ux59/02). Same contract as tap_x.
tap_x_exact() {
  dump
  python3 "$HERE/lib/find_exact.py" "$SC_DIR/ui-latest.xml" "$1" 2>/dev/null
}

# pkg_of : which package owns the currently focused hierarchy
pkg_of() {
  dump
  grep -o 'package="[^"]*"' "$SC_DIR/ui-latest.xml" | sort -u | tr '\n' ' '
}

swipe_up()   { S shell input swipe 540 1800 540 700 400 >/dev/null 2>&1; sleep 0.9; }
swipe_down() { S shell input swipe 540 700 540 1800 400 >/dev/null 2>&1; sleep 0.9; }

# relaunch : force-stop then start main activity
relaunch() {
  S shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  S shell am start -W -n "$PKG/$ACT" >/dev/null 2>&1; sleep 3; anr_dismiss
}

# nav <Today|Meds|History|Calendar|Settings>
nav() { tap_text "$1" || echo "[$SC_NAME] WARN nav: '$1' not found"; }

close_sheet() { tap_text "Close" 2>/dev/null || { S shell input keyevent 4 >/dev/null 2>&1; sleep 1; }; }
back() { S shell input keyevent 4 >/dev/null 2>&1; sleep 1.1; }


# list_nodes <needle> : all matching nodes as "x y <match-label>" (nearest first
# by y). A list screen repeats a label (e.g. one "Edit medication" per row), so
# a single-node locator picks the wrong row; list_nodes lets a caller choose.
list_nodes() {
  local f="$SC_DIR/ui-latest.xml"
  dump
  python3 "$HERE/lib/list_nodes.py" "$f" "$1" 2>/dev/null
}

# nearest <needle> <y> : the y coordinate of the closest node above <y>. Used to
# attribute a repeated per-row control to the right row.
nearest_y() {
  local needle="$1" target="$2"
  list_nodes "$needle" | awk -v t="$target" '
    { split($0, p, " "); y=$3+0;
      if (y <= t && (best == "" || y > best)) best = y }
    END { if (best == "") { min = 1e9; for (i=1;i<=NF;i++) {} } print best }'
}

# tap_near <needle> <y> : tap the instance of <needle> whose y is closest to <y>.
# This is the correct way to drive a list of identical buttons.
tap_near() {
  local needle="$1" target="$2" c
  c=$(list_nodes "$needle" | sort -k3 -n | awk -v t="$target" '
        { d = ($3+0 > t) ? ($3+0) - t : t - ($3+0); if (d < bestd || bestd == "") { bestd = d; b = $1 " " $2 } }
        END { print b }')
  if [ -z "$c" ]; then echo "[$SC_NAME] WARN tap_near: '$needle' near y=$target not found"; return 1; fi
  S shell input tap $c >/dev/null 2>&1; sleep 1.4
  echo "[$SC_NAME] tapped '$needle' near y=$target @ $c"; return 0
}

# tap_list_item <label> : tap the node whose text/content-desc EQUALS <label>.
# On list screens the same word appears inside longer labels too (e.g. "Late"
# inside "Missed yesterday"), so equality avoids grabbing the wrong row.
tap_list_item() { tap_exact "$1"; }

# row_bounds [needle] : print "y1 y2" of the visual row(s) currently visible,
# derived from the card/row anchors that compose renders per medication. If a
# content needle is supplied, only rows containing it are returned.
row_bounds() {
  dump
  python3 "$HERE/lib/row_bounds.py" "$SC_DIR/ui-latest.xml" "${1:-}" 2>/dev/null
}

# row_rect_of <needle> : same, single line, or empty if not found.
row_rect_of() { row_bounds "$1" | head -1; }

# tap_in_rect <needle> <y1> <y2> : tap the instance of <needle> whose center
# falls inside the band [y1,y2]. This is how a repeated per-row control (an
# "Edit medication" button on every row) is attributed to the correct row.
tap_in_rect() {
  local needle="$1" y1="$2" y2="$3"
  dump
  local hit
  hit=$(python3 "$HERE/lib/row_bounds.py" "$SC_DIR/ui-latest.xml" "$needle" "$y1" "$y2" 2>/dev/null)
  if [ -z "$hit" ]; then echo "[$SC_NAME] WARN tap_in_rect: '$needle' inside y=$y1-$y2 not found"; return 1; fi
  S shell input tap $hit >/dev/null 2>&1; sleep 1.5
  echo "[$SC_NAME] tapped '$needle' in row y=$y1-$y2 @ $hit"; return 0
}

# is_rut : 0 if the current focused window is a system UI dialog / dialog-ish
# window we should not fight, else 1.
is_rut() {
  local f
  f=$(S shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | tr -d '\r')
  case "$f" in
    *Launcher*|*launcher*) return 1 ;;
  esac
  return 0
}

# final_ui : copy the newest per-step dump to ui.xml so the contract's "final
# dump" file is always the state closest to the outcome, not the oldest.
final_ui() {
  local last
  last=$(ls "$SC_DIR"/ui-*.xml 2>/dev/null | sed 's/.*ui-//;s/\.xml//' | sort -n | tail -1)
  [ -n "$last" ] && cp -f "$SC_DIR/ui-${last}.xml" "$SC_DIR/ui.xml"
}


# foreground : guarantee com.hefner.pillo is the focused window. Scenarios must
# never drive the launcher by accident, so this re-foregrounds before nav/steps.
foreground() {
  local f
  f=$(S shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | tr -d "\r")
  case "$f" in
    *$PKG*) return 0 ;;
  esac
  S shell am start -W -n "$PKG/$ACT" >/dev/null 2>&1
  sleep 2.5
  f=$(S shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | tr -d "\r")
  case "$f" in
    *$PKG*) return 0 ;;
  esac
  # last resort: relaunch by monkey, then re-check
  S shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
  sleep 3
  return 1
}

# fatal_app : count FATAL EXCEPTION lines attributable to com.hefner.pillo only.
# uiautomator's own "UiAutomationService ... already registered" crashes live in
# the shell uid and are NOT app crashes, so counting them would be dishonest.
fatal_app() {
  local n
  n=$(S logcat -d 2>/dev/null | grep "FATAL EXCEPTION" -A3 2>/dev/null |
        grep -c "$PKG" 2>/dev/null)
  echo "${n:-0}" | tr -d '\r\n'
}

capture_logcat() { S logcat -d > "$SC_DIR/logcat.txt" 2>&1; }
logcat_mark()    { S logcat -c >/dev/null 2>&1; }

# result <PASS|PARTIAL|FAIL> <notes...>
result() {
  local outcome="$1"; shift
  final_ui
  python3 "$HERE/lib/write_result.py" "$SC_DIR" "$SC_NAME" "$outcome" "$*"
}
