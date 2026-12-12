# The Last Observatory

*They built it to watch the sky fall. It was always going to fall here.*

![Cut-away view](preview.png) ![Exterior](exterior.png)

| | |
|---|---|
| Game | Meteor Panic (`meteor_panic`) |
| Theme | Doomsday observatory on a shattered sky platform: obsidian, basalt, brass, amethyst, a broken dome |
| Schematic | `meteor_panic_01.schem` |
| Size | 49 × 41 × 49 (x × y × z) |
| Playable region | 33 × 16 × 33 |
| Players | 2-30 |
| Enclosure | Partially enclosed: half a dome of ribs over the north-west, open sky elsewhere |

## The arena

A 33-block octagonal slab of basalt and obsidian torn out of the world and left hanging, with a brass astrolabe inlaid flush in the floor. The north-west half still has the ribs of its dome (some topping out in snapped chains); the rest is open to a sky of floating amethyst-veined shards. A brass telescope on its plinth points hopefully upwards from the north edge, from where spectators watch the field, and scorched impact scars from earlier meteors dot the floor.

## Gameplay notes

- The whole field is one flat, unbroken basalt floor: Meteor Panic samples it for impact markers, so there are no steps, walls or overhangs on it (the dome ribs stand outside the field or far overhead).
- Dark floor with bright brass inlay makes the red ground marker and the orange impact flare read clearly.
- Cracked tiles and scars are flush decoration; magma-scar patches are scorched floor, not hazards.
- The shattered edge drops away under the platform; players are put back at the lip.

## Setup

![Plan](plan.png)

The plan shows the playable region (white frame), the centre (cross), the spectator spawn (cyan diamond) and the game data. All coordinates in [`setup.yml`](setup.yml) are relative to the paste origin (the arena centre at feet height).

- Centre: the sea lantern at the middle of the astrolabe.
- Playable region: the octagon's bounding square, up to 12 blocks high.
- Spectator spawn: the balcony on the telescope plinth, north.
- Meteor Panic needs no extra points.

## Paste and register

1. Stand where the arena centre should be (in a void world such as `arcade`), then:
   `//schem load meteor_panic_01.schem` (with the `.schem` extension) and `//paste` (WorldEdit 7.2+ or FAWE; copy the file to `plugins/WorldEdit/schematics/` or `plugins/FastAsyncWorldEdit/schematics/`).
2. `python maps/tools/place.py meteor_panic <world> <x> <y> <z>` with the block you stood on when pasting (your feet position) prints the `arenas.yml` entry; add it while the server is stopped. Or walk through `/minigame setup create` with the coordinates from `setup.yml`.
3. `/minigame setup validate meteor_panic_01`.
