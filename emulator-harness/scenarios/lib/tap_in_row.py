#!/usr/bin/env python3
"""Find <needle>'s node that shares a row with a content anchor.

Prints "x y" of the chosen node, or "0 0" if nothing row-aligned exists.
A row is a horizontal band: the candidate node must be vertically close to
(inside) an anchor node whose label looks like real content.
"""
import re, sys

xml = open(sys.argv[1], errors="ignore").read()
needle = sys.argv[2].lower()

ANCHOR_HINTS = ("daily at", "every ", "prn", "weekly", "as needed",
                "alarmprobe", "daily", "interval")
ANCHOR_NAMES = re.compile(r"^(S\d\w+|AlarmProbe\w*)$")

def nodes():
    for m in re.finditer(r'<node[^>]*>', xml):
        t = m.group(0)
        tx = re.search(r'text="([^"]*)"', t)
        cd = re.search(r'content-desc="([^"]*)"', t)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t)
        if not b:
            continue
        x1, y1, x2, y2 = map(int, b.groups())
        name = ((tx.group(1) if tx else "") or "") + " " + ((cd.group(1) if cd else "") or "")
        yield name, (x1, y1, x2, y2)

anchors = []
targets = []
for name, (x1, y1, x2, y2) in nodes():
    low = name.lower()
    if ANCHOR_NAMES.match(name.strip()) or any(h in low for h in ANCHOR_HINTS):
        if len(name.strip()) > 1:
            anchors.append((x1, y1, x2, y2))
    if needle in low:
        targets.append((name, x1, y1, x2, y2))

if not anchors or not targets:
    print("0 0"); sys.exit(0)

def band(b):
    return b[1], b[3]

best = None
for name, x1, y1, x2, y2 in targets:
    h = y2 - y1
    # candidate must sit within a row band defined by an anchor's own bounds
    score = None
    for ab in anchors:
        ay1, ay2 = band(ab)
        lo = ay1 - h
        hi = ay2 + h
        if y1 >= lo and y1 <= hi:
            d = abs(y1 - ay1)
            if score is None or d < score:
                score = d
    if score is not None and (best is None or score < best[0]):
        best = (score, (x1 + x2) // 2, (y1 + y2) // 2)

if best:
    print(f"{best[1]} {best[2]}")
else:
    print("0 0")
