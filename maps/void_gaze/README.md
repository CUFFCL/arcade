# The Unblinking Sanctum

*It opens. It looks. It does not forgive.*

![Cut-away view](preview.png) ![Exterior](exterior.png)

| | |
|---|---|
| Game | Void Gaze (`void_gaze`) |
| Theme | Forbidden eye temple: obsidian, deepslate, crying obsidian, amethyst, soul-lantern light, purple glass |
| Schematic | `void_gaze_01.schem` |
| Size | 43 × 25 × 43 (x × y × z) |
| Playable region | 31 × 17 × 31 |
| Players | 2-30 |
| Enclosure | Fully enclosed vaulted temple |

## The arena

A 31×31 temple floor of dark tiles with violet sigils inlaid around a glowing core, under a ribbed vault. Gothic bays of purple glass line the walls and the north wall carries the great eye: a calcite eye with an amethyst iris and a black pupil. The real eye hangs eight blocks above the centre, held in a halo of crying obsidian on chains. Four tapering obelisks stand at the diagonals, four shield walls with a window slit guard the cardinal lanes and eight thin pillars ring the middle.

## Gameplay notes

- Three tiers of cover, all at least four blocks high: obelisks (big, hard), shield walls (medium, with a window to risk a look) and thin pillars (peek-or-die).
- Open lanes along the axes and diagonals: any player can run to the next cover in a few seconds.
- The eye (y+8) has clear space around it: the halo sits above it at y+11 and the hanging crystals end at y+9 on chains at radius 3.5, so no sightline to the floor is ever blocked by the decoration (checked in the map validator).
- Cover is symmetrical, so no corner is safer than any other.

## Setup

![Plan](plan.png)

The plan shows the playable region (white frame), the centre (cross), the spectator spawn (cyan diamond) and the game data. All coordinates in [`setup.yml`](setup.yml) are relative to the paste origin (the arena centre at feet height).

- Eye position: 8 blocks above the centre (`points.eye`).
- Centre: the sea lantern at the middle of the sigil.
- Spectator spawn: the balcony on the north wall, under the great eye.

## Paste and register

1. Stand where the arena centre should be (in a void world such as `arcade`), then:
   `//schem load void_gaze_01.schem` (with the `.schem` extension) and `//paste` (WorldEdit 7.2+ or FAWE; copy the file to `plugins/WorldEdit/schematics/` or `plugins/FastAsyncWorldEdit/schematics/`).
2. `python maps/tools/place.py void_gaze <world> <x> <y> <z>` with the block you stood on when pasting (your feet position) prints the `arenas.yml` entry; add it while the server is stopped. Or walk through `/minigame setup create` with the coordinates from `setup.yml`.
3. `/minigame setup validate void_gaze_01`.
