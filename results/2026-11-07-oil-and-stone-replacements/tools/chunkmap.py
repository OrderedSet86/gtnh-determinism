"""Print a chunk map of differing-block counts between two worlds, with the window centre marked.

Usage: uv run python -I chunkmap.py <worldA> <worldB> <centreChunkX> <centreChunkZ> <radius>
"""
import importlib.util, sys
from pathlib import Path
spec = importlib.util.spec_from_file_location("attrib_drb", str(Path(__file__).resolve().parents[3] / "scripts" / "diff-region-blocks.py"))
drb = importlib.util.module_from_spec(spec)
try:
    spec.loader.exec_module(drb)
except SystemExit:
    pass
a = drb.world_chunks(sys.argv[1], None); b = drb.world_chunks(sys.argv[2], None)
cx0, cz0, r = map(int, sys.argv[3:6])
counts = {}
for key in set(a) & set(b):
    n = 0
    for y in set(a[key]) | set(b[key]):
        ia, ma = a[key].get(y, (drb.ZERO_SECTION,) * 2); ib, mb = b[key].get(y, (drb.ZERO_SECTION,) * 2)
        if ia != ib or ma != mb:
            n += sum(1 for i in range(4096) if ia[i] != ib[i] or ma[i] != mb[i])
    counts[key] = n
xs = [k[0] for k in counts]; zs = [k[1] for k in counts]
print(f"chunks x {min(xs)}..{max(xs)} z {min(zs)}..{max(zs)}; '.'=0, digit=log10 count, '#'=window border")
for z in range(min(zs), max(zs) + 1):
    row = ""
    for x in range(min(xs), max(xs) + 1):
        n = counts.get((x, z))
        if n is None: row += " "
        elif n == 0: row += "#" if max(abs(x - cx0), abs(z - cz0)) == r else "."
        else: row += str(min(9, len(str(n))))
    print(f"{z:4d} {row}")
