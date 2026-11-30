# GTNH 2.9.2 support

2026-11-30. Branch `claude/gtnh-2-9-2-support-a22646`. The GTNH 2.9.2 server comes from
`GT_New_Horizons_2.9.2_Server_Java_17-26.zip` and is unpacked at `~/.cache/gtnh-determinism/v292`. Fix jar md5
`7aa75a33`, probe md5 `964b1b51`, Java 21 (Zulu). Run data: `~/.cache/gtnh-determinism/v292-runs/measure`. Tools:
[tools/](tools/).

## Summary

- 0.16.0 stops GTNH 2.9.2 at startup. In RWG2 2.0.9, the `DecoBigTree` constructor doesn't call
  `Math.random()`, and the jar's redirect of that call has `require = 1`.
- The `serverAboutToStart` handler of TooMuchLoot 4.3.1 loads the loot XML before the world loads. On 4.3.1,
  `EarlyLootTables` doesn't apply the XML a second time.
- When the jar has both changes, 2.9.2 boots with 0 mixin errors on `RWG2_CONTINENTS` and `rwg`. Walk-order
  differences on 2.9.2 are about the same as on 2.9.0.

## Mods that the jar patches and that changed

2.9.0 server zip against 2.9.2 server zip:

| mod | 2.9.0 | 2.9.2 | classes the jar targets |
|---|---|---|---|
| GregTech | 5.09.54.265 | 5.09.54.277 | byte-identical |
| GT New Horizons core mod | 2.9.99 | 2.9.106 | byte-identical |
| Et Futurum | 2.6.65 | 2.6.66 | byte-identical |
| Applied Energistics 2 | rv3-beta-1095 | rv3-beta-1104 | byte-identical |
| Forestry, ProjectRed, Tinkers' Construct | 4.11.40, 4.12.50, 1.14.123 | 4.11.42, 4.12.51, 1.14.124 | byte-identical |
| RWG2 | 2.0.6 | 2.0.9 | `DecoBigTree`, `DecoBlob`, `ChunkGeneratorRealistic`, `RwgWorldSavedData` changed |
| TooMuchLoot | 4.3.0 | 4.3.1 | `TooMuchLoot` changed |

RWG alpha-1.5.3 is the same in both packs. In RWG2 2.0.9, every injection point of the jar's mixins on
`ChunkGeneratorRealistic`, `DecoBlob` and `RwgWorldSavedData` is still present. `RwgWorldSavedData` writes
`rwg2_data` and moves an old `rwg_data` file to the new name.

## RWG2 2.0.9 big trees

In 2.0.6, `DecoBigTree()` sets `size` from `Math.random()`. In 2.0.9, `DecoBigTree()` sets `size` to 0. When
`size` is 0 or less, `func_76484_a` rolls the height as `7 + rand.nextInt(7)` from the tree's seeded `rand`.
`Rwg2DecoBigTreeCtorMixin` failed the injection check, and the server stopped during the `postInit` of RWG2:

```
InjectionError: Critical injection failure: Redirector gtnhdet$sentinelRoll()D in
mixins.gtnhdeterminism.late.json:worldgen.Rwg2DecoBigTreeCtorMixin from mod gtnhdeterminism failed injection
check, (0/1) succeeded. Scanned 0 target(s).
```

`LateMixinLoader` selects `DecoBigTreeCtorMixin` and `Rwg2DecoBigTreeCtorMixin` only when the constant pool of
`DecoBigTree` has the name `random`. That name is in RWG alpha-1.5.0, alpha-1.5.3 and RWG2 2.0.6, and not in
RWG2 2.0.9. On 2.9.2 the log has `bigTreeSize.seededUpstream class=rwg2.deco.trees.DecoBigTree sizemixin=off`.

## TooMuchLoot 4.3.1

TooMuchLoot 4.3.1 has a `serverAboutToStart` handler that copies the loot tables to `lootTableCache` and loads
the XML. `serverStarting` only registers the `/loot` command. `chestGenCategories` is a `Set` (a `String[]` in 4.3.0).
On stock 2.9.2, the spawn region and the bonus chest roll TooMuchLoot's tables.

With 0.16.0 on 2.9.2, `EarlyLootTables.apply()` would copy the rewritten tables into `lootTableCache` and then
fail on the `String[]` write to `chestGenCategories`. When TooMuchLoot has a `serverAboutToStart` handler,
`EarlyLootTables.apply()` returns before touching a table, and `EarlyLootTables.isActive()` then returns true.
`WorldgenProbe` reads `isActive()` to pick the spawn-preload table of a warm run. Log of a 2.9.2 run:

```
[gtnhdeterminism/gtnhdeterminism]: Sending event FMLServerAboutToStartEvent to mod gtnhdeterminism
[gtnhdeterminism/gtnhdeterminism]: Loot tables reset to load-complete state for this world (0 categories were mutated)
[TML/TML]: Sending event FMLServerAboutToStartEvent to mod TML
[gtnhdeterminism/]: earlyLoot.skipped reason=tooMuchLootAppliesBeforeWorldLoad applied=true
```

The per-world loot reset of the jar refills each category in place. The reset must run before TooMuchLoot
replaces the categories. `GtnhDeterminism` declares `before:TML` for that order. On 2.9.0 (297 mods) and 2.8.4 (289 mods), the order of
`FMLServerAboutToStartEvent` and the worldgen mixin selection are the same as with the jar of the oil and stone
results. That jar was built from `8db3afb` with the oil and stone changes of 0.16.0 not yet committed.

## Boot checks

| pack | world type | result |
|---|---|---|
| 2.9.2 | `RWG2_CONTINENTS` | 0 mixin errors in the boot and in 18 restored runs |
| 2.9.2 | `rwg` | 0 mixin errors in the boot and in 8 restored runs |
| 2.9.0 | `RWG2_CONTINENTS` | cold boot, radius 4, 0 mixin errors |
| 2.8.4 | `rwg` | cold boot, radius 4, 0 mixin errors |

## Walk order on 2.9.2

The pairs are `rows` against `spiral` at radius 16 on `RWG2_CONTINENTS`. The walks are centred on chunk (0, 0).
`criu-harness.sh` restores both walks of a pack from one CRIU image. The table has the differing blocks by kind in
chunks with |x| and |z| at most 16. The counts come from [tools/analyse.py](tools/analyse.py) and the `attrib.py` of the oil and stone
results.

| seed | 2.9.0 total | 2.9.2 total | other | deepslate | ore | GT stone | oil |
|---|---:|---:|---:|---:|---:|---:|---:|
| 42 | 290,083 | 290,509 | 247,714 | 17,960 | 24,262 | 573 | 0 |
| 8218033039576139462 | 590,760 | 598,751 | 437,244 | 135,627 | 20,678 | 5,202 | 0 |
| 8675309 | 319,410 | 319,521 | 265,607 | 27,401 | 26,181 | 332 | 0 |
| -1297854885530077460 | 166,052 | 156,713 | 135,361 | 9,669 | 11,323 | 360 | 0 |
| 1234567890 | 110,750 | 83,848 | 64,110 | 9,413 | 9,791 | 534 | 0 |

The 2.9.0 column is the `split-route` set of the oil and stone results. For seed 42, the `other` kind is mostly
trees (`air` and `leaves` 67,828, `BiomesOPlenty:leaves3` and `air` 26,048) and dirt and gravel pockets (`dirt`
and `stone` 35,929, `gravel` and `stone` 17,955). The probe's chunk hashes differ in 671 of 1,289 chunks on seed
42, so the differences are in generation.

Each launch pair is two cold boots of seed -777 with the `rows` walk at radius 8. `RWG2_CONTINENTS` has 0
differing blocks. The 7 differing blocks of `rwg` are `etfuturum:deepslate` against `minecraft:gravel` at (-80, 3,
37).

### Radius 8 around spawn

The 8 radius-8 pairs ran with `PROBE_SEARCH=true` on seeds -777, 42, 1234567890 and 8675309. All 8 have 0
differing blocks, 0 dungeon room differences and 0 chest differences. When `PROBE_SEARCH` is true, the probe
centres the walk on the spawn chunk. The server generates the 25 × 25 chunks around spawn before the walk, and the
order of that preload is the same for both walks. A radius-8 window around spawn lies inside that region, so these
pairs don't depend on the walk order. For seed 1234567890 at radius 16, the first differing chunks are 12 chunks
from (0, 0).
