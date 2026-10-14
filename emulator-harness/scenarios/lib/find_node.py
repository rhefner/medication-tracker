#!/usr/bin/env python3
"""Locator helper for the Pillo adb harness: find the tap coordinates of the
first node whose text/content-desc contains a needle (case-insensitive).

Usage: find_node.py <ui.xml> <needle>   -> prints "x y" (bounds center) or nothing.
Invoked as a real script file, never via `python3 - <args>` (bash in this
harness mis-binds argv for that form, which silently breaks locators).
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
    needle = sys.argv[2].lower()
    for node in re.finditer(r"<node[^>]*>", xml):
        tag = node.group(0)
        text = re.search(r'text="([^"]*)"', tag)
        desc = re.search(r'content-desc="([^"]*)"', tag)
        hay = ((text.group(1) if text else "") + " " +
               (desc.group(1) if desc else "")).lower()
        if needle in hay:
            bounds = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
            if bounds:
                x1, y1, x2, y2 = map(int, bounds.groups())
                if (x2 - x1) > 0 and (y2 - y1) > 0:
                    print(f"{(x1 + x2) // 2} {(y1 + y2) // 2}")
                    return 0
    return 1


if __name__ == "__main__":
    sys.exit(main())
