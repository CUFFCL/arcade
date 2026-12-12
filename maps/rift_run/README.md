# The Seam Chamber

*Reality has a join. This is where it shows.*

![Cut-away view](preview.png) ![Exterior](exterior.png)

| | |
|---|---|
| Game | Rift Run (`rift_run`) |
| Theme | Interdimensional portal chamber: purpur, amethyst, obsidian, crying obsidian, cyan and magenta glass |
| Schematic | `rift_run_01.schem` |
| Size | 47 × 28 × 47 (x × y × z) |
| Playable region | 33 × 17 × 33 |
| Players | 2-30 |
| Enclosure | Fully enclosed round chamber under a dome |

## The arena

A round hall of purpur pillars and amethyst bands, with cyan light behind tinted glass bays. The floor is dark tile cut by crying-obsidian and amethyst rings, with twelve identical neutral pads: four on the inner ring and eight on the outer. The rifts the game conjures are the only colour on the floor, so each reads instantly. On the north wall a vertical ring of crying obsidian stands behind the spectator ledge, and the dome closes in ribs on a glowing seam overhead.

## Gameplay notes

- Twelve rift slots, all at least 7 blocks apart (the validator requires more than the rift size plus a gap), so rifts never overlap even when they move between slots.
- Inner ring (4 slots) and outer ring (8) give both short hops and long runs; every outer slot is within one turn of two inner slots.
- The floor is clear and flat: nothing to hide a rift or block a path.
- Pads are neutral dark with lit corners - the plugin's coloured glass discs always contrast.

## Setup

![Plan](plan.png)

The plan shows the playable region (white frame), the centre (cross), the spectator spawn (cyan diamond) and the game data. All coordinates in [`setup.yml`](setup.yml) are relative to the paste origin (the arena centre at feet height).

- Rift slots: the twelve points in `setup.yml` (Rift Run allows 4-24).
- Centre: the sea lantern at the middle of the purpur disc.
- Spectator spawn: the ledge in front of the north ring.

## Paste and register

1. Stand where the arena centre should be (in a void world such as `arcade`), then:
   `//schem load rift_run_01.schem` (with the `.schem` extension) and `//paste` (WorldEdit 7.2+ or FAWE; copy the file to `plugins/WorldEdit/schematics/` or `plugins/FastAsyncWorldEdit/schematics/`).
2. `python maps/tools/place.py rift_run <world> <x> <y> <z>` with the block you stood on when pasting (your feet position) prints the `arenas.yml` entry; add it while the server is stopped. Or walk through `/minigame setup create` with the coordinates from `setup.yml`.
3. `/minigame setup validate rift_run_01`.
