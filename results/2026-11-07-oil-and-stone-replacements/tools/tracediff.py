"""Compare the trace lines of two probe arms.

Usage: uv run python tracediff.py <armA> <armB> [tag ...]

Reads <arm>/stdout.log, keeps lines with the given tags (default oiltrace, stonetrace), strips the timestamp
and prints the lines that only one arm has, after a sort. A line that both arms have with a different count is
printed with both counts.
"""
import re
import sys
from collections import Counter
from pathlib import Path

LINE = re.compile(r"\[(oiltrace|stonetrace|gtqueue|redotrace|probe\]\[deferred)\] (.*)$")


def readTrace(arm, tags):
    lines = Counter()
    for raw in (Path(arm) / "stdout.log").read_text(errors="replace").splitlines():
        match = LINE.search(raw)
        if match and match.group(1) in tags:
            lines[f"[{match.group(1)}] {match.group(2)}"] += 1
    return lines


def main():
    armA, armB = sys.argv[1], sys.argv[2]
    tags = set(sys.argv[3:]) or {"oiltrace", "stonetrace"}
    a, b = readTrace(armA, tags), readTrace(armB, tags)
    print(f"A lines {sum(a.values())}  B lines {sum(b.values())}")
    for line in sorted(set(a) | set(b)):
        if a[line] != b[line]:
            print(f"A{a[line]} B{b[line]}  {line}")


main()
