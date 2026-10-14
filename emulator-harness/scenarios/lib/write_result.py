#!/usr/bin/env python3
"""Write result.json for one Pillo scenario.

Usage: write_result.py <scenario-dir> <scenario> <OUTCOME> <notes>
Schema: {scenario, steps: [{action, shot}], outcome, notes}
"""
import json
import os
import sys


def main() -> int:
    if len(sys.argv) < 5:
        return 1
    d, name, outcome, notes = sys.argv[1:5]
    steps = []
    path = os.path.join(d, ".steps.jsonl")
    if os.path.exists(path):
        with open(path) as fh:
            for line in fh:
                line = line.strip()
                if line:
                    steps.append(json.loads(line))
    out = os.path.join(d, "result.json")
    with open(out, "w") as fh:
        json.dump({"scenario": name, "steps": steps,
                   "outcome": outcome, "notes": notes}, fh, indent=2)
    print(f"wrote {out} -> {outcome} ({len(steps)} steps)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
