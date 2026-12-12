# The Command Theatre

*Simon will see you now.*

![Cut-away view](preview.png) ![Exterior](exterior.png)

| | |
|---|---|
| Game | Simon Says (`simon_says`) |
| Theme | Sinister theatre hall: black marble, red velvet, gold trim, candlelight, a watching idol |
| Schematic | `simon_says_01.schem` |
| Size | 45 × 23 × 45 (x × y × z) |
| Playable region | 29 × 15 × 29 |
| Players | 2-40 |
| Enclosure | Fully enclosed hall with a coffered ceiling |

## The arena

A 29×29 black-marble stage under chandeliers, in a red-and-gold hall like an opera house that doubles as a court. A gold command circle is inlaid in the middle with a red heart; four gold-framed 5×5 zones in red, blue, green and yellow sit at the corners. Three rows of crimson seats rise behind rails on either side, and on the north wall Simon's idol stares down - a face of obsidian and gold with burning red eyes. Spectators watch from a box above his shoulders.

## Gameplay notes

- The stage is one flat, even surface of dark marble: the four bright zones and the gold circle are the only colour, so every command target is obvious.
- The gold lip and low rail make the edge unmistakable; the seats are behind the rail and out of reach.
- Simon floats seven blocks over the centre, in the middle of the hall and in front of the idol's gaze.
- Candles and lanterns are overhead only: nothing on the floor can hide a player or a marker.

## Setup

![Plan](plan.png)

The plan shows the playable region (white frame), the centre (cross), the spectator spawn (cyan diamond) and the game data. All coordinates in [`setup.yml`](setup.yml) are relative to the paste origin (the arena centre at feet height).

- Colour zones: RED, BLUE, GREEN, YELLOW tiles (regions in `setup.yml`); circle radius 4 (`options`).
- Simon position: 7 blocks above the centre (optional - this is also the default).
- Spectator spawn: the observation box on the north wall.

## Paste and register

1. Stand where the arena centre should be (in a void world such as `arcade`), then:
   `//schem load simon_says_01.schem` (with the `.schem` extension) and `//paste` (WorldEdit 7.2+ or FAWE; copy the file to `plugins/WorldEdit/schematics/` or `plugins/FastAsyncWorldEdit/schematics/`).
2. `python maps/tools/place.py simon_says <world> <x> <y> <z>` with the block you stood on when pasting (your feet position) prints the `arenas.yml` entry; add it while the server is stopped. Or walk through `/minigame setup create` with the coordinates from `setup.yml`.
3. `/minigame setup validate simon_says_01`.
