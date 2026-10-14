#!/usr/bin/env python3
"""Journal helper for the Pillo adb harness.

Usage: journal.py <scenario-dir> <label> <NN>
  - appends {"action": label, "shot": "NN-step.png"} to .steps.jsonl
  - appends {"shot": "NN-step.png", "ui": "ui-NN.xml"} to ui-index.jsonl
Invoked as a real script file (not `python3 - <args>`, which mis-binds argv
under this harness's bash).
"""
import json
import os
import sys


def main() -> int:
    if len(sys.argv) < 4:
        return 1
    d, label, n = sys.argv[1], sys.argv[2], sys.argv[3]
    shot = f"{n}-step.png"
    with open(os.path.join(d, ".steps.jsonl"), "a") as fh:
        fh.write(json.dumps({"action": label, "shot": shot}) + "\n")
    with open(os.path.join(d, "ui-index.jsonl"), "a") as fh:
        fh.write(json.dumps({"shot": shot, "ui": f"ui-{n}.xml"}) + "\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
