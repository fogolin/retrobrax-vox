#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Prints what Vox Bench measured on the unit, from the folder scripts/bench.sh pull brought.

Usage: bench-report.py DIR [--phrases]

One line a recognizer and thread count. "right" is judged on the unit with Vox's own rules
(bench/.../Judge.kt); "wrong" is another command than the one meant; the rest wasn't understood.
wait: from the end of the clip to the text, typical and worst. busy: work done while the driver is
still speaking, as a share of the speech (100 % or more falls behind).
--phrases also prints what each recognizer wrote for each clip.
"""
import glob
import json
import os
import statistics
import sys


def main(argv):
    if not argv or argv[0].startswith("-") or not os.path.isdir(os.path.join(argv[0], "report")):
        print(__doc__.strip(), file=sys.stderr)
        return 2
    reports = []
    for path in sorted(glob.glob(os.path.join(argv[0], "report", "*.json"))):
        with open(path, encoding="utf-8") as f:
            reports.append(json.load(f))
    for r in reports:
        name = f"{r['model']} x{r['threads']}"
        clips = r.get("clips", [])
        if "error" in r or not clips:
            print(f"{name:20} failed: {r.get('error', 'ended while loading (memory?)')}")
            continue
        sets = {}
        for c in clips:
            sets.setdefault(c["set"], []).append(c["verdict"])
        right = "  ".join(f"{s} {v.count('RIGHT')}/{len(v)} ({v.count('WRONG')} wrong)" for s, v in sets.items())
        waits = [c["afterMs"] for c in clips]
        busy = 100 * sum(c["duringMs"] for c in clips) / 1000 / sum(c["seconds"] for c in clips)
        hot = [max(h.values(), default=0) for h in (r["heatBefore"], r.get("heatAfter", {}))]
        print(f"{name:20} wait {statistics.median(waits):5.0f} ms, worst {max(waits):5.0f}  busy {busy:3.0f} %  "
              f"{r.get('peakMb', -1):5} MB of {r['memAvailableMb']} free  load {r['loadMs'] / 1000:4.1f} s  "
              f"{hot[0]:.0f} to {hot[1]:.0f} C  {r['cpuset']}")
        print(f"{'':20} {right}")
        if len(clips) < r["of"]:
            why = "too slow for the rest" if r.get("done") else "ended early (memory?)"
            print(f"{'':20} heard {len(clips)} of {r['of']} clips: {why}")
    if "--phrases" in argv:
        by_clip = {}
        for r in reports:
            for c in r.get("clips", []):
                by_clip.setdefault((c["set"], c["id"], c["want"]), []).append((f"{r['model']} x{r['threads']}", c))
        for (clip_set, _, want), heard in sorted(by_clip.items()):
            print(f"\n{clip_set}: {want}")
            for name, c in heard:
                print(f"  {c['verdict']:7} {name:20} {' | '.join(c['heard']) or '-'}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
