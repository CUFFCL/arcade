# The Chrono Vault

*Every second you hold is one someone else wants.*

![Cut-away view](preview.png) ![Exterior](exterior.png)

| | |
|---|---|
| Game | Time Bomb (`time_bomb`) |
| Theme | Time vault: dark prismarine and deepslate, copper clockwork, gold, an overhead gear and a great clock face |
| Schematic | `time_bomb_01.schem` |
| Size | 43 × 24 × 43 (x × y × z) |
| Playable region | 33 × 15 × 33 |
| Players | 2-30 |
| Enclosure | Fully enclosed octagonal vault |

## The arena

A vault built inside a clock. The floor is a dark prismarine mosaic with a flush copper-and-gold gear in the middle, a gold route ring around it and a verdigris outer ring studded with twelve hour marks. Four brass towers stand on the diagonals as cover and landmarks, four gold spokes run to the walls, and a great clock face (stuck at ten past ten) hangs over the north gallery where spectators watch. Overhead a gear ring and a gold pendulum bob turn above the bomb clock.

## Gameplay notes

- Routes: the gold ring (r=11) is the fast lane, the four gold spokes cut through to the gear in the middle, and the verdigris outer ring is the long way round behind the towers.
- 28 fragment spots on the routes (ring, spokes, gear diagonals, both sides of every tower), mirrored so no corner is richer.
- The towers are 2×2 and six blocks high: enough to break line of sight while chasing, never enough to trap.
- The plugin's bomb clock hovers six blocks over the centre; the gear and pendulum sit at y+11 and above.

## Setup

![Plan](plan.png)

The plan shows the playable region (white frame), the centre (cross), the spectator spawn (cyan diamond) and the game data. All coordinates in [`setup.yml`](setup.yml) are relative to the paste origin (the arena centre at feet height).

- Fragment spots: the 28 points in `setup.yml` (optional; without them fragments appear anywhere on the floor).
- Centre: the sea lantern in the gear's hub.
- Spectator spawn: the gallery under the clock face on the north wall.

## Paste and register

1. Stand where the arena centre should be (in a void world such as `arcade`), then:
   `//schem load time_bomb_01.schem` (with the `.schem` extension) and `//paste` (WorldEdit 7.2+ or FAWE; copy the file to `plugins/WorldEdit/schematics/` or `plugins/FastAsyncWorldEdit/schematics/`).
2. `python maps/tools/place.py time_bomb <world> <x> <y> <z>` with the block you stood on when pasting (your feet position) prints the `arenas.yml` entry; add it while the server is stopped. Or walk through `/minigame setup create` with the coordinates from `setup.yml`.
3. `/minigame setup validate time_bomb_01`.
