"""Paired oil comparison of two arms that share deposit positions (gtnhdet.oilpin on in both).

Usage: uv run python -I oilpaired.py <radius> <armRootA> <armRootB>

Per seed: deposits (trace), sphere writes (trace) and saved oil blocks inside the window, for both roots.
Per deposit: sphere writes in A and B, matched by centre.
"""
import importlib.util, re, statistics as st, sys
from collections import Counter
from pathlib import Path
REPO = Path(__file__).resolve().parents[3] / "scripts"
def load(name, file):
    spec = importlib.util.spec_from_file_location(name, REPO / file)
    m = importlib.util.module_from_spec(spec)
    try: spec.loader.exec_module(m)
    except SystemExit: pass
    return m
drb = load("drb", "diff-region-blocks.py"); ird = load("ird", "inventory-region-diff.py")
BUILD = re.compile(r"\[oiltrace\] build centre=(-?\d+),(-?\d+),(-?\d+) radius=(\d+) ground=(-?\d+)")
BUILT = re.compile(r"\[oiltrace\] built centre=(-?\d+),(-?\d+),(-?\d+) writes=(\d+)")

def deposits(arm):
    text = (arm / "stdout.log").read_text(errors="replace")
    radius = {m.group(1, 2, 3): int(m[4]) for m in BUILD.finditer(text)}
    return {m.group(1, 2, 3): (radius[m.group(1, 2, 3)], int(m[4])) for m in BUILT.finditer(text)}

def oilBlocks(arm, r):
    names = ird.registry(arm / "World")
    count = Counter()
    for secs in drb.world_chunks(arm / "World", (-r, r, -r, r)).values():
        for ids, _ in secs.values():
            count.update(ids)
    return sum(n for i, n in count.items() if "blockOil" in names.get(i, ""))

r = int(sys.argv[1]); rootA, rootB = Path(sys.argv[2]), Path(sys.argv[3])
seedA, seedB, perDeposit = [], [], []
print("seed depA depB oilA oilB")
for armA in sorted(rootA.glob("*-rows")):
    armB = rootB / armA.name
    if not (armB / "World").exists() or not (armA / "World").exists():
        continue
    da, db = deposits(armA), deposits(armB)
    oa, ob = oilBlocks(armA, r), oilBlocks(armB, r)
    seedA.append(oa); seedB.append(ob)
    for centre in set(da) & set(db):
        perDeposit.append((da[centre][0], da[centre][1], db[centre][1]))
    print(armA.name, len(da), len(db), oa, ob)
d = [b - a for a, b in zip(seedA, seedB)]
print(f"\nseeds {len(d)}  oil blocks A {sum(seedA)} B {sum(seedB)} ratio {sum(seedB)/max(1,sum(seedA)):.3f}")
if len(d) > 1:
    print(f"paired per-seed diff mean {st.mean(d):.0f} sd {st.stdev(d):.0f} t {st.mean(d)/(st.stdev(d)/len(d)**0.5):.2f}")
wa = sum(a for _, a, _ in perDeposit); wb = sum(b for _, _, b in perDeposit)
print(f"deposits matched by centre {len(perDeposit)}  sphere writes A {wa} B {wb} ratio {wb/max(1,wa):.3f}")
byRadius = {}
for radius, a, b in perDeposit:
    byRadius.setdefault(radius, []).append(b / a if a else float('nan'))
for radius in sorted(byRadius):
    v = [x for x in byRadius[radius] if x == x]
    print(f"  radius {radius}: n {len(v)} median B/A {st.median(v):.3f}" if v else f"  radius {radius}: n 0")
