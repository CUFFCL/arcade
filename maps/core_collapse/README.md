# Containment Cell Omega

*Containment is failing. The core knows.*

![Cut-away view](preview.png) ![Exterior](exterior.png)

| | |
|---|---|
| Game | Core Collapse (`core_collapse`) |
| Theme | Dark sci-fi reactor containment: obsidian, blackstone, crying obsidian, red warning bands, orange light-rings |
| Schematic | `core_collapse_01.schem` |
| Size | 53 × 34 × 53 (x × y × z) |
| Playable region | 37 × 13 × 37 |
| Players | 2-40 |
| Enclosure | Fully enclosed circular chamber with a vaulted dome |

## The arena

A perfectly round 37-block floor of dark deepslate tiles with a flush glass ring every four blocks - each ring lights up orange from below, so a wave's progress is readable at a glance. The core floats over an obsidian emitter plate in the centre. Twelve capacitor bays line the containment wall between red-banded ribs; a spectator walkway circles above them, and under the dome a caged reactor housing of purple glass and a sea-lantern heart hangs on chains - the part that is going to go wrong.

## Gameplay notes

- The floor is perfectly flat and unbroken from the centre to radius 18: no step, slab or stair for a shockwave or a jump to catch on.
- Rings every 4 blocks (r = 6, 10, 14, 17) give constant distance cues; radial seams are the same height as the floor.
- The core (radius 2.5) floats at y+1.6 over the emitter plate; the reactor housing is 14+ blocks up and never in the way.
- Walls and bays begin at radius 22, four blocks outside the lip, so nobody can hide in a recess.

## Setup

![Plan](plan.png)

The plan shows the playable region (white frame), the centre (cross), the spectator spawn (cyan diamond) and the game data. All coordinates in [`setup.yml`](setup.yml) are relative to the paste origin (the arena centre at feet height).

- Floor radius: 18 (`options.floor-radius`).
- Centre: the sea lantern in the middle of the emitter plate.
- Spectator spawn: the walkway on the north side.

## Paste and register

1. Stand where the arena centre should be (in a void world such as `arcade`), then:
   `//schem load core_collapse_01.schem` (with the `.schem` extension) and `//paste` (WorldEdit 7.2+ or FAWE; copy the file to `plugins/WorldEdit/schematics/` or `plugins/FastAsyncWorldEdit/schematics/`).
2. `python maps/tools/place.py core_collapse <world> <x> <y> <z>` with the block you stood on when pasting (your feet position) prints the `arenas.yml` entry; add it while the server is stopped. Or walk through `/minigame setup create` with the coordinates from `setup.yml`.
3. `/minigame setup validate core_collapse_01`.
