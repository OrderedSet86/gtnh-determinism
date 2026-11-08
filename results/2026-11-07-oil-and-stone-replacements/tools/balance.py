"""Count oil deposits, oil blocks and GT stone blocks per arm for a balance comparison.

Usage: uv run python -I balance.py <radius> <armDir>...

Deposits come from the [oiltrace] built lines of <arm>/stdout.log. Blocks are counted in chunks with |x| and |z| at
most the radius.
"""
import importlib.util, re, sys
from collections import Counter
from pathlib import Path
def load(name, file):
    spec = importlib.util.spec_from_file_location(name, str(Path(__file__).resolve().parents[3] / "scripts" / file))
    m = importlib.util.module_from_spec(spec)
    try: spec.loader.exec_module(m)
    except SystemExit: pass
    return m
drb = load("drb", "diff-region-blocks.py"); ird = load("ird", "inventory-region-diff.py")
radius = int(sys.argv[1])
print("arm deposits oil_blocks gt_stone_blocks")
for arm in sys.argv[2:]:
    log = (Path(arm) / "stdout.log").read_text(errors="replace")
    deposits = len(re.findall(r"\[oiltrace\] built centre", log))
    names = ird.registry(Path(arm) / "World")
    chunks = drb.world_chunks(Path(arm) / "World", (-radius, radius, -radius, radius))
    count = Counter()
    for secs in chunks.values():
        for ids, _ in secs.values():
            for i in ids:
                count[i] += 1
    oil = sum(n for i, n in count.items() if "blockOil" in names.get(i, ""))
    stone = sum(n for i, n in count.items() if names.get(i, "").startswith(("gregtech:gt.blockgranites", "gregtech:gt.blockstones")))
    print(f"{Path(arm).name} {deposits} {oil} {stone}")
