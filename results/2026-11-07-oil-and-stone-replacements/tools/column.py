"""Print the blocks of one column, y range, in several worlds side by side.

Usage: uv run python -I column.py <x> <z> <ymin> <ymax> <world>...
"""
import importlib.util
import sys
from pathlib import Path
def load(name, file):
    spec = importlib.util.spec_from_file_location(name, str(Path(__file__).resolve().parents[3] / "scripts" / file))
    m = importlib.util.module_from_spec(spec)
    try: spec.loader.exec_module(m)
    except SystemExit: pass
    return m
drb = load("drb", "diff-region-blocks.py"); ird = load("ird", "inventory-region-diff.py")
x, z, y0, y1 = map(int, sys.argv[1:5]); worlds = sys.argv[5:]
cx, cz = x >> 4, z >> 4
cols = []
for w in worlds:
    names = ird.registry(w)
    ch = drb.world_chunks(w, (cx, cx, cz, cz))[(cx, cz)]
    col = {}
    for y in range(y0, y1 + 1):
        sec = ch.get(y >> 4)
        i = ((y & 15) << 8) | ((z & 15) << 4) | (x & 15)
        col[y] = "air" if sec is None else f"{names.get(sec[0][i], sec[0][i]).split(':',1)[-1]}:{sec[1][i]}"
    cols.append(col)
for y in range(y1, y0 - 1, -1):
    vals = [c[y] for c in cols]
    mark = "  <" if len(set(vals)) > 1 else ""
    print(f"{y:4d} " + "  ".join(f"{v:22s}" for v in vals) + mark)
