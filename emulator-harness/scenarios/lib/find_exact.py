#!/usr/bin/env python3
"""Exact-match locator: coords of the first node whose text EQUALS the needle.

Needed when a short word also occurs inside longer strings on screen (e.g. the
permission dialog's bare "Allow" while the app card behind it reads "Allow
notifications").

Usage: find_exact.py <ui.xml> <exact-text>  -> prints "x y" or nothing.
"""
import re
import sys


def main() -> int:
    if len(sys.argv) < 3:
        return 1
    try:
        with open(sys.argv[1], errors="ignore") as fh:
            xml = fh.read()
    except OSError:
        return 1
    needle = sys.argv[2].strip()
    for node in re.finditer(r"<node[^>]*>", xml):
        tag = node.group(0)
        text = re.search(r'text="([^"]*)"', tag)
        if text and text.group(1).strip() == needle:
            bounds = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
            if bounds:
                x1, y1, x2, y2 = map(int, bounds.groups())
                if (x2 - x1) > 0 and (y2 - y1) > 0:
                    print(f"{(x1 + x2) // 2} {(y1 + y2) // 2}")
                    return 0
    return 1


if __name__ == "__main__":
    sys.exit(main())
