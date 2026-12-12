# Smart arena system

Build several maps for one game, and the plugin uses the right one for the number of players who
actually joined. Four players get a small map; twenty get a large one.

This page explains how the choice works and how to configure it. To build and register an arena, see
[Arena setup](ARENA_SETUP.md).

## How it works, in short

1. An event opens. The plugin holds one free arena so the event can certainly run. Players join.
2. The queue closes. **The player count is now final: this is the lock-in.**
3. The plugin works out which size that many players should have, and picks a free arena that fits.
4. Players are told the arena's name and go there. **The arena does not change after this**, whoever leaves.
5. After the match the arena is cleaned up and freed.

## Sizes and capacity

Every arena has a size: `SMALL`, `MEDIUM`, `LARGE`, or `ANY` for arenas with no size of their own.

Each size stands for a player range:

| Size | Default range |
|---|---|
| SMALL | 2 to 6 |
| MEDIUM | 7 to 14 |
| LARGE | 15 to 30 |

These are defaults, not rules. So with the defaults and one arena of each size:

| Players | Size asked for | Arena |
|---|---|---|
| 4 | SMALL | the SMALL arena |
| 10 | MEDIUM | the MEDIUM arena |
| 20 | LARGE | the LARGE arena |

The real choice depends on what you configure. An arena's **capacity** is the range it takes, and it
comes from the first of these that is set:

1. The arena's own values: `/minigame arena capacity <arena> <min> <max>`.
2. The range of its size for its game: `arena-selection` in `games.yml`.
3. The global range of its size: `arena-selection.default-size-ranges` in `config.yml`.
4. For size `ANY`: the game's `min-players` and `max-players` from `games.yml`.

The game's own `max-players` always limits the result.

### The maximum is a hard limit

An arena never takes more players than its maximum. No setting changes this, including
`BEST_COMPATIBLE`. If more players queue than any free arena holds, the queue is full at that number. The
others are told the event is full and stay where they are.

The minimum is softer: see [When the right size is missing](#when-the-right-size-is-missing).

## How an arena is chosen

The plugin looks at every arena of the game. It leaves out arenas that are:

- disabled
- in use, or sharing blocks with an arena in use
- in a world that is not loaded
- failing validation

Among the rest, in this order:

1. **Fits and is the right size:** the player count is within its capacity, and it is the size that count
   asks for.
2. **Fits, another size:** the nearest size wins. An unsized `ANY` arena counts as one step away from
   everything, so a sized arena that fits comes first.
3. **Can hold everyone, but below its minimum:** only with `BEST_COMPATIBLE`. The arena with the lowest
   minimum wins.

If several arenas are equally good, one is drawn at random using:

- **Weight:** an arena with weight 2 comes up twice as often as one with weight 1.
- **Recommended count:** an arena is more likely the closer the player count is to its recommended count.
- **Rotation:** the last arena played is not used again while another suitable one is free, and other
  recent ones are less likely.

The rotation history is per game and is kept in memory, so it starts fresh after a restart.

### Try it without starting anything

```text
/minigame arena preview hot_potato 10
```

This shows the size that count asks for, which arena would be chosen, and why each other arena was not.
It changes nothing.

## When the right size is missing

| Situation | What happens |
|---|---|
| No SMALL arena, 4 players, a MEDIUM arena exists | `BEST_COMPATIBLE`: 4 players use the MEDIUM arena. `STRICT`: the event does not start |
| Only one arena | It is used for every count it can hold |
| More players than any free arena holds | The queue is full at the largest capacity; the rest are told |
| The arena it held was disabled during the queue | Another one is chosen. If there is none, the event stops with a message |
| The large arena was taken by another event during the queue | The players who fit play on the largest free arena; the rest are told the event is full |
| Two events want one arena | Only one can reserve it; the other uses another arena or does not start |
| The arena's world is not loaded | It is left out; `/minigame arena preview` names the world |
| Arena fails validation | It is left out and cannot be enabled until fixed |
| No arena at all | `/minigame start` refuses with a reason, and automatic events skip that game |

When an event cannot find an arena, nobody is moved, nobody is left stuck in the event, and the console
says why each arena was refused.

## Player count changes

**Before the lock-in** (the queue is open): players can join and leave freely. Nothing else happens until the
queue closes, so nobody sees the arena switching back and forth.

The queue closes when its timer ends, or at once when it is full.

**At the lock-in** the arena is chosen for the players still in the queue and still online. The rules for joining
are checked again here: someone who is falling, burning, standing in lava, in a vehicle or blocked by another
plugin's combat tag at that moment stays on the main world and is told why. A queue is not a way out of a fight.

**After the lock-in** the arena is settled. Players who leave or disconnect are handled by the game as usual.
Nobody is ever moved to another arena.

## Configuration

### Global: `config.yml`

```yaml
arena-selection:
  enabled: true
  avoid-repeating-last-arena: true
  allow-manual-override: true
  missing-size-policy: BEST_COMPATIBLE
  selection-strategy: CAPACITY_AND_SIZE
  history-size: 3
  repeat-penalty: 0.25
  announce-arena: true
  default-size-ranges:
    SMALL:
      min-players: 2
      max-players: 6
    MEDIUM:
      min-players: 7
      max-players: 14
    LARGE:
      min-players: 15
      max-players: 30
```

| Setting | Meaning |
|---|---|
| `enabled` | `false`: the arena is picked when the queue opens and kept. Capacity still applies |
| `avoid-repeating-last-arena` | Rotate through suitable arenas |
| `allow-manual-override` | Allow `/minigame start <game> <arena>` and `/minigame arena select`. Arena tests always work |
| `missing-size-policy` | `BEST_COMPATIBLE` uses an arena below its minimum if nothing else fits. `STRICT` does not start the event |
| `selection-strategy` | `CAPACITY_AND_SIZE` prefers the right size. `CAPACITY_ONLY` treats every arena whose capacity fits alike |
| `history-size` | How many recent arenas per game are remembered |
| `repeat-penalty` | Weight multiplier for recent arenas: 0 avoids them, 1 means no penalty |
| `announce-arena` | Tell players the arena's name at the lock-in |
| `default-size-ranges` | The player range of each size |

### Per game: `games.yml`

A game can set its own ranges and policy. Sizes you leave out use the global range.

```yaml
games:
  simon_says:
    arena-selection:
      size-ranges:
        SMALL: {min-players: 2, max-players: 10}
        MEDIUM: {min-players: 11, max-players: 25}
        LARGE: {min-players: 26, max-players: 60}
  hot_potato:
    arena-selection:
      size-ranges:
        LARGE: {min-players: 15, max-players: 40}
      missing-size-policy: STRICT
```

Run `/minigame reload` afterwards. Running events keep the settings they started with.

Games also differ in what an arena provides, and that lives in the arena itself. For example, a SMALL Hexfall
arena can simply have fewer or smaller floor layers than a LARGE one, because each arena records its own layers.
Balley adds a ball for every `players-per-extra-ball` players, so hits stay frequent in a big lobby. Rift Run
lengthens rounds on maps where the rifts are far apart. Meteor Panic sends more meteors on a large floor.

### Per arena

| Command | What it sets |
|---|---|
| `/minigame arena size <arena> <small\|medium\|large\|any>` | The size |
| `/minigame arena capacity <arena> <min> <max>` | Its own range. `default` goes back to the size's range |
| `/minigame arena recommended <arena> <players>` | The count it plays best at. `none` clears it |
| `/minigame arena weight <arena> <number>` | How often it comes up among equals |
| `/minigame arena name <arena> <display name>` | The name players see. `default` uses the id |
| `/minigame arena tag <arena> <add\|remove> <tag>` | A label for staff. Tags do not affect the choice |

They are saved in `arenas.yml`:

```yaml
arenas:
  hexfall_big:
    game: hexfall
    world: arcade
    enabled: true
    center: 500.5,101.0,0.5,0.0,0.0
    bounds: 460,80,-40,540,110,40
    spectator: 500.5,120.0,0.5,0.0,0.0
    setup-version: 2
    size: LARGE
    display-name: Crystal Spire
    min-players: 12
    max-players: 40
    recommended-players: 24
    selection-weight: 2.0
    tags:
    - night
```

Only `size` and `setup-version` are always written. Without `min-players` and `max-players`, the range of the size
applies. Edit this file by hand only while the server is stopped; the commands above are the normal way.

## Choosing by hand

| Command | Effect |
|---|---|
| `/minigame start <game> <arena>` | This event uses that arena. The queue is limited to the arena's maximum |
| `/minigame arena select <game> <arena>` | The next event of that game uses that arena, once |
| `/minigame arena select <game> auto` | Cancels that choice |
| `/minigame setup test <arena>` or `/minigame arena test <arena>` | A private test on that arena |

If the selected arena cannot be used when the event opens, the console says so and the choice is made
automatically. Set `allow-manual-override: false` to refuse the first two.

## Several maps of one size

Register as many as you like. With two SMALL Hexfall arenas, matches of 2 to 6 players take turns between them.
Use weights to make a favourite come up more:

```text
/minigame arena weight hexfall_small_a 2
/minigame arena weight hexfall_small_b 1
```

## Arenas that overlap

An arena reserves its whole region. Two arenas whose regions share any block in the same world can never run at the
same time, even for different games. Validation warns you, and the second one simply counts as in use. This is on
purpose: it stops two matches from fighting over the same blocks. To play several matches at once, keep the regions
apart.

## Existing arenas

Arenas saved before this system have no size. They are migrated automatically on the first start:

- Every coordinate, spawn, region, option and enabled state stays exactly as it was.
- The arena gets size `ANY`: it takes every player count its game allows, as it did before. Nothing is guessed.
- The old file is kept once as `arenas.yml.pre-size-system.bak`.
- If an entry in the file cannot be read, the file is left alone so nothing is lost, and the console says so.

To put an old arena into the system, give it a size when you are ready:

```text
/minigame arena size hexfall_01 medium
```

## Checking and troubleshooting

| Command | Tells you |
|---|---|
| `/minigame arena list [game]` | Size, capacity and status of every arena |
| `/minigame arena info <arena>` | All its values, where its capacity comes from, and whether it is free now |
| `/minigame arena validate <arena>` | The full checklist |
| `/minigame arena preview <game> <players>` | What would be chosen, and why not the others |
| `/minigame debug` | Which arena each running event is on |

The console logs every choice:

```text
Event BB-2B8D: 10 players, wanted MEDIUM, chose reactor_mid (MEDIUM, EXACT)
```

`EXACT` means the right size, `CAPACITY` another size that fits, and `UNDERFILLED` below the arena's minimum.

See [Troubleshooting](TROUBLESHOOTING.md#no-arena-available-for-this-many-players) for common problems.
