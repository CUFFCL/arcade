# Arcade maps

Eleven arenas, one per game, built block by block by a generator (`maps/tools/mapgen`) and exported as
Sponge schematics (`.schem`, version 2, Minecraft 1.21.11) for WorldEdit 7.2+ / FastAsyncWorldEdit.

| # | Map | Game | Theme | Size (x × y × z) | Schematic |
|---|---|---|---|---|---|
| 1 | [The Crucible](hot_potato/README.md) | Hot Potato | Underground magma furnace | 35 × 27 × 35 | [`hot_potato_01.schem`](hot_potato/hot_potato_01.schem) |
| 2 | [The Ion Dome](blastball/README.md) | Balley | Neon cyber reactor | 43 × 26 × 43 | [`blastball_01.schem`](blastball/blastball_01.schem) |
| 3 | [Prism Lab 03](pulse_tiles/README.md) | Pulse Tiles | High-tech colour test chamber | 37 × 32 × 43 | [`pulse_tiles_01.schem`](pulse_tiles/pulse_tiles_01.schem) |
| 4 | [The Hollow Choir](hexfall/README.md) | Hexfall | Ancient floating ruin over the void | 41 × 45 × 41 | [`hexfall_01.schem`](hexfall/hexfall_01.schem) |
| 5 | [Generator Hall 7](beacon_blitz/README.md) | Beacon Blitz | Abandoned power station | 53 × 24 × 45 | [`beacon_blitz_01.schem`](beacon_blitz/beacon_blitz_01.schem) |
| 6 | [Containment Cell Omega](core_collapse/README.md) | Core Collapse | Dark sci-fi reactor containment | 53 × 34 × 53 | [`core_collapse_01.schem`](core_collapse/core_collapse_01.schem) |
| 7 | [The Last Observatory](meteor_panic/README.md) | Meteor Panic | Doomsday observatory on a shattered sky platform | 49 × 41 × 49 | [`meteor_panic_01.schem`](meteor_panic/meteor_panic_01.schem) |
| 8 | [The Command Theatre](simon_says/README.md) | Simon Says | Sinister theatre hall | 45 × 23 × 45 | [`simon_says_01.schem`](simon_says/simon_says_01.schem) |
| 9 | [The Unblinking Sanctum](void_gaze/README.md) | Void Gaze | Forbidden eye temple | 43 × 25 × 43 | [`void_gaze_01.schem`](void_gaze/void_gaze_01.schem) |
| 10 | [The Seam Chamber](rift_run/README.md) | Rift Run | Interdimensional portal chamber | 47 × 28 × 47 | [`rift_run_01.schem`](rift_run/rift_run_01.schem) |
| 11 | [The Chrono Vault](time_bomb/README.md) | Time Bomb | Time vault | 43 × 24 × 43 | [`time_bomb_01.schem`](time_bomb/time_bomb_01.schem) |

Each folder holds `<id>.schem`, `README.md` (concept and gameplay notes), `setup.yml` (every coordinate
Arcade needs) and previews (`preview.png` cut-away, `exterior.png`, `plan.png` gameplay plan).

## Paste and register a map

1. Stand where the arena centre should be (feet height) in the arena world - a void world is best - and run
   `//schem load <id>.schem` (with the extension) then `//paste` (copy the `.schem` into `plugins/WorldEdit/schematics/` or
   `plugins/FastAsyncWorldEdit/schematics/` first). Do **not** use `-o`: the schematic's own origin is the arena centre.
2. Register the arena. Either walk through `/minigame setup create <game> <id>` using the coordinates in the
   map's `setup.yml`, or, with the server **stopped**, generate the `arenas.yml` entry from the block you
   pasted on:

   ```
   python maps/tools/place.py <folder> <world> <x> <y> <z> [--write plugins/Arcade/arenas.yml]
   ```

   `(x, y, z)` is the block you stood on (the arena centre at feet height; the floor is at `y - 1`). Without
   `--write` it only prints the entry.
3. `/minigame setup validate <id>`, then `/minigame setup test <id>`.

Several copies of one map are fine: paste each in its own place and register each under its own id.

## Tools

| Command | What it does |
|---|---|
| `python maps/tools/mapgen/generate.py [folder]` | Rebuilds the maps, schematics, setup files, READMEs and previews. The output is byte-identical for the same source. Needs Python 3 with `numpy` and `Pillow`. |
| `python maps/tools/validate.py` | Reads the `.schem` files back from disk (no generator state) and checks the format, block-state syntax and every promise in `setup.yml`. |
| `python maps/tools/place.py ...` | Prints / appends the `arenas.yml` entry for a pasted map. |

## Design rules every map follows

- **Gameplay before decoration.** Playable floors are flat and unobstructed; decoration is flush with the floor,
  outside the playable region or above head height. The generator checks a clear play volume for the flat arenas.
- **Readable against the game's own colours.** Floors are dark or neutral so the colours the games draw
  (red markers, coloured rifts, glowing players) stand out.
- **Stable under block updates.** A paste is block-updated (WorldEdit does it, and so does the first neighbouring
  change), so the generator refuses blocks that would pop off or change by themselves: unsupported lanterns,
  candles, crystals and rods, lit redstone lamps, budding amethyst and unwaxed copper. It also writes fence,
  pane and wall shapes exactly as the server computes them. Both `mapgen` and `validate.py` run these rules.
- **No block entities, no redstone.** The only fluid is the lava of Hot Potato's four furnace niches, sealed
  behind nether brick and iron bars outside the curb (it flows inside its niche only); light comes from sea
  lanterns, shroomlights, froglights and lanterns. A map is 2-30k blocks of plain blocks and loads instantly.
- **Symmetric where fairness needs it** (Void Gaze exposure is balanced across quadrants and checked).

## Limitations

- Previews are my own isometric renders (block colours are approximations); they are not Minecraft screenshots.
- Not yet looked at by a person in a real client: lighting, mood and how the maps feel in first person need a human eye.
- Verified with WorldEdit 7.4.2 on Paper 1.21.11: `//schem load` and `//paste` of every map equals the reference
  paste block for block (the only difference is Hot Potato's lava, which falls inside its sealed niches once
  block-updated). FAWE uses the same reader but was not run.
- **WorldEdit 7.4.x needs the file extension**: `//schem load hot_potato_01.schem`, not `hot_potato_01`.
- Block states are written for 1.21.11; older versions will refuse some blocks (copper grates, chains, ...).
