"""Sum the transition pairs of one kind over every cluster of an attrib.py report, folding direction.

Usage: python3 pairsum.py <kind> <report>...
"""
import re, sys
from collections import Counter
kind = sys.argv[1]
for path in sys.argv[2:]:
    total = Counter(); inKind = False
    for line in open(path):
        if line.startswith("== "):
            inKind = line.startswith(f"== {kind}:")
            continue
        m = re.match(r"\s+(\d+)\s+(\S+) -> (\S+)$", line)
        if inKind and m:
            a, b = sorted([re.sub(r":\d+$", "", m[2]), re.sub(r":\d+$", "", m[3])])
            total[f"{a} <-> {b}"] += int(m[1])
    print(path, sum(total.values()), "(top-12 clusters x top-4 pairs only)")
    for k, n in total.most_common(8):
        print(f"   {n:7d}  {k}")
