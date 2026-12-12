# The Hollow Choir

*Three floors of an older world, held up by memory alone.*

![Cut-away view](preview.png) ![Exterior](exterior.png)

| | |
|---|---|
| Game | Hexfall (`hexfall`) |
| Theme | Ancient floating ruin over the void: calcite, prismarine, deepslate, glowing runes, soul lanterns |
| Schematic | `hexfall_01.schem` |
| Size | 41 × 45 × 41 (x × y × z) |
| Playable region | 23 × 28 × 23 |
| Players | 2-40 |
| Enclosure | Open void, framed by broken pillars and an arch |

## The arena

Three cross-shaped floors hang eight blocks apart over nothing. Each has its own stone so you always know where you are: a pale calcite floor with quartz runes on top, a deep teal prismarine floor in the middle and a polished deepslate floor with amethyst runes at the bottom - all in sharp contrast to the red terracotta tiles crack into. Four broken pillars rise through the empty corners of the cross, a fallen arch spans the top with soul lanterns on chains, and rubble islands drift around the ruin.

## Gameplay notes

- Each floor is one block thick and made of two full rectangles (23×15 and 15×23): every block is a tile, with no air inside a region, as Hexfall expects.
- Eight blocks between floors: a clean drop with time to look down and pick a landing spot.
- The pillars and arch stand outside the floors; nothing blocks the drop between layers.
- Players are out three blocks below the bottom floor.

## Setup

![Plan](plan.png)

The plan shows the playable region (white frame), the centre (cross), the spectator spawn (cyan diamond) and the game data. All coordinates in [`setup.yml`](setup.yml) are relative to the paste origin (the arena centre at feet height).

- Floor layers: the six regions in `setup.yml` (two per floor; Hexfall allows up to eight).
- Centre: the sea lantern rune in the middle of the top floor (players spawn on the top floor).
- Spectator spawn: the balcony north of the top floor.

## Paste and register

1. Stand where the arena centre should be (in a void world such as `arcade`), then:
   `//schem load hexfall_01.schem` (with the `.schem` extension) and `//paste` (WorldEdit 7.2+ or FAWE; copy the file to `plugins/WorldEdit/schematics/` or `plugins/FastAsyncWorldEdit/schematics/`).
2. `python maps/tools/place.py hexfall <world> <x> <y> <z>` with the block you stood on when pasting (your feet position) prints the `arenas.yml` entry; add it while the server is stopped. Or walk through `/minigame setup create` with the coordinates from `setup.yml`.
3. `/minigame setup validate hexfall_01`.
