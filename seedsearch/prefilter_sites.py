"""Find sites in a stage-0 prefilter row. Each site has the distance in blocks from the predicted spawn."""

from __future__ import annotations

import math
import re
from collections.abc import Mapping
from dataclasses import dataclass
from typing import Any


COVEN_HANDLER = 'WorldHandlerCoven'


def findNearestBuiltPiece(row: Mapping[str, Any], piece: str) -> Site | None:
    """Return the centre of the nearest village piece of class `piece` that RWG2 builds.

    The pieces in `water_veto` of a village start don't count. A row from a run without `-Dprobe.prefilter.villagewater`
    doesn't have `water_veto`. The pieces of that row count, and the site is labelled as unchecked.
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


def listBuiltCovenCells(row: Mapping[str, Any]) -> list[Mapping[str, Any]]:
    """Return the Witchery cells of `row` whose coven exists in the world."""
    # `winner` is the handler whose generate() returned true, and `chests` has the non-empty containers of the replay
    # overlay. When the RWG2 ground check returns -1, ComponentCoven.addComponentParts() returns true without a block
    # written, so a coven winner without a container doesn't exist in the world.
    return [
        cell
        for cell in row.get('witchery_cells') or []
        if cell.get('winner') == COVEN_HANDLER and (cell.get('chests') or [{}])[0].get('pos')
    ]


### vocabulary #########################################################################################################


@dataclass(frozen=True)
class Site:
    distance: float
    x: int
    y: int | None
    z: int
    y_note: str | None
    label: str | None
