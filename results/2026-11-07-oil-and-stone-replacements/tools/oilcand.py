"""For each oil deposit built on one walk only, print the candidate and verdict lines of its chunk on both walks.

Usage: uv run python -I oilcand.py <armA> <armB>
"""
import re, sys
from pathlib import Path
CAND = re.compile(r"\[oiltrace\] candidate=(-?\d+),(-?\d+)")
VERD = re.compile(r"\[oiltrace\] verdict candidate=(-?\d+),(-?\d+) spawn=(\w+) centre=(-?\d+),(-?\d+),(-?\d+)")
BUILT = re.compile(r"\[oiltrace\] built centre=(-?\d+),(-?\d+),(-?\d+) writes=(\d+)")

def read(arm):
    cands, verdicts, built = {}, {}, {}
    for line in (Path(arm) / "stdout.log").read_text(errors="replace").splitlines():
        if m := CAND.search(line):
            x, z = int(m[1]), int(m[2]); cands.setdefault((x >> 4, z >> 4), []).append((x, z))
        elif m := VERD.search(line):
            x, z = int(m[1]), int(m[2]); verdicts[(x >> 4, z >> 4)] = (m[3], (int(m[4]), int(m[5]), int(m[6])))
        elif m := BUILT.search(line):
            built[(int(m[1]), int(m[2]), int(m[3]))] = int(m[4])
    return cands, verdicts, built

A, B = read(sys.argv[1]), read(sys.argv[2])
spawnA = {k for k, v in A[1].items() if v[0] == "true"}; spawnB = {k for k, v in B[1].items() if v[0] == "true"}
common = set(A[0]) & set(B[0])
sameCand = sum(1 for k in common if A[0][k] == B[0][k])
print(f"chunks with an oil candidate: A {len(A[0])} B {len(B[0])} both {len(common)}, same candidate position {sameCand}")
for chunk in sorted(spawnA ^ spawnB):
    print(f"chunk {chunk}: A cand {A[0].get(chunk)} verdict {A[1].get(chunk)} | B cand {B[0].get(chunk)} verdict {B[1].get(chunk)}")
for centre in sorted(set(A[2]) & set(B[2])):
    if A[2][centre] != B[2][centre]:
        print(f"same centre {centre}: writes A {A[2][centre]} B {B[2][centre]}")
