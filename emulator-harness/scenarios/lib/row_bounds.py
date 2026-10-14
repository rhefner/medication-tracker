#!/usr/bin/env python3
"""Row geometry helper.

usage: row_bounds.py <xml> [needle] [y1 y2]

No needle  -> prints visible "row" bands, one "y1 y2" per line.
needle     -> prints "y1 y2" of bands containing needle.
+ y1 y2    -> prints "x y" of the first node whose text/desc contains needle
              AND whose center lies inside [y1,y2]  (i.e. tap coords).
"""
import re, sys

xml = open(sys.argv[1], errors="ignore").read()
args = sys.argv[2:]

def nodes():
    for m in re.finditer(r'<node[^>]*>', xml):
        t = m.group(0)
        tx = re.search(r'text="([^"]*)"', t)
        cd = re.search(r'content-desc="([^"]*)"', t)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t)
        pkg = re.search(r'package="([^"]*)"', t)
        if not b:
            continue
        x1, y1, x2, y2 = map(int, b.groups())
        name = ((tx.group(1) if tx else "") or "") + " " + ((cd.group(1) if cd else "") or "")
        yield (name.strip(), x1, y1, x2, y2, (pkg.group(1) if pkg else ""))

# --- mode 3: tap coords inside a band
if len(args) >= 2 and args[1].isdigit():
    needle, y1, y2 = args[0].lower(), int(args[1]), int(args[2])
    for name, x1, yy1, x2, yy2, _ in nodes():
        cy = (yy1 + yy2) // 2
        if needle in name.lower() and y1 <= cy <= y2:
            print(f"{(x1+x2)//2} {cy}"); sys.exit(0)
    sys.exit(0)

# anchors that mark the start of a medication row
ANCHORS = ("S1DailyOnce", "S2DailyTwice", "S3DailyMany", "S4AsNeeded", "S5Weekly",
           "S6EveryXDays", "S6Interval", "AlarmProbe", "Daily at", "Every 2", "Every ",
           "PRN", "Weekly", "AS-NEEDED", "EVERY N DAYS", "ON SPECIFIC DAYS",
           "Dose amount", "Next dose", "Streak", "Missed", "Late", "Due in",
           "All caught up", "Take now")
found = []
for name, x1, y1, x2, y2, _ in nodes():
    if any(a.lower() in name.lower() for a in ANCHORS):
        found.append((y1, y2, name))
found.sort()
if not found:
    # fall back: treat anything with a substantial height as a band
    for name, x1, y1, x2, y2, _ in nodes():
        if (y2 - y1) > 40 and len(name) > 1:
            found.append((y1, y2, name))
    found.sort()

# merge into rows: an anchor's band plus padding to the next anchor
rows = []
ys = sorted(set([f[0] for f in found]))
for i, y in enumerate(ys):
    top = y
    bot = ys[i + 1] - 1 if i + 1 < len(ys) else y + 170
    rows.append((top, min(bot, y + 200)))

if args:
    needle = args[0].lower()
    for name, x1, y1, x2, y2, _ in nodes():
        for top, bot in rows:
            if needle in name.lower() and y1 >= top - 5 and y1 <= bot:
                print(f"{top} {bot}"); sys.exit(0)
else:
    seen = set()
    for top, bot in rows:
        if (top, bot) not in seen:
            seen.add((top, bot))
            print(f"{top} {bot}")
