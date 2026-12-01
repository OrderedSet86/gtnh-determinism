"""Rank stage-0 prefilter rows against the Stargate route criteria.

The ranking counts three criteria for each seed. Distances are in blocks from the predicted spawn:

- a Tinkers' Construct smeltery (`ComponentSmeltery`) in a village, within --village-within
- an enchanting table in a Roguelike dungeon, within --dungeon-within
- a Witchery coven circle in a biome with rain off, within --circle-within

A smeltery counts when the smeltery piece is absent from the `water_veto` of the village start. Seeds sort by (-criteria
met, sum of the distances of the sites found, seed). The rain flag of a biome comes from the `biomes.json` that the
probe writes beside the JSONL file. Run the prefilter with `-Dprobe.prefilter.dungeon=N`,
`-Dprobe.prefilter.witchery=N`, `-Dprobe.prefilter.witchery.replay=true`, and
`-Dprobe.prefilter.villagewater=ComponentSmeltery`.

Usage:
    $ python3 seedsearch/stargate_rank.py ~/.cache/gtnh-determinism/stargate-292/calib2/calib.jsonl
    $ python3 seedsearch/stargate_rank.py sweep.jsonl --biomes shard0/biomes.json --circle-within 300 --top 50
"""

from __future__ import annotations

import argparse
import json
import math
import re
import sys
from collections import Counter
from collections.abc import Mapping, Sequence
from dataclasses import dataclass
from pathlib import Path
from typing import Any


SMELTERY_PIECE = 'ComponentSmeltery'
COVEN_HANDLER = 'WorldHandlerCoven'
# above any terrain in the pack. The prefilter doesn't compute the height of spawn or of a village
SKY_Y = 200


def main() -> int:
    parser = argparse.ArgumentParser(description='Rank prefilter rows against the Stargate route criteria.')
    parser.add_argument('prefilter_jsonl', type=Path)
    parser.add_argument('--biomes', type=Path, help='biomes.json of the run. Default: beside the JSONL file')
    parser.add_argument('--village-within', type=float, default=200.0)
    parser.add_argument('--dungeon-within', type=float, default=200.0)
    parser.add_argument('--circle-within', type=float, default=500.0)
    parser.add_argument('--top', type=int, default=20)
    args = parser.parse_args()
    biomes_json_path: Path = args.biomes or args.prefilter_jsonl.parent / 'biomes.json'
    if not biomes_json_path.is_file():
        parser.error(f'{biomes_json_path} not found. Pass --biomes with the biomes.json of the run')

    dry_biomes = readDryBiomes(biomes_json_path)
    skipped: Counter[str] = Counter()
    candidates: list[Candidate] = []
    with args.prefilter_jsonl.open(encoding='utf-8') as lines:
        for line in lines:
            if not line.strip():
                continue
            row = json.loads(line)
            if 'kill' in row:
                skipped[f'killed by the {row["kill"]} gate'] += 1
            elif not row.get('spawn_iters'):
                # a row whose spawn walk didn't finish has spawn (0, 64, 0). Distances from that spawn are from the
                # origin
                skipped['spawn walk unfinished'] += 1
            else:
                candidates.append(parseCandidate(row, dry_biomes))

    bars = Bars(village=args.village_within, dungeon=args.dungeon_within, circle=args.circle_within)
    printReport(candidates, skipped, bars, top=args.top)
    return 0


def readDryBiomes(biomes_json_path: Path) -> dict[int, str]:
    """Return the name of each biome with rain off, by biome id."""
    table = json.loads(biomes_json_path.read_text(encoding='utf-8'))
    return {biome['id']: biome['name'] for biome in table['biomes'] if not biome['rainEnabled']}


def parseCandidate(row: Mapping[str, Any], dry_biomes: Mapping[int, str]) -> Candidate:
    spawn_x, _, spawn_z = row['spawn']
    return Candidate(
        seed=row['seed'],
        spawn_x=spawn_x,
        spawn_z=spawn_z,
        smeltery=findNearestBuiltPiece(row, SMELTERY_PIECE),
        enchant_table=findNearestEnchantTable(row),
        circle=findNearestDryCircle(row, dry_biomes),
    )


def findNearestBuiltPiece(row: Mapping[str, Any], piece: str) -> Site | None:
    """Return the centre of the nearest village piece of class `piece` that the water rule lets build.

    A row from a run without `-Dprobe.prefilter.villagewater` doesn't have `water_veto`. The pieces of that row count,
    and the site is labelled as unchecked.
    """
    # matches:
    # `ComponentSmeltery@105,64,-29..111,66,-21`
    piece_box = re.compile(rf'{piece}@(-?\d+),-?\d+,(-?\d+)\.\.(-?\d+),-?\d+,(-?\d+)')
    spawn_x, _, spawn_z = row['spawn']
    sites = []
    for start in row.get('village_starts') or []:
        vetoed = set(start.get('water_veto') or [])
        label = None if 'water_veto' in start else 'water rule not checked'
        for match in piece_box.finditer(start.get('pieces') or ''):
            if match.group(0) in vetoed:
                continue
            min_x, min_z, max_x, max_z = map(int, match.groups())
            x, z = (min_x + max_x) // 2, (min_z + max_z) // 2
            sites.append(Site(math.hypot(x - spawn_x, z - spawn_z), x, None, z, y_note=None, label=label))
    return min(sites, default=None, key=lambda site: site.distance)


def findNearestEnchantTable(row: Mapping[str, Any]) -> Site | None:
    """Return the nearest enchanting table of a Roguelike dungeon. The label is the type of the dungeon's tower."""
    spawn_x, _, spawn_z = row['spawn']
    sites = []
    for dungeon in row.get('dungeons') or []:
        for x, y, z in dungeon.get('enchant_tables') or []:
            label = f'{dungeon.get("tower", "unknown")} tower'
            # Roguelike builds each dungeon level at a fixed Y, so the table Y doesn't depend on the terrain
            sites.append(Site(math.hypot(x - spawn_x, z - spawn_z), x, y, z, y_note='table Y exact', label=label))
    return min(sites, default=None, key=lambda site: site.distance)


def findNearestDryCircle(row: Mapping[str, Any], dry_biomes: Mapping[int, str]) -> Site | None:
    """Return the nearest coven circle in a biome with rain off.

    The position is the first container of the circle, and the cell origin when the Witchery replay didn't produce a
    container.
    """
    spawn_x, _, spawn_z = row['spawn']
    sites = []
    for cell in row.get('witchery_cells') or []:
        if not (cell.get('winner') == COVEN_HANDLER and cell['biome'] in dry_biomes):
            continue
        chests = cell.get('chests') or []
        if chests and chests[0].get('pos'):
            x, y, z = chests[0]['pos']
            # the replay reads the ground before decoration, so the container can be one block low
            y_note = 'Y predicted, may be 1 low'
        else:
            (x, z), y, y_note = cell['cell'], None, None
        label = dry_biomes[cell['biome']]
        sites.append(Site(math.hypot(x - spawn_x, z - spawn_z), x, y, z, y_note=y_note, label=label))
    return min(sites, default=None, key=lambda site: site.distance)


def printReport(candidates: Sequence[Candidate], skipped: Mapping[str, int], bars: Bars, *, top: int) -> None:
    print(f'{len(candidates)} seeds ranked')
    for reason, count in sorted(skipped.items()):
        print(f'{count} seeds skipped: {reason}')
    print(
        f'bars: smeltery {bars.village:.0f} blocks, enchanting table {bars.dungeon:.0f} blocks, '
        f'coven circle {bars.circle:.0f} blocks',
    )
    print(f'smeltery: {sum(bars.villageMet(c.smeltery) for c in candidates)} pass')
    print(f'enchanting table: {sum(bars.dungeonMet(c.enchant_table) for c in candidates)} pass')
    print(f'coven circle in a rainless biome: {sum(bars.circleMet(c.circle) for c in candidates)} pass')
    met_counts = Counter(bars.countMet(c) for c in candidates)
    print('criteria met: ' + ', '.join(f'{met}/3 {met_counts[met]}' for met in sorted(met_counts, reverse=True)))

    ranked = sorted(candidates, key=lambda c: (-bars.countMet(c), c.distanceSum(), c.seed))
    for rank, candidate in enumerate(ranked[:top], 1):
        print(f'\n#{rank}  seed {candidate.seed}  {bars.countMet(candidate)}/3')
        print(f'    spawn            /tp {candidate.spawn_x} {SKY_Y} {candidate.spawn_z}  [Y unknown, fly down]')
        printSite('smeltery', candidate.smeltery, bars.village)
        printSite('enchanting table', candidate.enchant_table, bars.dungeon)
        printSite('coven circle', candidate.circle, bars.circle)


def printSite(name: str, site: Site | None, bar: float) -> None:
    if site is None:
        print(f'    {name:<16} none in the scan radius')
        return
    mark = 'OK' if site.distance <= bar else '--'
    if site.y is None:
        where = f'/tp {site.x} {SKY_Y} {site.z}  [Y unknown, fly down]'
    else:
        where = f'/tp {site.x} {site.y} {site.z}  [{site.y_note}]'
    label = f'  {site.label}' if site.label else ''
    print(f'    {name:<16} {mark} {site.distance:5.0f} blocks  {where}{label}')


### vocabulary #########################################################################################################


@dataclass(frozen=True)
class Site:
    distance: float
    x: int
    y: int | None
    z: int
    y_note: str | None
    label: str | None


@dataclass(frozen=True)
class Candidate:
    seed: int
    spawn_x: int
    spawn_z: int
    smeltery: Site | None
    enchant_table: Site | None
    circle: Site | None

    def distanceSum(self) -> float:
        sites = (self.smeltery, self.enchant_table, self.circle)
        return sum(site.distance for site in sites if site is not None)


@dataclass(frozen=True)
class Bars:
    village: float
    dungeon: float
    circle: float

    def villageMet(self, site: Site | None) -> bool:
        return site is not None and site.distance <= self.village

    def dungeonMet(self, site: Site | None) -> bool:
        return site is not None and site.distance <= self.dungeon

    def circleMet(self, site: Site | None) -> bool:
        return site is not None and site.distance <= self.circle

    def countMet(self, candidate: Candidate) -> int:
        met = (
            self.villageMet(candidate.smeltery),
            self.dungeonMet(candidate.enchant_table),
            self.circleMet(candidate.circle),
        )
        return sum(met)


if __name__ == '__main__':
    sys.exit(main())
