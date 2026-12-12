# The Crucible

*A foundry pit under the mountain. Pass the heat or melt with it.*

![Cut-away view](preview.png) ![Exterior](exterior.png)

| | |
|---|---|
| Game | Hot Potato (`hot_potato`) |
| Theme | Underground magma furnace: blackstone, deepslate, weathered copper, lava falls behind iron grilles |
| Schematic | `hot_potato_01.schem` |
| Size | 35 × 27 × 35 (x × y × z) |
| Playable region | 25 × 13 × 25 |
| Players | 2-20 (tight on purpose) |
| Enclosure | Fully enclosed vault with a chimney |

## The arena

A round foundry floor of polished blackstone, 23 blocks across, ringed by a two-block curb. The centre is a glowing shroomlight block inside a gilded cross - the block every player is stacked on before the GO launch - and eight warm terracotta spokes lead the eye straight to it. Behind the curb, eight lava falls pour down behind iron grilles between magma-veined buttresses, copper steam pipes circle the hall and a stepped vault closes over a crucible hanging above the centre.

## Gameplay notes

- Round, flat floor (radius 11) with no corners and no obstacles: passes and chases circulate freely.
- The curb (two solid blocks high) is the hard edge; the GO launch measures the floor and never throws anyone past it.
- All lava is behind iron bars and outside the curb; magma blocks are only used where players cannot stand.
- The crucible hangs 13 blocks up, far above any launch arc.

## Setup

![Plan](plan.png)

The plan shows the playable region (white frame), the centre (cross), the spectator spawn (cyan diamond) and the game data. All coordinates in [`setup.yml`](setup.yml) are relative to the paste origin (the arena centre at feet height).

- Centre: the shroomlight block at the origin (players stack here).
- Playable region: the floor and curb up to 11 blocks high.
- Spectator spawn: the gallery on the north-east side, looking down.
- Hot Potato needs no extra points.

## Paste and register

1. Stand where the arena centre should be (in a void world such as `arcade`), then:
   `//schem load hot_potato_01.schem` (with the `.schem` extension) and `//paste` (WorldEdit 7.2+ or FAWE; copy the file to `plugins/WorldEdit/schematics/` or `plugins/FastAsyncWorldEdit/schematics/`).
2. `python maps/tools/place.py hot_potato <world> <x> <y> <z>` with the block you stood on when pasting (your feet position) prints the `arenas.yml` entry; add it while the server is stopped. Or walk through `/minigame setup create` with the coordinates from `setup.yml`.
3. `/minigame setup validate hot_potato_01`.
