# gtnh-determinism

Speedrun mod for GT: New Horizons 2.8.4, 2.9.0 and 2.9.2. Makes worldgen deterministic based on seed, except for
the blocks under [Known remaining nondeterminism](#known-remaining-nondeterminism).

Discord: https://discord.gg/PbMWTcnZgC

![Four cold boots of one seed on GTNH 2.9.0-beta-3, cropped to five fixed windows. Rows 1-2 are
stock, rows 3-4 have the jar installed. Red marks every surface column that differs from the row
directly above.](docs/img/launch-variance.png)

(Note: structures are forced above to make for a nice splash photo.)

## The fix jar

**Grab the latest `gtnhdeterminism` jar from [Releases](../../releases) and drop it into `mods/` of a stock
GTNH instance.**

| Pack | World type | Status |
|---|---|---|
| 2.8.4 | `rwg` | Rows vs spiral, radius 8, 4 seeds: 1, 2, 72 and 0 differing blocks. Launch pair: 1 |
| 2.9.0 | `RWG2_CONTINENTS` (the 2.9.0 default) | Rows vs spiral, radius 8, 4 seeds: 0, 388, 0 and 18 (stock on the first seed: 158,785). Launch pair: 0 |
| 2.9.0 | `rwg` | Rows vs spiral, radius 8, 4 seeds: 133, 0, 839 and 172. Launch pair: 23 |
| 2.9.2 | `RWG2_CONTINENTS` (the 2.9.2 default) | Rows vs spiral, radius 16 around chunk (0, 0), 5 seeds: 290,509, 598,751, 319,521, 156,713 and 83,848 (2.9.0: 290,083, 590,760, 319,410, 166,052 and 110,750). Launch pair: 0 |
| 2.9.2 | `rwg` | Launch pair: 7 |

Dungeon rooms and chest contents were identical in every pair. The kinds of the remaining blocks are under
[Known remaining nondeterminism](#known-remaining-nondeterminism).

Evidence: [results/2026-10-31-rwg2-continents](results/2026-10-31-rwg2-continents/README.md),
[results/2026-11-30-gtnh-2.9.2](results/2026-11-30-gtnh-2.9.2/README.md).

Older packs, 2.9.0 betas and RCs are not supported. On GT 5.09.52.31 to 5.09.54.01 (2.9.0-beta-1) the jar
logs a warning and leaves ore veins unfixed.

2.9.0 ships two terrain mods. RWG alpha-1.5.3 is the `rwg` world type of earlier packs. Up to
alpha-1.5.2, RWG put a biome in the climate category that a mod declared and in every later category.
alpha-1.5.3 fixes that for new worlds, so a new `rwg` world has different biomes from a 2.8.4 world with
the same seed. Realistic-World-Gen-2 (RWG2) adds `RWG2` and
`RWG2_CONTINENTS`, which has oceans between continents. In 2.9.0, singleplayer world creation defaults to
`RWG2_CONTINENTS`.

| Target | What was wrong | What the jar fixes |
|---|---|---|
| Forge/FML | Village building handlers iterate in per-launch HashMap order | Village layouts (smeltery/blacksmith presence) identical per seed |
| Forge/FML (generator order) | Generators of one weight (19 of the 30 on 2.9.2) ran in an order that differed per launch | Generators of one weight run in class-name order. Cold boot vs cold boot, radius 8, five seeds on 2.9.2: 0 differing chunks (0.17: up to 2 of 289). `-Dprobe.gencensus=<file>` of the probe jar writes the order to a file |
| Forge/FML (chest loot) | Loot tables are rewritten when the first world starts, so only the first world per client session rolled pristine loot. The reset also left roll counts mutated (`villageBlacksmith` drew 4-11 from a 3-9 table) | Tables fully reset (items, min, max) before every world start |
| Forge/FML (spawn-preload split) | A cold boot fills spawn-region chests before TooMuchLoot rewrites the tables, so the 25×25-chunk preload used a different table from the rest of the world (10 categories differed) | TooMuchLoot applied before the first chunk exists, so the whole world uses one table, in singleplayer and on a dedicated server. Spawn loot differs from stock (see [Balance changes](#balance-changes)), and blocks near spawn move. The `serverAboutToStart` handler of TooMuchLoot 4.3.1 (2.9.2) loads the tables before the world loads, and `EarlyLootTables` leaves the tables to TooMuchLoot |
| Minecraft (structure chests) | Village, mineshaft, stronghold, pyramid, vanilla-dungeon and Witchery chests drew items from the chunk's shared populate `Random`, so contents depended on whatever consumed draws earlier in that chunk | Contents derived from the structure piece and the chest's position in it. Stock draws are still made, so **zero blocks move**; pool, weights and roll range unchanged |
| Witchery | Clock-seeded `world.rand`; structure *type* picked by shuffling a shared list in place per chunk; wicker-man spawner rolled off `world.rand` | Covens, wicker men, shacks, goblin huts — position, type, and spawner seed-stable |
| Witchery (village walls) | Walls were built by a hidden tile entity 40+ ticks after generation, probing whatever terrain existed at that moment — shape depended on route and timing, and idle worlds could skip walls entirely | Walls build during generation from virgin-terrain heights, sliced per chunk: shape, gates, and guard posts seed-stable |
| Thaumcraft | Terrain-gated draw skew, `world.rand` barrow loot, first-chunk-wins bonus nodes, maze gen on a racing thread | Nodes, totems, barrows + loot seed-stable |
| Thaumcraft (eldritch rings) | Obelisk presence was a population-order lottery — earlier rings suppressed up to 25 later candidates per window | One seed-pure site per 25×25-chunk region at stock density; spawner/banners deterministic |
| Thaumcraft (hilltop stone circles) | Existence read live blocks, so a circle appeared or vanished with chunk load order (12 circles `rows` vs 14 `spiral`) | Anchor and probes read virgin terrain. 24 of 24 seeds route-identical |
| Thaumcraft (barrows) | Same live-read defect as hilltop circles (5 barrows `rows` vs 2 `spiral`) | Virgin-terrain anchor and probes. 24 of 24 seeds route-identical |
| Minecraft (vanilla dungeons) | Room existence depended on chunk load order through the attempt coordinates, a cross-chunk placement scan and the room-size draws (84 rooms `rows` vs 85 `spiral`) | Attempt coordinates forked per chunk; scan and size evaluated on virgin terrain. 24 of 24 seeds route-identical |
| Thaumcraft (loot amulet) | Vis Amulet charge rolled from a wall-clock `Random` at mod init, so it changed every launch | Charge derived from world seed + chest position + slot. Which item a loot bag gives is still rolled when the bag is opened |
| GregTech (ore veins) | Vein identity was decided by whichever nearby chunk the route populated first | Decision pinned to the vein's own oreseed chunk, read from virgin terrain. Rows-vs-spiral differing veins: 0 in the Overworld, Twilight Forest and Nether (the only dimensions measured; `gtnhdet.orepin.dims`). `-Dgtnhdet.orepin=false` restores stock. Nether *decoration* is not fixed |
| Et Futurum Requiem | Deepslate band (y16-31) and cave-vine length rolled off clock-seeded `World.rand` | Derived from world seed + position. Largest source on 2.9: 192,495 → 4,847 route-differing blocks |
| Et Futurum Requiem (second world of a session) | The cache of deepslate positions to redo is static, and Et Futurum doesn't clear the cache when a world closes. The next world of the client session loaded the chunks of the previous world's positions early | Cache cleared before each world starts |
| Hodgepodge (second world of a session, 2.9.x) | Hodgepodge populates a nested chunk at once until the first server tick, and defers the nested population after the tick. The deferral was still on when the next world of the client session started, so the spawn area generated in another order | Deferral turned off before each world starts. Second save vs first save of another session, seed 42 on 2.9.2, 641 chunks around spawn: 2,655 differing blocks (without the reset: 122,961. Two first saves: 1,733) |
| Roguelike Dungeons | Position, placement and decoration read live terrain, hash-ordered sets and clock-seeded shuffles, and dungeons wrote into neighbour chunks in approach order | Position, layout, decoration and chest contents are a pure function of the seed; cross-chunk writes applied after each chunk's own decoration |
| LootGames | Puzzle-room cracked-wall/broken-lamp variants rolled off a static clock-seeded `Random` | Room cosmetics seed-stable (minigame rewards are gameplay-time and untouched) |
| RWG and RWG2 | One per-chunk `Random` for structures, lakes, dungeons, ores and decoration, with terrain-gated draws throughout; `Math.random()` big trees | Ore pass and decoration reseeded from seed and chunk; each decorator seeded from its position; big trees rolled from the seed; dungeon attempts forked per chunk. Jars up to 0.14.0 never bound the RWG decorator fixes and removed every Wood Hills big oak (see the [results](results/2026-10-31-rwg2-continents/README.md)) |
| GT New Horizons core mod (oil) | The deposit roll was seeded from a position drawn off the shared populate `Random` after every other listener, so a whole deposit existed on one chunk order only. The sphere and spout code read the live world, and the sphere's writes reached up to 4x4 chunks | Position from seed and chunk, virgin-terrain reads, writes applied at the end of each target chunk's generation. Rows vs spiral, radius 16, five seeds on 2.9.0: 0 differing oil blocks (was up to 18,195). `-Dgtnhdet.oilpin=false` restores stock. Spouts still flow after generation. Route maps are made before the flow ([results](results/2026-11-07-oil-and-stone-replacements/README.md)) |
| GregTech (stone blobs) | Each chunk near a granite/basalt/marble blob ran the blob's air probe at a different column, and after a kill no part of the blob was placed in chunks populated after the kill. Where dirt, gravel or tuff pockets and blobs overlapped, the block written first stayed | Air probe reads virgin terrain at the centre column of every chunk within reach of the blob and kills the blob if any is air, decision cache cleared per world seed, blob replaces pocket blocks on virgin stone. Rows vs spiral, radius 16, five seeds on 2.9.0: 332 to 5,184 differing GT stone blocks (was 6,815 to 26,941). 2.9.0 only. `-Dgtnhdet.stonepin=false` restores stock |
| TinkersConstruct | Slime islands sized/shaped by a clock-seeded field (`rand`/`random` shadowing bug) | Slime islands seed-stable |
| BiomesO'Plenty | Flora picked with `Math.random()` over an identity-ordered HashMap, shifting the shared decoration stream | Flora + downstream dirt/gravel patches seed-stable |
| ProjectRed | Lily colors (dye yield!) rolled clock-random at worldgen | Lily colors derived from seed+position |
| Forestry | Village bee house rolled bee species/frames/flowers off `world.rand` | Village bees seed-stable |
| Minecraft (villagers) | A two-villager building on a populate-window boundary permanently lost a villager when the far window built first | Placement tracked per villager, so every villager spawns in any order. Also covers the Forestry, Railcraft and TiC workshops |
| Minecraft (passive mobs) | Worldgen animal *species* rolled off clock-seeded `world.rand` | Species from the populate `Random`; sheep colour and ocelot kittens from world seed + spawn position |
| Minecraft (horses) | Type, coat, health, jump and speed rolled off clock-seeded `Entity.rand`, so speed could differ up to 3× between launches | All five derived from world seed + spawn position. Breeding unchanged |

### Balance changes

What a player can get compared with stock:

- **Spawn-region loot:** TooMuchLoot loot tables are meant to apply to every chunk, but on stock they
  did not reach the chunks around spawn, which generate before TooMuchLoot runs. The jar fixes this
  pre-emptively, because it is likely to be fixed upstream later. Spawn chests now use the TooMuchLoot
  tables like the rest of the world, so HungerOverhaul's 1-32 marshmallow stacks are now 1-2. The bonus
  chest is not changed.

  On 2.9.2, the `serverAboutToStart` handler of TooMuchLoot 4.3.1 loads the tables before the spawn region and the
  bonus chest generate. The jar doesn't change which table a 2.9.2 chest rolls.
- **Barrows:** about 0.5 → 1.4 per seed (+209%, p=0.0002, 24 seeds at radius 30).
- **GT stone blobs (2.9.0):** about 5% fewer black granite, red granite, marble and basalt blocks (-5.2%, 95%
  interval -8.6% to -1.4%, 12 seeds at radius 16). A blob is cancelled whole when the centre column of any chunk
  within reach of the blob is air at the blob's bottom on virgin terrain. On stock, the parts placed before
  the cancel stay. Inside a blob, dirt, gravel and tuff pockets on virgin stone are replaced by the blob
  ([results](results/2026-11-07-oil-and-stone-replacements/README.md#gt-stone-rules)).
- **Oil:** about 5% more oil per deposit (40 seeds, paired, higher on 38 of them). Deposits move with the
  re-rolled seed, and the expected number of deposits is the same as on stock.
- **Villagers:** some villages get 1 more villager than on stock. Stock lost one villager from a
  two-villager building that crosses a chunk border, depending on which side generated first.

**Adopting the jar re-rolls seeds once per jar version.** The fixes change how randomness is
derived, so a seed produces a different — now canonical — world than stock (and than earlier jar
versions). Existing saves are safe: only newly generated chunks are affected. The spawn-preload fix also
moves blocks within ~200 blocks of spawn compared with stock (28,083 blocks on one seed, including 474 GT
ore); see [docs/user-impact.md](docs/user-impact.md).

## Verification

Tested headless on real GTNH server packs with the WorldgenProbe harness in this repo. Ground truth is
the **persisted world**: region-file blocks, full tile-entity NBT including chest contents, and (probe
format 5 onward) the entity list.

- **Launch tests** — same seed, two fresh JVMs, same walk order: persisted worlds are
  **byte-identical** (primary seed: 1,184 chunks, 372,026 tile entities, zero differences).
- **Route tests** — same seed generated in different chunk orders (rows / columns / spiral):
  structures, layouts, veins, spawners and surviving chest contents identical.
- **Entity tests** — villagers, worldgen animal counts and all horse stats identical across a launch
  pair: [results/2026-08-29-villager-spawn-and-animal-determinism](results/2026-08-29-villager-spawn-and-animal-determinism/README.md).
- **Balance evidence** — a 60-seed stock-vs-fixed corpus shows vein materials, small ores, village
  pieces and Witchery counts equivalent within ±10%; a 500k-draw Monte-Carlo over the shipped loot
  tables checks rare chest items.
- **Daily build** — on `daily-2026-08-28+707`, rows-vs-spiral differing blocks drop from 371,406 to
  67,519; see [Known remaining nondeterminism](#known-remaining-nondeterminism) and
  [results/2026-08-28-daily-2.9-compatibility](results/2026-08-28-daily-2.9-compatibility/README.md).

### Known remaining nondeterminism

**The target is zero; this list is a defect backlog.** Daily build, seed `-777`, radius 6, rows vs
spiral, 0.8 jar: **67,519 differing blocks across 168 chunks**, against a launch floor of 2-6 blocks.
These are block-ID differences; counting `id:meta` gives 157,325, because GT ore meta also encodes the
host stone.

| source | blocks | note |
|---|---|---|
| decoration (grass/flowers/trees/hives) | 38,856 | Four populate-`Random` consumers move with load order: Railcraft/NHCore geodes, TiC + NHCore surface ores, Forestry wild hives and Botania flowers. [docs/populate-stream-census.md](docs/populate-stream-census.md) |
| deep dirt/gravel/stone patches | 7,574 | 97.8% is RWG `WorldGenMinable` dirt pockets; ~21,600 blocks counting knock-ons ([attribution](results/2026-09-06-dirt-gravel-attribution/README.md)) |
| GT stone-layer blobs (granite/stone) | 7,468 | Daily build, so before the stone fix. On 2.9.0, blob extent and pocket order are fixed by the jar. 2.8.4 is unchanged ([results](results/2026-11-07-oil-and-stone-replacements/README.md)) |
| sand/gravel/clay/fluid settling | 6,087 | Tick timing; includes clay and every `*↔gravel` transition |
| EtFuturum deepslate band | 4,582 | Was 192,495. 93% of the rest follows the dirt pockets |
| GT / mod ore placement | 2,952 | Per-block placement only; vein identity is exact (0 differing regions). `OreManager.setOreForWorldGen` reads the live world at every write, mostly giving the same ore in a different host stone. Over half follows the dirt pockets |

**One big tree can differ in the second world of a client session (open).** Each biome has one vanilla big-tree
generator, and `heightLimit` of the generator is set at the first tree and isn't cleared until the game closes. The
first big tree of a biome in the next world then has other branches. On 2.9.2, a second save of seed 42 after a first
save of seed 42 had one such tree, with about 770 differing blocks.

**Village Names chests are under-filled (bug).** Village Names pieces refill a chest once per chunk box
that intersects them, so on stock a chest gets 2-4 batches depending on chunk order. The jar fills each
one once, so these chests hold fewer stacks than on stock.

**Chest loot** is launch- and route-deterministic: 536 chests across 10 seeds are identical between two
JVMs, and 124 chests on `-777` are identical across `rows`, `cols` and `spiral`. Evidence:
[chest-reverification](results/2026-08-29-chest-reverification/README.md),
[position-derived-chests](results/2026-08-29-position-derived-chests/README.md),
[post-only-loot](results/2026-08-29-post-only-loot/README.md),
[chest-site-coverage](results/2026-08-29-chest-site-coverage/README.md).

**Entities** (probe format 5 onward): villagers and worldgen animal counts are launch-stable. What
remains:

| source | note |
|---|---|
| villager trade offers | Rolled off clock-seeded `Entity.rand` and a process-global shuffle, lazily on first interaction, so no generated world contains them |
| `generic.followRange` on every mob | ±5% `nextGaussian` spawn bonus; ~99% of remaining entity NBT differences |
| mod-mob variant fields | `RabbitType`, Witchery goblin `Profession`, fox `Equipment` — 45 entities on the measured seed |
| Witchery wolf/goblin conversion | A compensating `Wolf −4` / `goblin +4` on a launch pair, suggesting an event handler converting wolves off `world.rand` |
| co-located spawns | Two mobs on the same block share a position-derived roll where stock rolls independently — 5 of 95 horses on the measured seed |

**"Only NBT differs" never closes an investigation, and the category labels above are for prioritising
work, never for declaring something benign.**

## Seed search: what the stage-0 prefilter answers

Without generating a chunk, the prefilter computes chest contents exactly for:

| source | how | verified |
| --- | --- | --- |
| Roguelike dungeon chests | the mod's own generator, run against virgin terrain | 108/108, with NBT |
| Village piece chests | measured piece-to-site table, position-derived fork | 95/95, XZ exact, Y not predicted |
| Stronghold chests | ring positions are pure arithmetic; piece layouts enumerated | 26/26, with NBT |
| Witchery village chests | roll count redrawn from the chest's own position | 10/10, with NBT |
| Witchery circles and other standalone structures | the real handler, run against a scratch overlay | 5/5, with NBT |
| Mineshaft minecart chests (`-Dprobe.prefilter.mineshaft=R`) | real structure generation replayed against a scratch overlay | 531/531 contents where predicted |

It also answers village layouts, spawn point, terrain and Witchery structure cells. It does **not**
cover vanilla `WorldGenDungeons` rooms or temples.

The verified counts above are from `rwg` worlds. The probe scripts set `level-type` to `RWG2_CONTINENTS`
when RWG2 is in `mods/`, and to `rwg` otherwise. Set `LEVEL_TYPE` to override. On `RWG2_CONTINENTS`:

- the meteor analytic screen refuses to run, because its thresholds were calibrated on `rwg` terrain
- `seedsearch/rwg-analytic` is a port of `rwg` terrain and does not predict RWG2 terrain
- the other checks have not been verified against full generation yet

Limits:

- Witchery structures generate after chunk decoration, but the prefilter sees only virgin terrain, so
  a predicted Y can be one block low. Contents are unaffected.
- `ComponentVillageBookShop` writes its chest slots directly, so no hook sees it and it cannot be
  predicted.

**Deterministic** and **stage-0 computable** are different questions;
[seedsearch/README.md](seedsearch/README.md) separates them.

**Reporting a worldgen bug?** Please include the jar version, seed, and coordinates.

## Route map viewer and world bundles

The route-map viewer and per-seed world bundles (chest loot, POIs, GT veins, base rasters) live in
[gtnh-seedlib](https://github.com/OrderedSet86/gtnh-seedlib), under `routemap/` and
`worlds/<seed>/dim{0,7,-1}/`. Bundles are built from a full-generation radius-60 probe, so they include
structures the prefilter cannot predict.

## Generating a route map

One command, on Windows, macOS or Linux:

```bash
scripts/routemap.py --seed <seed> --instance <prism-instance-name>
scripts/routemap.py --list          # which GTNH instances Prism knows about
scripts/routemap.py                 # no arguments: a window instead of a CLI
```

It builds a headless server from the player's **own Prism instance** (about 13 MB of downloads instead
of the 620 MB server pack), so the bundle matches the mod set the player loads, and it works for daily
and beta packs. Bundles land in `<instance>/routemap/<seed>/`. The assembled server (~550 MB) is deleted
afterwards unless `--keep-server` is passed; nothing else in the instance is written to.

One seed makes unrelated terrain under `RWG` and `RWG2_CONTINENTS`, so the map must use the world type
of the player's world. The default is the instance's default world type, from
`config/defaultworldgenerator.cfg`: `RWG2_CONTINENTS` on 2.9.0, `RWG` on earlier packs. To choose another
world type, use the World type list in the window, answer the question at the console (asked when the
instance allows more than one type), or pass `--level-type`. A finished map is reused only for the same
pack and world type.

- `scripts/routemap-bootstrap.py` — Prism discovery, JRE selection, server assembly. Drops only
  client-side mods, which abort a headless boot.
- `scripts/make-routemap.py` — the driver: one cold boot per dimension, then the prefilter, the CSV
  exports and `build_world_bundle.py`.
- `scripts/build-routemap-zip.py` — builds the Windows distributable around python.org's embeddable
  Python rather than PyInstaller, whose packed binaries antivirus tools flag.

The driver fails loudly on a degraded run: low palette coverage, empty region files, an empty loot
table, or trace lines missing from the run log.

## Repo layout

- `fix-build/` — source of the fix jar (mod id `gtnhdeterminism`)
- `qol-build/` — **GTNH Speedrun QoL** (mod id `gtnhspeedrunqol`), a separate client-side jar that fixes
  interface friction only. It never changes what the game simulates, so install it with or without the fix jar.
- `probe-build/` — **WorldgenProbe**, the headless determinism tester (inert without `-Dprobe.*` flags)
- `scripts/` — verification + evidence tooling (see below)
- `docs/populate-stream-census.md` — every consumer of the chunk populate `Random` in this pack, in
  dispatch order, with a per-consumer verdict on whether it can move with chunk load order
- `forks/` — mod forks carrying the same fixes at source level for upstream PRs (branch `determinism-fixes`)
- `docs/` — audit report, fix list, user-impact notes
- `jars/` — staging area for testing builds (releases are built by CI from tags)

## Headless verification harness

Quick pair test (fresh JVM per run = launch test):

```bash
PROBE_JAVA=/path/to/java17 scripts/run-probe.sh <server-dir> <seed> rows a.json 8
PROBE_JAVA=/path/to/java17 scripts/run-probe.sh <server-dir> <seed> rows b.json 8
scripts/diff-probe.py a.json b.json      # expect IDENTICAL
```

Walk orders `rows|cols|rows-reverse|spiral` test chunk-order dependence. For structures that span
chunks (dungeons!), live hashes can miss late writes — compare persisted worlds instead: submit a
`save=true` job, then `scripts/diff-region-blocks.py` / `scripts/diff-region-tes.py` on the two
world dirs. That is the ground truth this project's claims rest on.

Batch tooling (boot the 200-mod pack once, then ~10 s per world):

- `scripts/probe-queue.sh start|submit|wait|stop` — warm queue daemon (multi-seed, search reports,
  save jobs, Monte-Carlo loot jobs)
- `scripts/probe-farm.sh` — N hardlink-cloned server instances with a shared job queue
- `scripts/seed-search.sh` + `scripts/searchlib.py` — seed search over biomes/water/clay/chests/ores;
  corpora live in [gtnh-seedlib](https://github.com/OrderedSet86/gtnh-seedlib)
- `scripts/effects-ab.sh` + `scripts/effects-report.py` + `scripts/balance-report.py` — stock-vs-fixed
  effects and balance-equivalence evidence

All probe scripts need `PROBE_JAVA` pointed at a Java 17-21 runtime (the pack's supported range).

## License

Code written for this repository is under [LGPL-3.0](COPYING.LESSER). LGPL-3.0 refers to the text of
[GPL-3.0](COPYING). These parts have another license:

- `gtnhdeterminism-*.jar` is under GPL-3.0, because four classes in `fix-build/` are adapted from GPL-3.0 mods:
  `DungeonMixin`, `WorldEditorMixin`, and `TreasureManagerMixin` from Roguelike Dungeons, and
  `Rwg2VillageWaterMixin` from RWG2. Each of the four classes has a GPL-3.0 line at the top of the file.
- `probe-build/` and `worldgenprobe-*.jar` are under GPL-3.0. Two of the mixins reproduce methods of RWG.
- `seedsearch/rwg-analytic/` is under [GPL-3.0](seedsearch/rwg-analytic/COPYING). `src/rwg` has classes of RWG.
- The build files in each `*-build/` folder come from the GTNH mod template. The template's MIT license is in
  `LICENSE-ExampleMod`.
- The fix jar and the probe jar include classes of JvmDowngrader. JvmDowngrader is under LGPL-2.1.
