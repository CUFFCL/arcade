# Arena setup

Maps are built by hand. The plugin only needs to know a handful of positions and regions per
arena, and staff record them in-game with a guided wizard. Nobody edits coordinates.

## From zero to a working arena

The whole path, for someone who has never done it. The sections below go deeper.

1. **Build the map.** Any world works. A separate arena world keeps other players away. Keep the floor clear of
   anything that lets players stand out of reach, and leave two blocks of headroom near the centre.
   See [the checklist for your game](#per-game-checklists) before you start: some games need specific shapes.
   If you have a WorldEdit schematic, paste it with `//schem load <name>` and `//paste`. The plugin itself does not use WorldEdit.
2. **Define its playable boundaries.** Decide on a box around the whole map: include air above, and a few blocks below the floor.
   Falling below the box counts as falling out.
3. **Plan the spawn positions.** Most games place players on a ring around the centre if you set none. If you set them, set as many as
   your maximum player count.
4. **Plan the spectator position.** Somewhere with a good view, within 48 blocks of the box.
5. **Register the arena.** Run `/minigame setup create <game> <arenaId> [small|medium|large]`, or `/minigame setup` and click **Create Arena**. Ids use
   2 to 32 characters: `a-z 0-9 _ -`.
6. **The game is assigned** by that command. An arena belongs to one game. To use a map for a second game, register a second arena.
7. **Assign the size.** Give it in step 5, or click **[SMALL] [MEDIUM] [LARGE]** on the final checklist, or later run
   `/minigame arena size <arena> <small|medium|large>`. Without a size it is `ANY`: it takes every player count its game allows.
8. **Set the capacity,** if the size's range does not suit this map: click **[SET CAPACITY]** on the checklist or run
   `/minigame arena capacity <arena> <min> <max>`. The maximum is a hard limit. Without this, the size's range applies. See
   [Smart arena system](SMART_ARENA_SYSTEM.md).
9. **Follow the wizard's steps:** centre, region, spectator, then the game's own regions, points and numbers. Each is explained in chat.
10. **Validate.** The last step shows a checklist. Every line must be green. Each red line says what is missing. Later: `/minigame arena validate <arena>`.
11. **Run a test.** `/minigame setup test <arena>` plays a private match with no rewards or stats. Use `/minigame leave` to return.
12. **Enable it.** Click **[SAVE & ENABLE]**, or later run `/minigame arena enable <arena>`.
13. **Confirm automatic selection works.** Run `/minigame arena preview <game> <players>` with a count this arena should take. It should name your arena. If not,
    it says why. Then `/minigame start <game>` and check the arena named in chat.

## Quick start

1. Build the map (any world; a dedicated arcade world keeps other players away from arenas).
2. Run `/minigame setup` and click **Create Arena**, pick the game and type an id
   (`2-32` characters: `a-z 0-9 _ -`), or run `/minigame setup create <game> <arenaId>`.
3. You receive the **Arena Selection Wand** (a glowing blaze rod) in your held hotbar slot,
   or the first empty hotbar slot, which is then selected. The chat says which slot. With a full hotbar
   it goes into the first empty inventory slot and the chat names the row and column; with a full
   inventory nothing is moved or replaced and the chat says so (use the `pos1`/`pos2` commands below,
   or free a slot and click **[GET WAND]**). Every region step checks again and moves the wand into
   the hotbar when a slot is free. The first step appears in chat:

   ```
   HOT POTATO SETUP • hp_main
   Step 1/3 Arena center
   Stand at the arena center and press SET LOCATION.
   [SET LOCATION] [UNDO] [◀ BACK] [NEXT ▶] [CANCEL]
   ```

4. Follow the steps. Every step shows how many entries are recorded, what is required and the
   current value. Click the buttons, or use the wand:
   - **left-click a block** – Corner 1 of a selection
   - **right-click a block** – Corner 2 of a selection
   - **sneak + right-click** – perform the current step (set point / add point / save selection)
   - **right-click air** – show the current step again

   Each corner is confirmed in chat (`Corner 1 set: 120 64 -40`) followed by the selection
   (`Current: (120,64,-40) -> (145,80,-15) • 26x17x26 [SAVE SELECTION]`), marked with a small burst
   on the block, and outlined once both are set. All of it is visible to you only. Without the wand,
   `/minigame setup pos1` and `/minigame setup pos2` set a corner to the block you are looking at
   (within 6 blocks), else the block you stand on (your feet position when flying);
   `/minigame setup selection` prints both corners.

   **SAVE SELECTION** records nothing unless both corners are set, in the arena's world, and the region
   has a valid size. Otherwise it explains why (*"No region selected yet."*, *"Corner 2 is missing."*,
   different worlds, too small, too large). Only a recorded value is confirmed (*"✔ Playable region
   saved."*, *"✔ Arena center saved: ..."*); the wizard then moves on. A saved selection is cleared, so
   the next region starts with two new corners.

   The wand is a setup tool: it only works for staff during their own setup, cannot be dropped, put
   in containers, crafted with or used on entities or blocks, is not dropped on death and is removed
   when the setup is saved or cancelled, when you disconnect and when the plugin stops (leftovers
   are removed on join). It is placed only in empty slots, so none of your items are touched.
5. After the last step a checklist appears:

   ```
   ✔ world selected
   ✔ playable region configured
   ✔ center configured
   ✔ spectator spawn configured
   ✔ required game points configured
   ✔ world loaded
   ✔ no invalid locations detected
   ✔ player capacity configured
   Size SMALL • Players 2-6
   [SMALL] [MEDIUM] [LARGE] [SET CAPACITY]
   [SAVE & ENABLE] [SAVE DISABLED] [◀ BACK]
   ```

   **SAVE & ENABLE** is only possible when nothing failed. Each failure explains exactly what is
   missing (for example *"needs at least 3 point(s), has 2 - Stand on each capture point and add it"*).
6. Test it alone: `/minigame setup test <arena>` starts a private session after a 3 second queue
   (no invitation, no rewards, no stats). Alone, the match does **not** end on "last player
   standing": it keeps running so you can try the arena, until you `/minigame leave`, a staff member
   runs `/minigame stop`, or the time cap is reached. With more testers it ends normally.

While a setup is open, the current selection is outlined in yellow, the saved playable region in
blue, the current step's regions in green and its points with sparkles.

### What the wizard refuses immediately

Problems are reported the moment you press the button, not only in the final checklist:

| Situation | Message |
|---|---|
| NEXT on a required step that is not done | *Not done yet: this step needs at least 3 (has 2).* |
| Playable region larger than 256x128x256 | *Selection 401x21x11 is larger than the maximum 256x128x256.* |
| Playable region smaller than 5x3x5 | *Selection 3x1x3 is too small (minimum 5x3x5).* |
| Tile / floor selection outside the playable region | *That selection is not inside the playable region.* |
| Spectator spawn more than 48 blocks from the region | *Too far away: the spectator spawn must be within 48 blocks of the playable region.* |
| Point or selection in another world than the arena | *That is in another world than the arena (arcade).* |
| Number outside the allowed range | *Use a value between 2 and 10.* |
| Arena id with spaces or other characters | *Arena ids use 2-32 characters: a-z, 0-9, _ and -.* |

Steps marked *(optional)* can be skipped with NEXT. Point steps with a single value (centre,
spectator spawn, eye position, ...) move on to the next step automatically after SET LOCATION;
the last step stays open so you can review it and press FINISH.

## Base steps (every game)

| Step | How |
|---|---|
| Arena center | Stand at the centre and SET LOCATION. Snaps to the block centre. The centre also sets the arena world. Hot Potato stacks every player on this exact block. |
| Playable region | Select two opposite corners with the wand, then SAVE SELECTION. Max 256×128×256. Players who fall below it are out (or reset, depending on the game); players who leave it horizontally are put back. |
| Spectator spawn | Stand where eliminated players watch from (within 48 blocks of the region). |

Player spawn points are optional for most games: if none are configured players are spread on a
ring around the centre, facing inwards. A spawn that ends up inside a block (or over nothing) is
moved to the nearest free spot within four blocks on arrival; if there is none, the console warns
with the coordinates. Keep at least two free blocks of headroom on the floor near the centre.

## Game specific steps

| Game | Data | Notes |
|---|---|---|
| Hot Potato | – | Needs a solid floor around the centre; the GO launch measures the floor and never throws anyone past an edge. |
| Balley | – | A flat floor around the centre. The ball flies chest high and straight through walls and decoration. |
| Pulse Tiles | `RED/BLUE/GREEN/YELLOW/PURPLE/ORANGE/CYAN/WHITE tiles` (regions) | At least **3 colours** in total. Every colour step is optional on its own (skip unused colours with NEXT); a colour may have up to 32 tile regions. Select each tile of that colour and save it. Tiles drop away temporarily and are always restored. |
| Hexfall | `Floor layers` (regions, 1–8) | Select each floor layer (one block thick). Each layer ≤ 40,000 blocks. Optional spawns; by default players spawn on the top layer. |
| Beacon Blitz | `Beacon points` (3–16), optional `Golden beacon`, optional `Capture radius` (2–10) | Points are the centres of capture circles. |
| Core Collapse | optional `Floor radius` (5–60) | The core floats above the centre; shockwaves travel from the core to the floor radius. Use a round, flat floor. |
| Meteor Panic | – | The floor at centre height inside the region is sampled for impact markers. |
| Simon Says | optional `Simon position`, optional `Circle radius` (2–30), optional `RED/BLUE/GREEN/YELLOW tiles` | Two or more colour zones enable colour commands, the circle enables circle/ring commands. Simon defaults to 7 blocks above the centre. |
| Void Gaze | `Eye position` | Place it high above the arena. Build walls/pillars at least two blocks tall as cover. |
| Rift Run | `Rift slots` (4–24) | Spots where rifts appear; spread them so players must run. Rifts may move between slots later in the match. |
| Time Bomb | optional `Fragment spots` | Without spots, fragments appear anywhere on the floor. |

`NUMBER` steps are set with **[SET VALUE]** (`/minigame setup value <number>`).

## Per-game checklists

Tick these while you build. "Required" means the arena cannot be enabled without it.

### Hot Potato
- [ ] Solid flat floor around the centre, at least 21 by 21. The launch at GO measures the floor, and never throws anyone past an edge.
- [ ] Everyone starts on the centre block, so spawns are not used.
- [ ] Room to run: bigger for more players.

### Balley
- [ ] A flat floor. The ball flies at chest height over the floor under the centre.
- [ ] Walls, pillars and decoration are fine: the ball flies straight through blocks and is never stopped or turned by them.
- [ ] Keep the floor level. A player standing more than about a block above or below flight height is out of the ball's reach.

### Pulse Tiles
- [ ] Required: at least **3 colours** of tile regions. **Use all 8** if you can: the console warns about arenas with fewer.
- [ ] Each tile is a one-block-thick region of a clearly different colour.
- [ ] Each colour appears often enough that everyone can reach one in time.
- [ ] Something below the tiles: players on the wrong colour fall.

### Hexfall
- [ ] Required: at least one **floor layer** region, up to 8. Each is one block thick, at most 40,000 blocks.
- [ ] Layers stacked with a clear drop between them.
- [ ] The region's bottom is under the lowest layer: falling below it eliminates.
- [ ] A SMALL arena can simply have fewer or smaller layers than a LARGE one.
- [ ] Nothing to stand on except the layers. Only layer tiles crack, so a player on a wall ledge is safe until the time limit.

### Beacon Blitz
- [ ] Required: at least 3 **beacon points**, up to 16. Spread them so players must run.
- [ ] Optional: a **golden beacon** point for overtime, and a **capture radius** of 2 to 10.
- [ ] Set spawn points or not: falling off puts a player back on their own spawn.

### Core Collapse
- [ ] A round, flat floor around the centre. Shockwaves travel from the core out to the floor radius.
- [ ] Optional: **floor radius**, 5 to 60. Otherwise it fits the region.
- [ ] No ledges above wave height near the floor: a player standing higher is out of the waves' reach.

### Meteor Panic
- [ ] A flat floor at the centre's height. The floor inside the region is sampled for impact points.
- [ ] Larger floors automatically get more meteors.

### Simon Says
- [ ] Open space. Optional: **Simon position**, **circle radius** of 2 to 30.
- [ ] Optional: RED, BLUE, GREEN and YELLOW zones. Two or more enable colour commands.
- [ ] Space to stand still without being pushed: more for more players.

### Void Gaze
- [ ] Required: **Eye position**, high above the arena.
- [ ] Walls and pillars at least two blocks tall as cover, spread out. Camping destroys cover, so build plenty.
- [ ] Cover positioned so the Eye's line can be blocked from most directions: the Eye moves around later.

### Rift Run
- [ ] Required: at least 4 **rift slots**, up to 24. Spread them out. Rifts move between slots later.
- [ ] Rounds get longer automatically when the slots are far apart.
- [ ] At least 7 slots lets rifts move and a decoy appear at the highest levels.

### Time Bomb
- [ ] Open floor. Optional: **fragment spots**. Without them, fragments appear anywhere on the floor.
- [ ] Larger arenas get the same number of fragments per player, so keep the floor reachable.

## Managing arenas

| Command | Effect |
|---|---|
| `/minigame setup` | Setup menu (create, edit, validate, test, clone, enable/disable, delete, wand) |
| `/minigame setup edit <arena>` | Walk through every step again with the current values |
| `/minigame setup wand` | Get the selection wand again (during a setup) |
| `/minigame setup pos1` / `pos2` | Set Corner 1 / Corner 2 without the wand: the block you look at, else the block you stand on |
| `/minigame setup selection` | Show both corners and the size |
| `/minigame setup validate <arena>` | Print the checklist |
| `/minigame setup test <arena>` | Private test session |
| `/minigame setup clone <source> <newId> [here]` | Copy an arena; `here` moves it so its centre lands on your position (possibly another world). Clones start disabled. |
| `/minigame setup enable|disable <arena>` | Only valid arenas can be enabled |
| `/minigame setup delete <arena> confirm` | Delete permanently |
| `/minigame arena list [game]` | Size, capacity and status of every arena (ready / invalid / disabled / in use) |
| `/minigame arena info <arena>` | Everything about one arena |
| `/minigame setup size <small\|medium\|large\|any>` | During a setup: the arena's size |
| `/minigame setup capacity <min> <max>\|default` | During a setup: its player range |

Arenas in use by an event cannot be edited or deleted. `arenas.yml` can be edited by hand only
while the server is stopped; it is validated on startup and broken entries (including ids outside
`a-z 0-9 _ -`) are skipped with an error in the console.

Arena worlds may be loaded by another plugin (Multiverse and similar) after Arcade starts:
arenas are loaded from `arenas.yml` at startup and validated against the world only when they are
used, so they become available as soon as the world is loaded. `/minigame arena list` shows the
current status.

## Block changes and restoration

Pulse Tiles, Hexfall and Void Gaze (its cover) are the only games that change blocks, and only inside the regions they declare. Before the
first change, the original blocks of those regions are written to
`plugins/Arcade/recovery/arenas/<arena>.blocks.yml`. After the match every changed block is
restored (spread over ticks) and the journal is deleted. If the server stops before that, the
journal is replayed on the next start and the arena stays locked until it is restored.
