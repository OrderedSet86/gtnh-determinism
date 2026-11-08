"""Compare GT stone seed outcomes between two arms from their [stonetrace] lines.

Usage: uv run python -I stoneseeds.py <armA> <armB>

A seed's outcome is the decision list in log order: live, absent, killed. Prints the seeds whose final state
(exists or not) differs, with the requester chunk of each decision, and a tally of the patterns.
"""
import re, sys
from collections import Counter, defaultdict
from pathlib import Path

LINE = re.compile(r"\[stonetrace\] requester=(-?\d+),(-?\d+) stone=(\S+) seed=(-?\d+),(-?\d+) dim=(\d+) decision=(\w+)")


def readSeeds(arm):
    seeds = defaultdict(list)
    for raw in (Path(arm) / "stdout.log").read_text(errors="replace").splitlines():
        m = LINE.search(raw)
        if m:
            rx, rz, stone, sx, sz, dim, decision = m.groups()
            seeds[(stone, int(sx), int(sz), int(dim))].append((decision, int(rx), int(rz)))
    return seeds


def finalExists(events):
    state = None
    for decision, _, _ in events:
        state = decision == "live" if decision != "killed" else False
    return state


a, b = readSeeds(sys.argv[1]), readSeeds(sys.argv[2])
patterns = Counter()
differ = 0
for key in sorted(set(a) & set(b)):
    ea, eb = finalExists(a[key]), finalExists(b[key])
    if ea == eb:
        continue
    differ += 1
    shapeA = "+".join(d for d, _, _ in a[key]); shapeB = "+".join(d for d, _, _ in b[key])
    patterns[(shapeA, shapeB)] += 1
    if differ <= 25:
        print(f"{key[0]:34s} seed {key[1]},{key[2]}  A: {a[key]}  B: {b[key]}")
print(f"\nseeds in both {len(set(a) & set(b))}, only A {len(set(a) - set(b))}, only B {len(set(b) - set(a))}, final state differs {differ}")
for (sa, sb), n in patterns.most_common():
    print(f"  {n:4d}  A {sa:20s} B {sb}")

seqDiffer = Counter()
for key in sorted(set(a) & set(b)):
    sa = [d for d, _, _ in a[key]]; sb = [d for d, _, _ in b[key]]
    if a[key] != b[key]:
        seqDiffer["+".join(sa) + " | " + "+".join(sb)] += 1
print("\nseeds whose decision events differ (decision, requester), by decision pattern A | B:")
for k, n in seqDiffer.most_common(15):
    print(f"  {n:4d}  {k}")
