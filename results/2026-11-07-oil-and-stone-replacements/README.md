# Oil deposits, GregTech stone blobs and the deepslate band on 2.9.0

2026-11-07. Branch `claude/oil-spouts-stone-replacements-0093c7`. GTNH 2.9.0 server at
`~/.cache/gtnh-determinism/v290` (GregTech 5.09.54.265, GT New Horizons core mod 2.9.99, Et Futurum 2.6.65,
RWG2 2.0.6), world type `RWG2_CONTINENTS`. Each arm is a restore of one CRIU image, so arms of one table
share the jar and the JVM flags. Differing blocks are counted inside the walked window only: chunks with
|x| and |z| at most the radius, around chunk (0, 0). Tools: [tools/](tools/).

## Summary

| what | cause | fix |
|---|---|---|
| Oil deposit exists on one walk order only | The candidate position is two draws on the shared populate `Random` after every other `PopulateChunkEvent.Post` listener. The deposit roll is seeded from that position | Candidate from (world seed, chunk) |
| Oil sphere shape differs | Neighbour checks read the live world. The sphere's writes reach up to 4x4 chunks | Checks read virgin terrain. Writes go through `PendingSlices` |
| Oil spout differs from the route map, later in a played world | A placed oil block gets a scheduled fluid tick. The probe world is saved before any tick runs | Not changed. See [Spouts flow after generation](#spouts-flow-after-generation) |
| GT stone blob covers different chunks | The air probe runs at a different column for every requester chunk. After a kill, no part of the blob is placed in chunks populated after the kill | The air probe reads virgin terrain at the columns of all requester chunks, and kills the blob if any column is air |
| GT stone blob decisions are reused in a second world | `validStoneSeeds` has no world seed in the key and is never cleared | Cleared when the world seed changes |
| GT stone blob vs dirt, gravel and tuff pockets | The block written first stays | The blob replaces a pocket block on virgin stone |
| Deepslate band | Lava-lake stone linings, dirt pockets and ores written into a chunk after the chunk's deepslate pass | Not changed. See [Deepslate](#deepslate) |

Rows against spiral, radius 16, differing blocks inside the window:

| seed | oil before | oil after | GT stone before | GT stone after |
|---|---:|---:|---:|---:|
| 42 | 1,436 | 0 | 17,054 | 573 |
| 8218033039576139462 | 9,792 | 0 | 19,185 | 5,184 |
| 8675309 | 18,195 | 0 | 26,941 | 332 |
| -1297854885530077460 | 0 | 0 | 25,745 | 356 |
| 1234567890 | 0 | 0 | 6,815 | 722 |

"Before" is the 0.15.1 source with only the diagnostic mixins added. "After" adds `OilGenPinMixin` and
`GtStonePinMixin` (fix md5 `9908828b`). The deposits differ between the two jars, so a seed's oil count before and after is not
comparable: the table shows the two walks of one jar.

## Oil

`com.dreammaster.modfixes.oilgen.OilGeneratorFix` generates all oil in 2.9.0: BuildCraft's generator is
off (`oilWellGenerationRate=0`, `spawnOilSprings=false`). `OilGeneratorFix` is the last `PopulateChunkEvent.Post` listener on
2.9.0 (`-Dprobe.gencensus`), after Forestry's hive pass.

### Candidate position

`populate` draws `worldX + rand.nextInt(16)` and `worldZ + rand.nextInt(16)` from `event.rand`, and
`shouldSpawnOil` seeds the deposit roll from that position. Before `Post`, decoration, the `DecorateBiomeEvent` listeners, worldgen animals and Forestry's hives draw from `event.rand`, and in several of these the number
of draws depends on the live world. From the `[oiltrace]` lines of the same runs:

| seed | chunks with a candidate | same candidate on both walks | deposits on one walk only |
|---|---:|---:|---:|
| 42 | 356 | 303 | 1 |
| 8218033039576139462 | 309 | 222 | 2 |
| 8675309 | 413 | 324 | 4 |
| -1297854885530077460 | 351 | 303 | 0 |
| 1234567890 | 298 | 272 | 0 |

Every deposit on one walk only had a different candidate on the two walks. With the fix, every candidate was
the same on both walks on all five seeds.

In the 2026-09-01 result ([gtnh-oil-route-stability](../2026-09-01-gtnh-oil-route-stability/README.md)), this was not told apart from first-writer-wins, and first-writer-wins was the cause in `docs/populate-stream-census.md`. The
census row had no entry for the candidate draws, and the row is corrected.

### Sphere shape

For deposits at the same centre on both walks, the sphere write count differed on two seeds: 4,580 against
5,163 blocks at (74, 20, -183) on 8218033039576139462, and 6,393 against 6,405 at (-152, 23, 199) on 8675309.
`checkBlock` and `checkBlockAbove` read the live world for air, liquid, sand and gravel next to each sphere
block, and the sphere reaches 15 blocks from a centre up to 30 blocks from the chunk origin.

`getTopBlock` returns the ground level of the spout. It reads the live column, and leaves count as ground:
`ground column=-143,178 y=81 above=minecraft:leaves top=minecraft:log` on 8675309. No deposit present on both
walks had a different ground level in these runs.

With the fix, the saved oil blocks are identical on both walks on all five seeds. The trace's write counter
still differs by 6 on four deposits. Which writes differ was not traced.

### Spouts flow after generation

`setBlock` calls Forge `BlockFluidBase.onBlockAdded` for every oil block that `setBlock` writes. `onBlockAdded` schedules a
fluid tick. Pending block ticks at save, radius 16, before the fix:

| seed, walk | all pending ticks | `BuildCraft|Energy:blockOil` |
|---|---:|---:|
| 42 rows | 84,892 | 21,143 |
| 8218033039576139462 rows | 184,152 | 46,934 |
| 8675309 rows | 87,894 | 36,986 |

The probe world is saved without a world tick, so the probe world and every route map made from a probe world
have the oil before the flow. In a played world, oil flows from the exposed top of a spout when the spout's
chunk is ticked. That flow is the delayed spout.

With `-Dprobe.settleticks=N`, `DeferredWorldWork` in the probe advances the world time N ticks and runs the pending block ticks before the save. 8675309, radius 16, fix jar:

| comparison | differing oil blocks |
|---|---:|
| `rows` against `spiral`, no ticks | 0 |
| `rows` no ticks against `rows` after 1,200 ticks | 290 |
| `rows` against `spiral`, both after 1,200 ticks | 104 |

The 290 blocks are flowing oil (metadata 1 to 7) on air, snow layers, tall grass and foliage around the spouts.
Both walks had 18,979 pending oil ticks before settling and none after. The 104 blocks that differ after
settling are flowing oil on tall grass, snow layers, foliage and air. Those surface blocks differ between the
walks in the unsettled worlds too (air↔snow layer and BiomesOPlenty foliage↔tall grass are among the largest
`other` pairs), so the flow differences come from the decoration differences.

## GregTech stone blobs

`gregtech.common.WorldgenStone.executeWorldgen` runs from GregTech's worldgen queue for each chunk and
places the part of every nearby blob that lies in the chunk's populate window. Each blob seed is decided once
and cached in `validStoneSeeds`.

### The air probe

For each requester chunk of a seed, `executeWorldgen` reads the block at `(chunkX + 8, tMinY, chunkZ + 8)`, the
centre column of the requesting chunk at the bottom of the blob's height range. If that block is air, the seed
is marked dead. The blob parts placed for requester chunks before the kill stay. On -777 at radius
12, `rows` had 1,596 seeds go live and 1,113 kills.

On -777 every seed ended in the same state on both walks, but the kills came from different requesters. Red granite seed (10, 0): on `rows`, the seed went live at requester (9, -1) and was killed by (10, -1). On `spiral`, the seed was killed by (9, 0). The 2,400-block granite difference in chunks (9..10, -1..0) comes from the different killers.

The fix reads the virgin block at `tMinY` in the centre column of every requester chunk of the seed, and kills
the seed if any of those blocks is air. Every requester gets the same answer, so a blob is placed whole or not at
all. A first version of the fix read only the blob's centre column `(tX, tMinY, tZ)`. With that rule every requester
gets the same answer too, but the GT stone count is 22.8% above stock (see [GT stone rules](#gt-stone-rules)). `-Dgtnhdet.stoneprobe=centre`
selects that rule for measurements.

### Pockets

Inside a blob, dirt, gravel and tuff pockets from other chunks' population and the blob replace each other
only one way: a blob replaces stone-like blocks, and a pocket replaces stone and deepslate. So the block
written first stays. Dirt in the deepslate band then becomes deepslate (`deepslateReplacesDirt=true`), with
columns like this one at (-220, 180) on 8675309 as the result:

| y | rows | spiral |
|---|---|---|
| 9 | `gt.blockstones:8` | `gt.blockstones:8` |
| 6 to 8 | `etfuturum:deepslate` | `gt.blockstones:8` |
| 3 to 5 | `gt.blockstones:8` | `gt.blockstones:8` |

GT ore in that column has a different host stone on the two walks for the same reason (`gt.blockores2:30535`
against `gt.blockores7:28535` at y 12).

With the fix, a dirt, gravel or tuff block whose virgin block is stone is taken as stone in the blob's replacement
test, so the blob block stays in both orders. A blob still never replaces an ore.

GT stone blocks differing, rows against spiral, radius 16:

| seed | before | centre-column probe | and pockets | requester-column probe and pockets |
|---|---:|---:|---:|---:|
| 42 | 17,054 | 5,321 | 623 | 573 |
| 8218033039576139462 | 19,185 | 6,880 | 5,651 | 5,184 |
| 8675309 | 26,941 | 5,982 | 498 | 332 |
| -1297854885530077460 | 25,745 | 3,327 | 557 | 356 |
| 1234567890 | 6,815 | 2,138 | 759 | 722 |

The last column is the default jar (fix md5 `9908828b`). What is left there is blob against tuff (up to 231
blocks, on 42), deepslate (up to 489, on 1234567890) and Railcraft stone (up to 58, on 42), and on
8218033039576139462 blob against air and water (4,429 blocks), from caves or lakes that differ on that seed (see
[Not fixed](#not-fixed)).

### The decision cache

`validStoneSeeds` is a field of each `WorldgenStone`, the key packs dimension and seed chunk but not the
world seed, and the cache is never cleared. A second world made in the same JVM, such as a second singleplayer world in
one client session, is generated with the first world's decisions at every seed chunk decided in the first world. The fix
clears the cache when the world seed changes. This was not measured: every CRIU restore is a fresh JVM.

### 2.8.4

GT 5.09.51.482 (pack 2.8.4) has a different `WorldgenStone`: `validStoneSeeds` is a `Hashtable`, and
`executeWorldgen` has one more `int` parameter. `LateMixinLoader` registers `GtStonePinMixin` only for the 2.9.0 shape and
logs `gtStoneShape.unsupported stonepin=off` otherwise. The oil fix applies on both packs.

## Deepslate

Et Futurum's `EtFuturumLateWorldGenerator.doDeepslateGen` turns stone and dirt below y 22 into deepslate
once, when the chunk populates. Blocks written into the chunk later, from the population of other chunks, stay as written, except
where a stone-targeted generator overwrote deepslate: `BlockDeepslate.isReplaceableOreGen` records those
positions in `deepslateRedoCache`, and the next `generate` call in the dimension replays them. At save, 0 to 101
recorded positions were still waiting for a replay.

Deepslate differences, rows against spiral, radius 16, before the fix, all pairs folded:

| seed | deepslate↔gravel | deepslate↔air or still water | deepslate↔tuff | deepslate↔stone |
|---|---:|---:|---:|---:|
| 42 | 14,179 | 0 | 2,107 | 1,049 |
| 8218033039576139462 | 9,021 | 102,969 | 1,221 | 1,048 |
| 8675309 | 21,897 | 39 | 2,615 | 1,458 |
| -1297854885530077460 | 8,363 | 4 | 1,015 | 393 |
| 1234567890 | 6,831 | 8,437 | 1,251 | 391 |

Most of this is not the deepslate pass. Deepslate↔gravel is the dirt and gravel pockets, which also differ
above the band (gravel↔stone 6,643 to 29,412, dirt↔stone 13,917 to 53,007 blocks per seed). Deepslate↔air and
water is caves or lakes. In one deepslate↔stone cluster on -1297854885530077460, (-202..-188, 14..21,
171..184), the box has a lava lake (115 lava blocks): `WorldGenLakes` lines a lava lake with stone, and a
lining written after the chunk's deepslate pass stays stone.

A fix would run each chunk's deepslate pass once every chunk whose population can write into the chunk has populated. Such a pass changes when ores and tuff meet deepslate, so a deepslate fix is not part of this branch.

## Not fixed

- **Route differences outside these three systems.** At radius 16 the fix jar (md5 `9908828b`) still differs by
  110,750 to 590,760 blocks per seed between walks: leaves and logs, BiomesOPlenty foliage, dirt and gravel pockets, GT ore
  host stone, and on 8218033039576139462 caves or lakes. At radius 12 on -777 the differences are all in chunks
  outside the spawn preload (x 5 and up, z 12 and up). The 0.15.0 measurements at radius 8 were mostly inside
  the preload, which is generated before the walk and is the same on both walks.
- **Fluid and gravel ticks.** 25,332 gravel and 2,856 lava ticks were pending at save on -777 `rows` at radius
  12. In a played world, gravel over a cave falls when the chunk of the gravel is ticked.

## Launch pairs and boots

Final jar (fix md5 `b347497c`, probe md5 `2a255cab`), cold `scripts/run-probe.sh`, order `rows`:

| run | result |
|---|---|
| 2.9.0 `RWG2_CONTINENTS`, -777, radius 12, two JVMs | 0 differing blocks |
| 2.9.0 `RWG2_CONTINENTS`, 8675309, radius 12, two JVMs | 13 differing blocks, all BiomesOPlenty foliage↔air |
| 2.9.0 `rwg`, -777, radius 4 | boots and generates, 0 mixin errors, `OilGenPinMixin` and `GtStonePinMixin` selected |
| 2.8.4 `rwg`, -777, radius 4 | boots and generates, 0 mixin errors, `OilGenPinMixin` selected, `gtStoneShape.unsupported` logged |

The boot log of the CRIU image of the same jar, with the three trace flags, has 0 mixin errors. The jar with the requester-column stone rule
(fix md5 `9908828b`) differs from this jar only in the bodies of `GtStonePinMixin` and `StonePin`, not in which mixins
load. That jar was checked on six CRIU images of 2.9.0 `RWG2_CONTINENTS`, each with 0 mixin errors, and not with cold boots. Every new injector is
`require = 1`, so the boot would have stopped at a mixin that did not bind.

## Balance

Seeds 101 to 112, order `rows`, radius 16. One jar, two CRIU images: `-Dgtnhdet.oilpin=false
-Dgtnhdet.stonepin=false` against the default. Deposits are the `[oiltrace] built` lines, which include
deposits outside the window. Blocks are counted inside the window.

| seed | deposits off | deposits on | oil blocks off | oil blocks on | GT stone blocks off | GT stone blocks on |
|---|---:|---:|---:|---:|---:|---:|
| 101 | 5 | 6 | 14,740 | 21,033 | 240,212 | 304,384 |
| 102 | 2 | 4 | 8,271 | 13,396 | 222,465 | 255,855 |
| 103 | 5 | 12 | 10,320 | 54,324 | 341,081 | 413,168 |
| 104 | 4 | 1 | 11,914 | 0 | 191,313 | 241,267 |
| 105 | 2 | 7 | 6,352 | 23,852 | 161,258 | 213,185 |
| 106 | 3 | 2 | 0 | 8,437 | 270,210 | 333,742 |
| 107 | 5 | 6 | 8,830 | 22,203 | 217,613 | 275,608 |
| 108 | 3 | 0 | 10,557 | 0 | 200,922 | 251,195 |
| 109 | 3 | 7 | 11,105 | 22,579 | 260,224 | 330,673 |
| 110 | 9 | 4 | 31,474 | 9,778 | 294,288 | 358,276 |
| 111 | 7 | 3 | 29,204 | 6,448 | 272,072 | 325,968 |
| 112 | 3 | 6 | 13,055 | 32,978 | 353,925 | 408,320 |
| total | 51 | 58 | 155,822 | 215,028 | 3,025,583 | 3,711,641 |

The GT stone columns of this table are from the centre-column rule, the first version of the fix: +22.7%, higher on
12 of 12 seeds. With that rule the probe runs at one column. In stock, the probe runs at the column of every
requester until a probe reads air. On 42 at radius 16, 1,506 of 2,516 live seeds were killed on stock, and 1,245 with the centre-column rule.

### GT stone rules

Seeds 101 to 112, order `rows`, radius 16, one jar (fix md5 `9908828b`), oil fix off in every arm
(`-Dgtnhdet.oilpin=false`). GT stone blocks inside the window. The change is the sum over seeds against the sum for
stock. The interval is a 95% bootstrap over seeds (10,000 resamples).

| rule | flags | GT stone blocks | change | 95% interval | per seed |
|---|---|---:|---:|---|---|
| stock | `stonepin=false` | 3,025,574 | | | |
| centre column, pocket rule | `stoneprobe=centre` | 3,713,942 | +22.8% | +20.1% to +25.5% | +14.8% to +32.4% |
| centre column, no pocket rule | `stoneprobe=centre stonepockets=false` | 3,383,511 | +11.8% | +9.8% to +14.1% | +5.0% to +21.0% |
| requester columns, pocket rule (default) | | 2,867,587 | -5.2% | -8.6% to -1.4% | -14.9% to +8.5% |
| requester columns, no pocket rule | `stonepockets=false` | 2,614,399 | -13.6% | -16.5% to -10.4% | -22.9% to -4.2% |

With the pocket rule, the count is 8 to 11 points higher under both probe rules. On stock, a blob is killed at the first requester
whose probe reads air in the live world, and the parts placed for earlier requesters stay. Under the requester-column rule, the
whole blob is killed when any requester column is air in the virgin terrain. Without the pocket rule, the pockets inside a
blob depend on chunk order. The stock arm here has 9 GT stone blocks fewer than the stock arm of the table above
(3,025,574 against 3,025,583), on the same seeds and flags with a different jar build. The cause was not traced.

**Oil: about 5% more oil per deposit. The deposit count is unchanged in expectation.** In the 12-seed table above, the two oil changes are mixed with chance in which deposits exist, and the oil difference there is not significant
(paired per-seed t = 0.89). The candidate position is uniform over the chunk with and without the fix, and the spawn
roll and the radius use the same formula, so the position fix changes which deposits exist but not how many are
expected. To measure the sphere change alone, `-Dgtnhdet.oilshape=false` keeps the position fix and restores the
live reads and the direct writes. Both arms then have the same deposits at the same centres and radii.

Seeds 201 to 240, order `rows`, radius 16, one jar (fix md5 `0cee3464`), oil blocks inside the window:

| | `oilshape=false` | default |
|---|---:|---:|
| deposits | 200 | 200 |
| sphere and spout writes, 200 matched deposits | 721,540 | 757,337 (+5.0%) |
| saved oil blocks, 40 seeds | 595,851 | 625,219 (+4.9%) |
| per-seed difference | | mean +734, sd 690, paired t = 6.7, higher on 38 of 40 seeds |

The median increase per deposit is 2.2% to 5.3% in every radius from 8 to 15. Gravel pockets, lakes and dungeons
next to a sphere are not in the virgin terrain that the checks read, and routed oil is written after the decoration of the target chunk, so a sphere gains blocks. Seeds 224 and 236 have less oil with the change, by 23 and 523 blocks. The cause for those 2 seeds was not traced.

## Reproducing

```sh
# image with the traces; PROBE_EXTRA_ARGS is baked into every restore
PROBE_EXTRA_ARGS="-Djava.awt.headless=true -Dgtnhdet.oiltrace=true -Dgtnhdet.stonetrace=true -Dgtnhdet.deepslatetrace=true" \
  env -u DISPLAY -u WAYLAND_DISPLAY scripts/criu-harness.sh <server> <images> checkpoint
tools/pairs.sh <images> <out> 16 42 8675309
# oil sphere change alone: one image with -Dgtnhdet.oilshape=false, one without, same seeds, then
uv run --no-project python -I tools/oilpaired.py 16 <out-shape-off> <out-shape-on>
uv run --no-project python -I tools/attrib.py <out>/42-rows/World <out>/42-spiral/World 16
uv run --no-project python -I tools/oilcand.py <out>/42-rows <out>/42-spiral
uv run --no-project python -I tools/stoneseeds.py <out>/42-rows <out>/42-spiral
# GT stone rules: five images, 12 seeds each, then rows against spiral with the default jar
tools/stonesplit.sh
uv run --no-project python -I tools/stonesplit.py 16 <split-off> <split-centre-pk> <split-centre-nopk> <split-any-pk> <split-any-nopk>
```

`-Dgtnhdet.oilpin=false` and `-Dgtnhdet.stonepin=false` restore stock for an A/B on one jar.
