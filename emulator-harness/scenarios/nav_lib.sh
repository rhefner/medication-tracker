#!/usr/bin/env bash
# Navigation + discovery helpers shared by Pillo scenario scripts.
# Sourced AFTER harness_lib.sh. Compose's app bar repeats the words "Today" /
# "Meds" that the bottom nav also prints, so a naive text match can hit the
# header. Everything here scopes to the real nav item or verifies arrival.
#
# Known geometry (1080x2400, 420dpi, 5-item Material nav bar): items sit at
# y≈2300 with centers x ≈ 122/331/539/747/957. Used only as a fallback when the
# dump does not expose a content-desc node below y=2100.

# nav_bottom <label> : tap the bottom-nav item for label.
nav_bottom() {
  local l="$1" b
  foreground 2>/dev/null || true
  dump
  b=$(python3 "$HERE/lib/find_coord.py" --below 2100 "$SC_DIR/ui-latest.xml" "$l" 2>/dev/null)
  if [ -z "$b" ]; then
    case "$l" in
      Today)    b="122 2300" ;; Calendar) b="331 2300" ;; Meds) b="539 2300" ;;
      History)  b="747 2300" ;; Settings) b="957 2300" ;;
      *) echo "[$SC_NAME] WARN nav_bottom: '$l' unknown"; return 1 ;;
    esac
    echo "[$SC_NAME] nav_bottom '$l' via geometry fallback @ $b"
  fi
  S shell input tap $b >/dev/null 2>&1; sleep 2
  echo "[$SC_NAME] navigated to '$l' @ $b"
  return 0
}

# arrived <needle> : is the expected screen on screen right now?
arrived() { present "$1"; }

# nav_today / nav_meds / nav_history / nav_calendar / nav_settings
# each verifies arrival and retries once.
nav_today() {
  local i
  for i in 1 2; do
    nav_bottom Today
    (present "All caught up" || present "Next alarm" || present "Adherence" ||
     present "Take now" || present "No doses scheduled today" ||
     present "Day complete" || present "Nothing scheduled") && return 0
  done
  echo "[$SC_NAME] WARN nav_today: Home markers absent"; return 1
}
nav_meds() {
  local i
  for i in 1 2; do
    nav_bottom Meds
    (present "Medications" || present "Add medication" || present "YOUR MEDS LIVE HERE") && return 0
  done
  echo "[$SC_NAME] WARN nav_meds: Meds markers absent"; return 1
}
nav_history() {
  local i
  for i in 1 2; do
    nav_bottom History
    (present "Filter by status" || present "Add past dose" ||
     present "Nothing logged yet" || present "Filter by medication") && return 0
  done
  echo "[$SC_NAME] WARN nav_history: History markers absent"; return 1
}
nav_calendar() {
  local i
  for i in 1 2; do
    nav_bottom Calendar
    (present "Calendar" && present "Jump to today") && return 0
  done
  echo "[$SC_NAME] WARN nav_calendar: Calendar markers absent"; return 1
}
nav_settings() {
  local i
  for i in 1 2; do
    nav_bottom Settings
    (present "Alarms" || present "Behavior" || present "Data" || present "Theme" ||
     present "Permissions needed" || present "Default snooze") && return 0
  done
  echo "[$SC_NAME] WARN nav_settings: Settings markers absent"; return 1
}

# find_add : coords of whatever add-medication affordance the current empty/
# list state exposes (Home hero CTA, Home row-0 AddRow, or the Meds empty state).
find_add() {
  local a
  for a in "Add your first medication" "Add a medication" "Add medication"; do
    local c
    c=$(tap_x "$a" 2>/dev/null)
    [ -n "$c" ] && { echo "$c"; return 0; }
  done
  nav_meds >/dev/null 2>&1
  tap_x "Add medication" 2>/dev/null
  return 1
}
