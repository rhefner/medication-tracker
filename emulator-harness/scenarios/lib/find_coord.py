#!/usr/bin/env python3
"""Print the tap coordinates of the first node matching `needle`.

Two modes:
  --contains (default) : match if needle is a substring of text/content-desc
  --exact              : match when text equals needle exactly

Optional filters:
  --below N   only nodes whose top y >= N
  --above N   only nodes whose top y <= N

Usage: find_coord.py [--contains|--exact] [--below N] [--above N] <ui.xml> <needle>
Prints "x y" on stdout, exit 0 on hit / 1 on miss.

Why a real script file: `python3 - <args>` mis-binds sys.argv under the
harness's bash, so inline heredoc python silently returns nothing.
"""
import argparse
import re
import sys


def main() -> int:
    ap = argparse.ArgumentParser(add_help=False)
    ap.add_argument("--exact", dest="mode", action="store_const", const="exact")
    ap.add_argument("--contains", dest="mode", action="store_const", const="contains",
                    default="contains")
    ap.add_argument("--below", type=int, default=None)
    ap.add_argument("--above", type=int, default=None)
    ap.add_argument("path")
    ap.add_argument("needle")
    args = ap.parse_args()

    try:
        with open(args.path, errors="ignore") as fh:
            xml = fh.read()
    except OSError:
        return 1

    needle = args.needle
    if args.mode == "contains":
        needle = needle.lower()

    for node in re.finditer(r"<node[^>]*>", xml):
        tag = node.group(0)
        text = re.search(r'text="([^"]*)"', tag)
        desc = re.search(r'content-desc="([^"]*)"', tag)
        text = text.group(1) if text else ""
        desc = desc.group(1) if desc else ""

        if args.mode == "exact":
            hit = text.strip() == needle
        else:
            hay = (text + " " + desc).lower()
            hit = needle in hay
        if not hit:
            continue

        bounds = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
        if not bounds:
            continue
        x1, y1, x2, y2 = map(int, bounds.groups())
        if x2 <= x1 or y2 <= y1:
            continue
        if args.below is not None and y1 < args.below:
            continue
        if args.above is not None and y1 > args.above:
            continue
        print(f"{(x1 + x2) // 2} {(y1 + y2) // 2}")
        return 0
    return 1


if __name__ == "__main__":
    sys.exit(main())
