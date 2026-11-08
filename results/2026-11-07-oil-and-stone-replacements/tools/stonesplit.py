"""GT stone blocks per arm against the stock arm, paired by seed, with 95% confidence intervals.

Usage: uv run python -I stonesplit.py <radius> <stockRoot> <armRoot>...

Each root has one <seed>-rows directory per seed. Blocks are counted in chunks with |x| and |z| at most the radius. The
ratio of an arm is the sum over seeds of its GT stone blocks over the sum for the stock arm. The interval is a
bootstrap over seeds (10,000 resamples, fixed seed). The per-seed line shows the range of per-seed ratios.
"""
import importlib.util, random, sys
from collections import Counter
from pathlib import Path
def load(name, file):
    spec = importlib.util.spec_from_file_location(name, str(Path(__file__).resolve().parents[3] / "scripts" / file))
    m = importlib.util.module_from_spec(spec)
    try: spec.loader.exec_module(m)
    except SystemExit: pass
    return m
drb = load("drb", "diff-region-blocks.py"); ird = load("ird", "inventory-region-diff.py")
GT_STONE = ("gregtech:gt.blockgranites", "gregtech:gt.blockstones")
def countStone(world, radius):
    names = ird.registry(world)
    count = Counter()
    for secs in drb.world_chunks(world, (-radius, radius, -radius, radius)).values():
        for ids, _ in secs.values():
            count.update(ids)
    return sum(n for i, n in count.items() if names.get(i, "").startswith(GT_STONE))
def countRoot(root, radius):
    return {d.name: countStone(d / "World", radius) for d in sorted(Path(root).glob("*-rows")) if (d / "World").is_dir()}
radius = int(sys.argv[1])
stock = countRoot(sys.argv[2], radius)
rng = random.Random(20261107)
print(f"stock {Path(sys.argv[2]).name}: {len(stock)} seeds, {sum(stock.values())} GT stone blocks")
for root in sys.argv[3:]:
    arm = countRoot(root, radius)
    seeds = sorted(set(arm) & set(stock))
    a = [arm[s] for s in seeds]; b = [stock[s] for s in seeds]
    ratio = sum(a) / sum(b)
    boots = []
    for _ in range(10000):
        pick = [rng.randrange(len(seeds)) for _ in seeds]
        boots.append(sum(a[i] for i in pick) / sum(b[i] for i in pick))
    boots.sort()
    per = [x / y for x, y in zip(a, b)]
    print(f"{Path(root).name}: {len(seeds)} seeds, {sum(a)} blocks, change {100 * (ratio - 1):+.1f}% "
          f"[{100 * (boots[249] - 1):+.1f}%, {100 * (boots[9749] - 1):+.1f}%], "
          f"per seed {100 * (min(per) - 1):+.1f}% to {100 * (max(per) - 1):+.1f}%")
