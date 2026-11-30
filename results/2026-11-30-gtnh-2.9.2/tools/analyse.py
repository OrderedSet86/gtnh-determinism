"""Print the differing blocks, the dungeon rooms, and the chests of each route pair.

Usage:
    $ uv run python -I analyse.py ~/.cache/gtnh-determinism/v292-runs/measure/r8-rwg -777-rows:-777-spiral
    $ uv run python -I analyse.py <arm-root> --window 16 42-rows:42-spiral

Each arm is a directory under <arm-root> with World/, probe.json, and stdout.log. pairs.sh writes this layout. Each pair
argument is two arm directory names joined by a colon. When --window R is given, the block diff covers only chunks with
|x| and |z| at most R. When --window isn't given, the block diff covers the whole saved overworld. The 2.9.0 radius-8
numbers are whole-overworld counts too.

Exit codes:
    0  every pair was compared
    2  the arguments were unusable
"""

from __future__ import annotations

import importlib.util
import re
import subprocess
import sys
from pathlib import Path
from types import ModuleType
from typing import TYPE_CHECKING


if TYPE_CHECKING:
    from collections.abc import Sequence


SCRIPTS = Path(__file__).resolve().parents[3] / 'scripts'
EXIT_SUCCESS = 0
EXIT_USAGE = 2


def main() -> int:
    args = sys.argv[1:]
    if not args:
        print(__doc__, file=sys.stderr)
        return EXIT_USAGE
    arm_root = Path(args.pop(0))
    window: list[int] = []
    if args and args[0] == '--window':
        radius = int(args[1])
        window = [-radius, radius, -radius, radius]
        args = args[2:]

    inventory_diff = loadScriptModule('inventory-region-diff.py')
    for pair in args:
        tag_a, tag_b = pair.split(':')
        printPair(inventory_diff, arm_root / tag_a, arm_root / tag_b, window=window)
    return EXIT_SUCCESS


def loadScriptModule(file_name: str) -> ModuleType:
    """Import a script from the repository's scripts/ directory, whose file names are not module names.

    Raises:
        RuntimeError: when the script is missing.
    """
    spec = importlib.util.spec_from_file_location(file_name.removesuffix('.py'), SCRIPTS / file_name)
    if spec is None or spec.loader is None:
        raise RuntimeError(f'cannot load {SCRIPTS / file_name}')
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def printPair(inventory_diff: ModuleType, arm_a: Path, arm_b: Path, *, window: Sequence[int]) -> None:
    blocks_out = runScript('diff-region-blocks.py', arm_a / 'World', arm_b / 'World', *window)
    blocks = re.search(r'differing blocks: (\d+) across (\d+) chunks', blocks_out)
    chunks = re.search(r'common=(\d+)', blocks_out)
    registry = inventory_diff.registry(arm_a / 'World')
    transitions = []
    for m in re.finditer(r'^\s+(\d+):(\d+) -> (\d+):(\d+)\s+(\d+)\s+\[\((-?\d+), (-?\d+), (-?\d+)\)', blocks_out, re.M):
        id_a, id_b, count = int(m.group(1)), int(m.group(3)), int(m.group(5))
        name_a, name_b = registry.get(id_a, id_a), registry.get(id_b, id_b)
        transitions.append(f'{name_a}->{name_b} x{count} @({m.group(6)},{m.group(7)},{m.group(8)})')

    dungeons_out = runScript('diff-dungeons.py', arm_a / 'stdout.log', arm_b / 'stdout.log')
    rooms = re.search(r'rooms built\s+: A=(\d+)\s+B=(\d+)', dungeons_out)
    room_diff = re.search(r'ROOM existence diffs\s+: (\d+) only-A \+ (\d+) only-B', dungeons_out)
    chests_out = runScript('diff-chests.py', linkReport(arm_a), linkReport(arm_b))
    total = re.search(r'total chests: A=(\d+) B=(\d+)', chests_out)
    existence = re.search(r'existence differences: (\d+)', chests_out)
    contents = re.search(r'contents\s+differences: (\d+)', chests_out)
    nbt = re.search(r'NBT-only\s+differences: (\d+)', chests_out)

    print(
        f'{arm_a.name} vs {arm_b.name}: blocks={matchGroup(blocks, 1)} chunks={matchGroup(blocks, 2)}/'
        f'{matchGroup(chunks, 1)} rooms={rooms.groups() if rooms else "?"}'
        f' roomdiff={room_diff.groups() if room_diff else "?"} chests={total.groups() if total else "?"}'
        f' ex/co/nbt={matchGroup(existence, 1)}/{matchGroup(contents, 1)}/{matchGroup(nbt, 1)}',
    )
    for transition in transitions[:5]:
        print('    ', transition)


def runScript(file_name: str, *args: object) -> str:
    command = ['nice', '-n', '19', sys.executable, '-I', str(SCRIPTS / file_name), *map(str, args)]
    return subprocess.run(command, capture_output=True, text=True, check=False).stdout


def linkReport(arm: Path) -> Path:
    # diff-chests.py reads every report in a directory and matches the reports by seed. Give each arm a directory of one
    report_dir = arm / 'chests'
    report_dir.mkdir(exist_ok=True)
    link = report_dir / 'probe.json'
    if not link.exists():
        link.symlink_to((arm / 'probe.json').resolve())
    return report_dir


def matchGroup(match: re.Match[str] | None, index: int) -> str:
    return match.group(index) if match else '?'


sys.exit(main())
