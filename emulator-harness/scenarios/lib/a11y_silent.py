#!/usr/bin/env python3
"""A11y silent-interactable auditor for the Pillo adb harness.

A clickable node is 'silent' when neither it nor any descendant carries a
text/content-desc -- TalkBack merges descendant semantics into the focusable
ancestor, so bare-node empty checks (the ux44-era '27 empty' critic count) are
false positives. Usage: a11y_silent.py <ui.xml>  -> prints SILENT lines; exit 0.
"""
import sys
import xml.etree.ElementTree as ET


def named(node) -> bool:
    for d in node.iter("node"):
        if (d.get("text") or "").strip() or (d.get("content-desc") or "").strip():
            return True
    return False


def main() -> int:
    if len(sys.argv) < 2:
        return 1
    root = ET.parse(sys.argv[1]).getroot()
    for x in root.iter("node"):
        if x.get("clickable") != "true":
            continue
        if (x.get("text") or "").strip() or (x.get("content-desc") or "").strip():
            continue
        if not named(x):
            print("SILENT:", x.get("class", "").split(".")[-1], x.get("bounds", ""))
    return 0


if __name__ == "__main__":
    sys.exit(main())
