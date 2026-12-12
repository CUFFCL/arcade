# Prism Lab 03

*Test subjects will stand on the announced colour. Results are final.*

![Cut-away view](preview.png) ![Exterior](exterior.png)

| | |
|---|---|
| Game | Pulse Tiles (`pulse_tiles`) |
| Theme | High-tech colour test chamber: white quartz panels, light strips, a floor of colour tiles over a lit pit |
| Schematic | `pulse_tiles_01.schem` |
| Size | 37 × 32 × 43 (x × y × z) |
| Playable region | 25 × 13 × 25 |
| Players | 2-25 |
| Enclosure | Fully enclosed indoor chamber |

## The arena

A clean white chamber whose whole floor is the game: 25 tiles of 5×5 concrete in all eight colours (red, blue, green, yellow, purple, orange, cyan, white), laid so that no two touching tiles share a colour and every colour appears three or four times across the floor - nobody is ever more than a few steps from a safe tile. A stained-glass gem marks the middle of each tile. Below the floor there is nothing but a pit lined with falling light strips. Quartz walls with light columns carry a colour band at eye height; a lit ceiling grid shows the eight colours over the centre, and observers watch through a tinted window.

## Gameplay notes

- No walkway, no grout lines: every floor block belongs to a tile, so the floor reads instantly from any angle and nobody can stand on an "in between" block.
- Tiles touch the walls; there is no ledge to hide on.
- The pit is 14 blocks deep; falling players leave the playable region two blocks below the floor.
- Black concrete is not used anywhere (the final pulse blacks out tiles in black).

## Setup

![Plan](plan.png)

The plan shows the playable region (white frame), the centre (cross), the spectator spawn (cyan diamond) and the game data. All coordinates in [`setup.yml`](setup.yml) are relative to the paste origin (the arena centre at feet height).

- All eight colour steps (RED, BLUE, GREEN, YELLOW, PURPLE, ORANGE, CYAN, WHITE) with three or four 5×5 tiles each - the regions in `setup.yml`. PURPLE tiles are magenta concrete and CYAN tiles light blue concrete, the blocks the plugin uses for those colours.
- Centre: the gem in the middle tile.
- Spectator spawn: the observation gallery behind the north window.

## Paste and register

1. Stand where the arena centre should be (in a void world such as `arcade`), then:
   `//schem load pulse_tiles_01.schem` (with the `.schem` extension) and `//paste` (WorldEdit 7.2+ or FAWE; copy the file to `plugins/WorldEdit/schematics/` or `plugins/FastAsyncWorldEdit/schematics/`).
2. `python maps/tools/place.py pulse_tiles <world> <x> <y> <z>` with the block you stood on when pasting (your feet position) prints the `arenas.yml` entry; add it while the server is stopped. Or walk through `/minigame setup create` with the coordinates from `setup.yml`.
3. `/minigame setup validate pulse_tiles_01`.
