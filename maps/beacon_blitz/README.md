# Generator Hall 7

*The power went out decades ago. Somebody still fights over the switches.*

![Cut-away view](preview.png) ![Exterior](exterior.png)

| | |
|---|---|
| Game | Beacon Blitz (`beacon_blitz`) |
| Theme | Abandoned power station: stone and tuff walls, copper pipes, hazard stripes, steel girders, raised decks |
| Schematic | `beacon_blitz_01.schem` |
| Size | 53 × 24 × 45 (x × y × z) |
| Playable region | 47 × 15 × 39 |
| Players | 2-30 |
| Enclosure | Enclosed hall with a half-collapsed roof |

## The arena

A 47×39 turbine hall. Four raised corner decks, each with a copper capture plate, are reached by stairs from the floor and joined in pairs by catwalks you can also run under. Two floor-level bays sit in the middle of the long walls, and the golden beacon waits under a dead turbine in the centre. Dead generators glow on the short walls, copper pipes run along the long ones, warm light falls through barred windows and half the roof has fallen in between steel girders.

## Gameplay notes

- Six capture points plus the golden centre. Every deck is the same distance from the centre, and both side bays sit between a pair of decks - relocations always leave someone close.
- Three routes between neighbouring points: across the catwalk, under the catwalk, or across the open floor.
- Capture plates are copper grates seven blocks across - exactly the capture circle (radius 3).
- Decks are three blocks high with three-wide stairs; railings only on the outer edges.

## Setup

![Plan](plan.png)

The plan shows the playable region (white frame), the centre (cross), the spectator spawn (cyan diamond) and the game data. All coordinates in [`setup.yml`](setup.yml) are relative to the paste origin (the arena centre at feet height).

- Beacon points: four decks and two bays (see `setup.yml`); golden beacon: the centre.
- Capture radius: 3.
- Spectator spawn: the control room gallery on the north wall.

## Paste and register

1. Stand where the arena centre should be (in a void world such as `arcade`), then:
   `//schem load beacon_blitz_01.schem` (with the `.schem` extension) and `//paste` (WorldEdit 7.2+ or FAWE; copy the file to `plugins/WorldEdit/schematics/` or `plugins/FastAsyncWorldEdit/schematics/`).
2. `python maps/tools/place.py beacon_blitz <world> <x> <y> <z>` with the block you stood on when pasting (your feet position) prints the `arenas.yml` entry; add it while the server is stopped. Or walk through `/minigame setup create` with the coordinates from `setup.yml`.
3. `/minigame setup validate beacon_blitz_01`.
