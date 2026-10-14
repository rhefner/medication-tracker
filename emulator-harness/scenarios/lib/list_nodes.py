#!/usr/bin/env python3
"""All nodes whose text/content-desc contains <needle>: "x y" per line."""
import re, sys
xml = open(sys.argv[1], errors="ignore").read()
needle = sys.argv[2].lower()
for m in re.finditer(r'<node[^>]*>', xml):
    t = m.group(0)
    tx = re.search(r'text="([^"]*)"', t)
    cd = re.search(r'content-desc="([^"]*)"', t)
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t)
    if not b:
        continue
    name = ((tx.group(1) if tx else "") or "") + " " + ((cd.group(1) if cd else "") or "")
    if needle in name.lower():
        x1, y1, x2, y2 = map(int, b.groups())
        print(f"{(x1+x2)//2} {(y1+y2)//2}")
