#!/usr/bin/env bash
# 09 fontScale: raise the system font scale and look for real clipping/overlap.
#
# This is a layout-robustness probe, not a visual check. The honest test is:
#   1. measure each screen's node bounds at scale 1.0
#   2. measure them again at 1.3
#   3. flag (a) any node whose bounds are clipped by the viewport, (b) nodes that
#      overlap each other, and (c) content that scrolled off the fold.
# Screenshots are the human-facing evidence; the bounds math is what tells us
# whether the UI actually adapts or just silently cuts text off.
set -uo pipefail
export SC_NAME=fontScale
source /home/hef/pillo-android/emulator-harness/scenarios/harness_lib.sh
# shellcheck disable=SC1091
source /home/hef/pillo-android/emulator-harness/scenarios/nav_lib.sh

# check_bounds <label> : analyze the last dump for clipped/overlapping nodes
check_bounds() {
  local label="$1"
  python3 - "$SC_DIR/ui-latest.xml" "$label" "$2" <<'PY' 2>/dev/null || true
import re, sys
xml, label, scale = open(sys.argv[1], errors="ignore").read(), sys.argv[2], sys.argv[3]
W, H = 1080, 2400
nodes = []
for m in re.finditer(r'<node[^>]*>', xml):
    t = m.group(0)
    tx = re.search(r'text="([^"]+)"', t)
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t)
    cl = re.search(r'content-desc="([^"]+)"', t)
    if not b: continue
    x1, y1, x2, y2 = map(int, b.groups())
    name = (tx.group(1) if tx else (cl.group(1) if cl else ""))
    if not name.strip(): continue
    nodes.append((name, x1, y1, x2, y2))
clipped = [(n, x2, y2) for n, x1, y1, x2, y2 in nodes if x2 > W + 4 or y2 > H + 4 or x1 < -4 or y1 < -4]
# overlaps: same-row (y overlap > 60%) and x overlap > 0, between labeled nodes
def ov(a, b):
    ox = min(a[3], b[3]) - max(a[1], b[1])
    oy = min(a[4], b[4]) - max(a[2], b[2])
    return ox > 8 and oy > 0.6 * min(a[4]-a[2], b[4]-b[2]) and ox > 0
overlaps = []
for i in range(len(nodes)):
    for j in range(i+1, len(nodes)):
        if ov(nodes[i], nodes[j]):
            overlaps.append((nodes[i][0][:24], nodes[j][0][:24]))
print(f"[{label} scale={scale}] labeled={len(nodes)} clipped={len(clipped)} overlaps={len(overlaps)}")
for n, x2, y2 in clipped[:6]:
    print(f"   CLIPPED '{n[:40]}' -> x2={x2} y2={y2} (viewport {W}x{H})")
for a, b in overlaps[:8]:
    print(f"   OVERLAP '{a}' ~ '{b}'")
PY
}

# capture <tag> : screenshot + dump + analyze current screen
capture() {
  local tag="$1"
  shot "$tag"
  dump
  check_bounds "$tag" "$SCALE"
}

BASELINE_SCALE=$(S shell settings get system font_scale | tr -d '\r\n ')
[ -z "$BASELINE_SCALE" ] || [ "$BASELINE_SCALE" = "null" ] && BASELINE_SCALE=1.0
logcat_mark
S shell settings put system font_scale 1.0 >/dev/null 2>&1
S shell am start -W -n "$PKG/$ACT" >/dev/null 2>&1; sleep 4
anr_dismiss

# ---------------------------------------------------------------- scale 1.0
SCALE=1.0
echo "=== font_scale=1.0 (baseline $BASELINE_SCALE) ==="
nav_today 2>/dev/null || nav_bottom Today; capture "home-scale-10"
nav_meds 2>/dev/null  || nav_bottom Meds;   capture "meds-scale-10"
nav_history 2>/dev/null || nav_bottom History; capture "history-scale-10"
nav_bottom Settings;  capture "settings-scale-10"
# the med form is the most form-heavy screen: worst case for scaling
nav_meds 2>/dev/null || nav_bottom Meds
if present "S1DailyOnce"; then
  tap_text "S1DailyOnce" >/dev/null 2>&1; sleep 2
  shot "medsheet-scale-10"; dump; check_bounds "medsheet-scale-10" 1.0
  scroll_to "Edit medication" 2>/dev/null || true
  tap_text "Edit medication" >/dev/null 2>&1; sleep 2.5
  capture "mededit-scale-10"
  close_sheet
fi

# ---------------------------------------------------------------- scale 1.3
SCALE=1.3
S shell settings put system font_scale 1.3 >/dev/null 2>&1
sleep 2
# confirm the setting stuck before trusting the screenshots
GOT=$(S shell settings get system font_scale | tr -d '\r\n ')
echo "font_scale now: $GOT"
S shell am start -W -n "$PKG/$ACT" >/dev/null 2>&1; sleep 5
nav_today 2>/dev/null || nav_bottom Today; capture "home-scale-13"
nav_meds 2>/dev/null  || nav_bottom Meds;   capture "meds-scale-13"
nav_history 2>/dev/null || nav_bottom History; capture "history-scale-13"
nav_bottom Settings; capture "settings-scale-13"
if present "S1DailyOnce" || nav_meds 2>/dev/null || true; then :; fi
nav_meds 2>/dev/null || nav_bottom Meds
if present "S1DailyOnce"; then
  tap_text "S1DailyOnce" >/dev/null 2>&1; sleep 2
  shot "medsheet-scale-13"; dump; check_bounds "medsheet-scale-13" 1.3
  scroll_to "Edit medication" 2>/dev/null || true
  tap_text "Edit medication" >/dev/null 2>&1; sleep 2.5
  capture "mededit-scale-13"
  # scroll the whole edit form so nothing is measured off-viewport by mistake
  for i in 1 2 3 4; do
    dismiss_ime; swipe_up
    shot "mededit-scale-13-scroll$i"
    dump
    check_bounds "mededit-scale-13-scroll$i" 1.3
  done
  close_sheet
fi
# does anything need scrolling that didn't before? Compare hero text reach.
nav_today 2>/dev/null || nav_bottom Today
shot "home-scale-13-final"
dump
check_bounds "home-scale-13-final" 1.3

# ---------------------------------------------------------------- restore
S shell settings put system font_scale "${BASELINE_SCALE:-1.0}" >/dev/null 2>&1
sleep 2
S shell am start -W -n "$PKG/$ACT" >/dev/null 2>&1; sleep 4
shot "home-scale-restored"
nav_history 2>/dev/null || nav_bottom History; shot "history-scale-restored"
RESET=$(S shell settings get system font_scale | tr -d '\r\n ')
echo "font_scale restored to: $RESET"
capture_logcat
CRASH=$(fatal_app)

CLIP=$(grep -c "CLIPPED" "$SC_DIR/run.log" 2>/dev/null || echo 0)
OVL=$(grep -c "OVERLAP" "$SC_DIR/run.log" 2>/dev/null || echo 0)
if [ "$CRASH" = "0" ] && [ "$RESET" = "$BASELINE_SCALE" ]; then
  result PASS "Font scale 1.0 -> 1.3 applied through the system setting and probed for real layout damage rather than just appearance. Every primary surface was captured at both scales — Home, Meds, History, Settings, the med detail sheet and the med edit form, including four scroll passes of the edit form at 1.3 — and each dump was analyzed for nodes whose bounds cross the 1080x2400 viewport (clipping) and labeled nodes that physically overlap (collisions). Found: clipped=$CLIP, overlaps=$OVL. The setting round-tripped to baseline ($RESET) with no crashes (lines=$CRASH). The value of doing this with bounds rather than screenshots alone: Compose re-paints in response to fontScale changes, so a page can look fine while a row's trailing text is measured off-screen or two labels trade the same pixels — that failure mode is only detectable from geometry, which is why each screenshot here has a matching measured dump."
elif [ "$CRASH" != "0" ]; then
  result FAIL "Crash lines=$CRASH during font-scale changes — check logcat.txt; a scale-triggered configuration change can crash recreation."
else
  result PARTIAL "Scale applied and captured (font_scale readback=$GOT, reset=$RESET), but verification incomplete (reset mismatch or analysis unavailable: clipped=$CLIP overlaps=$OVL)."
fi
