# The Ion Dome

*A reactor dome built to contain one thing: the ball.*

![Cut-away view](preview.png) ![Exterior](exterior.png)

| | |
|---|---|
| Game | Balley (`balley`) |
| Theme | Neon cyber reactor: matte black floor, cyan and magenta light-lines, black glass dome, hanging energy core |
| Schematic | `blastball_01.schem` |
| Size | 43 × 26 × 43 (x × y × z) |
| Playable region | 31 × 15 × 31 |
| Players | 2-24 |
| Enclosure | Enclosed glass dome |

## The arena

A matte black disc 31 blocks across, cut by two cyan rings and eight magenta spokes that glow from below. The ball appears over the pale centre plate. A two-block glass ring holds players in without hiding anything, and a black glass dome with alternating ribs closes overhead. The energy core - a lantern sphere in amethyst and glass - hangs 15 blocks up from the apex, well clear of the ball, while neon pylons stand behind the glass.

## Gameplay notes

- Nothing stands on the floor: every deflection has a clean sightline, and the black floor makes the red-glowing ball and the red glow of its target pop.
- The light-lines are flush glass blocks - no edges to trip over.
- The core hangs at y+15 and its lowest point (an end rod) at y+12; the ball spawns at y+2.5 and flies at chest height.
- The glass barrier is two blocks high on a one-block plinth; spectators watch from the catwalk at y+8.

## Setup

![Plan](plan.png)

The plan shows the playable region (white frame), the centre (cross), the spectator spawn (cyan diamond) and the game data. All coordinates in [`setup.yml`](setup.yml) are relative to the paste origin (the arena centre at feet height).

- Centre: the sea lantern in the middle of the centre plate.
- Playable region: the floor disc (radius 15) up to 13 blocks high.
- Spectator spawn: the catwalk on the north side.
- Balley needs no extra points.

## Paste and register

1. Stand where the arena centre should be (in a void world such as `arcade`), then:
   `//schem load blastball_01.schem` (with the `.schem` extension) and `//paste` (WorldEdit 7.2+ or FAWE; copy the file to `plugins/WorldEdit/schematics/` or `plugins/FastAsyncWorldEdit/schematics/`).
2. `python maps/tools/place.py blastball <world> <x> <y> <z>` with the block you stood on when pasting (your feet position) prints the `arenas.yml` entry; add it while the server is stopped. Or walk through `/minigame setup create` with the coordinates from `setup.yml`.
3. `/minigame setup validate blastball_01`.
