"""Count block names inside a box in several worlds.

Usage: uv run python -I boxcount.py x0 x1 y0 y1 z0 z1 <world>...
"""
import importlib.util
import sys
from pathlib import Path
from collections import Counter
def load(name, file):
    spec = importlib.util.spec_from_file_location(name, str(Path(__file__).resolve().parents[3] / "scripts" / file))
    m = importlib.util.module_from_spec(spec)
    try: spec.loader.exec_module(m)
    except SystemExit: pass
    return m
drb = load("drb", "diff-region-blocks.py"); ird = load("ird", "inventory-region-diff.py")
x0, x1, y0, y1, z0, z1 = map(int, sys.argv[1:7])
for w in sys.argv[7:]:
    names = ird.registry(w); chunks = drb.world_chunks(w, (x0 >> 4, x1 >> 4, z0 >> 4, z1 >> 4)); c = Counter()
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            ch = chunks.get((x >> 4, z >> 4), {})
            for y in range(y0, y1 + 1):
                sec = ch.get(y >> 4)
                c["air" if sec is None else names.get(sec[0][((y & 15) << 8) | ((z & 15) << 4) | (x & 15)], "?")] += 1
    print(w, dict(c.most_common(8)))
