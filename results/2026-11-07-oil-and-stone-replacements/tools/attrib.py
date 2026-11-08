"""Diff two probe worlds block by block and group the differences by kind and by 3D connected cluster.

Usage: uv run python -I attrib.py <worldA> <worldB> [radius]

With a radius, only chunks within that many chunks of (0, 0) are compared: the probe walks that window.

Kinds: oil (BuildCraft oil), stone (GT granite/stone blobs), deepslate (any Et Futurum deepslate/tuff block),
ore (GT/vanilla ore), other. A position is put in the first kind that either side's block matches.
"""
import importlib.util
import sys
from collections import Counter, defaultdict
from pathlib import Path

REPO = Path(__file__).resolve().parents[3] / "scripts"


def loadModule(name, file):
    spec = importlib.util.spec_from_file_location(name, REPO / file)
    module = importlib.util.module_from_spec(spec)
    try:
        spec.loader.exec_module(module)
    except SystemExit:
        pass
    return module


DRB = loadModule("drb", "diff-region-blocks.py")
IRD = loadModule("ird", "inventory-region-diff.py")


def kindOf(names):
    if any("blockOil" in n for n in names):
        return "oil"
    if any(n.startswith(("gregtech:gt.blockgranites", "gregtech:gt.blockstones")) for n in names):
        return "stone"
    if any(n.startswith(("gregtech:gt.blockores", "bartworks:gt.bwMetaGenerated")) or n.endswith("_ore") for n in names):
        return "ore"
    if any(n.startswith("etfuturum:") and ("deepslate" in n or "tuff" in n) for n in names):
        return "deepslate"
    return "other"


def main():
    worldA, worldB = sys.argv[1], sys.argv[2]
    names = IRD.registry(worldA)
    names.update({k: v for k, v in IRD.registry(worldB).items() if k not in names})
    chunksA = DRB.world_chunks(worldA, None)
    chunksB = DRB.world_chunks(worldB, None)
    common = sorted(set(chunksA) & set(chunksB))
    if len(sys.argv) > 3:
        radius = int(sys.argv[3])
        common = [c for c in common if abs(c[0]) <= radius and abs(c[1]) <= radius]
    print(f"chunks A={len(chunksA)} B={len(chunksB)} common={len(common)}")
    diffs = {}
    for cx, cz in common:
        sa, sb = chunksA[(cx, cz)], chunksB[(cx, cz)]
        for ySection in set(sa) | set(sb):
            ia, ma = sa.get(ySection, (DRB.ZERO_SECTION, DRB.ZERO_SECTION))
            ib, mb = sb.get(ySection, (DRB.ZERO_SECTION, DRB.ZERO_SECTION))
            if ia == ib and ma == mb:
                continue
            for i in range(4096):
                if ia[i] != ib[i] or ma[i] != mb[i]:
                    pos = (cx * 16 + (i & 15), ySection * 16 + (i >> 8), cz * 16 + ((i >> 4) & 15))
                    na = names.get(ia[i], str(ia[i]))
                    nb = names.get(ib[i], str(ib[i]))
                    diffs[pos] = (f"{na}:{ma[i]}", f"{nb}:{mb[i]}", kindOf((na, nb)))
    byKind = Counter(k for _, _, k in diffs.values())
    print(f"differing blocks {len(diffs)}: " + ", ".join(f"{k}={n}" for k, n in byKind.most_common()))
    for kind in ("oil", "stone", "deepslate", "ore", "other"):
        positions = {p for p, d in diffs.items() if d[2] == kind}
        if not positions:
            continue
        print(f"\n== {kind}: {len(positions)} blocks")
        folded = Counter()
        for p in positions:
            a, b = sorted((diffs[p][0].rsplit(":", 1)[0], diffs[p][1].rsplit(":", 1)[0]))
            folded[f"{a} <-> {b}"] += 1
        print("  all pairs, both directions: " + "; ".join(f"{k} {n}" for k, n in folded.most_common(40)))
        for cluster in sorted(clusterPositions(positions), key=len, reverse=True)[:12]:
            pairs = Counter((diffs[p][0], diffs[p][1]) for p in cluster)
            xs = [p[0] for p in cluster]; ys = [p[1] for p in cluster]; zs = [p[2] for p in cluster]
            print(f"  cluster {len(cluster)} blocks x {min(xs)}..{max(xs)} y {min(ys)}..{max(ys)} "
                  f"z {min(zs)}..{max(zs)} chunks x {min(xs)>>4}..{max(xs)>>4} z {min(zs)>>4}..{max(zs)>>4}")
            for (a, b), n in pairs.most_common(4):
                print(f"      {n:6d}  {a} -> {b}")


def clusterPositions(positions):
    # 26-neighbour flood fill, with a gap of up to 2 blocks so a blob split by ore counts as one cluster
    remaining = set(positions)
    clusters = []
    while remaining:
        seed = remaining.pop()
        cluster = [seed]
        stack = [seed]
        while stack:
            x, y, z = stack.pop()
            for dx in range(-2, 3):
                for dy in range(-2, 3):
                    for dz in range(-2, 3):
                        n = (x + dx, y + dy, z + dz)
                        if n in remaining:
                            remaining.remove(n)
                            cluster.append(n)
                            stack.append(n)
        clusters.append(cluster)
    return clusters


main()
