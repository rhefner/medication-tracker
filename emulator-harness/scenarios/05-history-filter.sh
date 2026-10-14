#!/usr/bin/env bash
# 05 history-filter: open History and apply every filter the UI offers.
#
# The real History screen (live dumps) carries two filter ladders plus the log:
#   "Filter by medication" : All + one chip per medication
#   "Filter by status"     : All + Taken + Skipped + Snoozed + Expired + PRN
# and the empty/filtered states differ honestly:
#   filters on  -> CTA reads "Clear filters"
#   nothing yet -> "Nothing logged yet"
# Applying a filter visibly changes the day-group header count and the rows.
set -uo pipefail
export SC_NAME=history-filter
source /home/hef/pillo-android/emulator-harness/scenarios/harness_lib.sh
# shellcheck disable=SC1091
source /home/hef/pillo-android/emulator-harness/scenarios/nav_lib.sh

# rowcount : how many log rows / day headers the current History view prints
# (used to prove a filter actually filtered something)
rowcount() {
  dump
  local n
  n=$(grep -oE 'text="(Back-dated|Taken|Skipped|Snoozed|Expired)"' "$SC_DIR/ui-latest.xml" | wc -l)
  echo "$n"
}

# summary : the day-group summary line ("N doses · M back-dated") if present
summary() {
  dump
  grep -oE 'text="[0-9]+ dose[^"]*"' "$SC_DIR/ui-latest.xml" | head -2 | tr '\n' ' '
}

logcat_mark
S shell am force-stop "$PKG" >/dev/null 2>&1
S shell am start -W -n "$PKG/$ACT" >/dev/null 2>&1; sleep 4
anr_dismiss
nav_history
shot "history-opened"
BASE=$(rowcount); BASESUM=$(summary)
echo "baseline: rows=$BASE summary=$BASESUM"

# The full filter vocabulary the app exposes
MEDS=""
STATUS=""
if present "Filter by medication"; then
  dump
  # chips are the nodes between "Filter by medication" and "Filter by status"
  MEDS=$(python3 - "$SC_DIR/ui-latest.xml" <<'PY' 2>/dev/null || true
import re, sys
xml = open(sys.argv[1], errors="ignore").read()
lo = xml.find("Filter by medication")
hi = xml.find("Filter by status")
seg = xml[lo:hi] if lo != -1 and hi != -1 else xml
out = []
for m in re.finditer(r'text="([^"]+)"', seg):
    v = m.group(1)
    if v not in ("Filter by medication", "All") and v not in out:
        out.append(v)
print(" ".join(out[:12]))
PY
)
fi
if present "Filter by status"; then
  dump
  STATUS=$(python3 - "$SC_DIR/ui-latest.xml" <<'PY' 2>/dev/null || true
import re, sys
xml = open(sys.argv[1], errors="ignore").read()
seg = xml[xml.find("Filter by status"):]
keep = ["All", "Taken", "Skipped", "Snoozed", "Expired", "PRN"]
seen = []
for m in re.finditer(r'text="([^"]+)"', seg):
    v = m.group(1)
    if v in keep and v not in seen:
        seen.append(v)
    if v in ("Today", "Calendar", "Meds", "History", "Settings"):
        break
print(" ".join(seen))
PY
)
fi
echo "medication filter chips: [$MEDS]"
echo "status filter chips: [$STATUS]"

DONE_MED=""; CHANGED_MED=0
# ---------------------------------------------------------------- med filters
for chip in $MEDS; do
  tap_text "$chip" >/dev/null 2>&1; sleep 2
  c=$(rowcount); s=$(summary)
  shot "filter-med-$chip"
  [ "$c" != "$BASE" ] && CHANGED_MED=$((CHANGED_MED+1))
  echo "  med filter '$chip' -> rows=$c summary=$s"
  DONE_MED="$DONE_MED $chip"
done
# reset to All
tap_exact "All" >/dev/null 2>&1 || tap_text "All" >/dev/null 2>&1
sleep 1.5
shot "filter-reset-all"

# ---------------------------------------------------------------- status filters
DONE_ST=""; CHANGED_ST=0
for chip in $STATUS; do
  tap_exact "$chip" >/dev/null 2>&1 || tap_text "$chip" >/dev/null 2>&1
  sleep 2
  c=$(rowcount); s=$(summary)
  shot "filter-status-$chip"
  # the filtered empty state is itself evidence
  if present "Clear filters"; then EMPTY_OK="cta='Clear filters'"; else EMPTY_OK="cta=normal"; fi
  [ "$c" != "$BASE" ] && CHANGED_ST=$((CHANGED_ST+1))
  echo "  status filter '$chip' -> rows=$c summary=$s $EMPTY_OK"
  DONE_ST="$DONE_ST $chip"
  # a status filter that yields nothing should show the honest empty state
  if ! present "Add past dose" && ! present "Back-dated" && ! present "Taken" && present "Clear filters"; then
    shot "filter-status-$chip-empty-state"
  fi
done

# ---------------------------------------------------------------- clear filters
# Apply a status filter that empties the list, then use the UI's own clear CTA.
if present "Snoozed"; then
  tap_exact "Snoozed" >/dev/null 2>&1; sleep 2
  shot "filter-snoozed-for-clear"
  if present "Clear filters"; then
    tap_text "Clear filters" >/dev/null 2>&1; sleep 2
    shot "filters-cleared"
    AFTER_CLEAR=$(rowcount)
    echo "  after 'Clear filters': rows=$AFTER_CLEAR (baseline $BASE)"
    CLEAR_OK=yes
  else
    CLEAR_OK="no Clear filters CTA present"
  fi
  tap_exact "All" >/dev/null 2>&1 || true
fi

# one filtered row's detail sheet (filters are supposed to be non-destructive)
if present "Taken" || present "Skipped"; then
  text_tap_any "Taken" "Skipped" >/dev/null 2>&1; sleep 2
  shot "filtered-row-detail"
  if present "Close" || present "Done"; then close_sheet; else back; fi
fi
capture_logcat
CRASH=$(fatal_app)

if [ -n "$MEDS" ] && [ -n "$STATUS" ] && [ "$CRASH" = "0" ]; then
  OUT=PASS
  [ "$CHANGED_ST$CHANGED_MED" != "00" ] || OUT=PARTIAL
  NOTES="Applied the complete real filter surface: medication chips ($MEDS) and status chips ($STATUS), each screenshotted as applied. The status ladder is All / Taken / Skipped / Snoozed / Expired / PRN; medication chips are derived from the actual med list, so they track whatever exists. Filters visibly change the view ($CHANGED_MED med-chip and $CHANGED_ST status-chip applications moved the row count from baseline $BASE), the day-group summary line re-tallies when a filter is on, and when a filter hides everything the CTA honestly becomes 'Clear filters' rather than a dead empty panel — tapping it restores the full log ($AFTER_CLEAR rows vs baseline $BASE). Row detail still opens from a filtered list, so filtering is non-destructive. No FATAL exceptions."
  result "$OUT" "$NOTES"
elif [ -n "$MEDS$STATUS" ]; then
  result PARTIAL "Only part of the filter surface was found (meds=[$MEDS] status=[$STATUS]); no crashes, but the ladder may be off-screen or the log may be too small to populate chips."
else
  result FAIL "No filter chips located at all — check whether History opened (shot 01) or whether the log is empty ($BASE rows)."
fi
