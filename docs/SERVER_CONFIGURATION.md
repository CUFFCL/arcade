# Server configuration

All files are in `plugins/Arcade/`. After editing, run `/minigame reload`. Running events keep the settings they
started with.

Every value is checked on load. A wrong value is reported in the console with its file and path, and the default is
used instead, so a typo cannot stop the server.

## config.yml

### branding

| Setting | Default | Meaning |
|---|---|---|
| `name` | `ARCADE` | Shown in menus, sidebars and chat |
| `event-title` | `ARCADE EVENT` | Headline of invitations |
| `prefix` | gradient `ARCADE »` | Chat prefix, in MiniMessage |

### debug

`debug: false`. `true` logs more, including Balley chases and each session's state changes. Keep it off in production.

### scheduler

| Setting | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Start events automatically |
| `min-interval-minutes` | `10` | Shortest wait between events |
| `max-interval-minutes` | `20` | Longest wait |
| `min-online-players` | `4` | No automatic event below this |
| `history-size` | `3` | Recent games remembered |
| `repeat-penalty` | `0.15` | Weight multiplier for recent games: 0 never repeats while others exist, 1 no penalty |

### queue

| Setting | Default | Meaning |
|---|---|---|
| `duration-seconds` | `30` | How long the invitation stays open |
| `reminder-seconds` | `[15, 5]` | When reminders go out |
| `extension-seconds` | `15` | One extension if too few joined |
| `max-extensions` | `1` | How many extensions |
| `broadcast-invitation` | `true` | Send the invitation in chat |
| `allowed-worlds` | `[]` | Only these worlds may join. Empty means all |
| `blocked-worlds` | `[]` | These worlds may never join |
| `deny-while-falling` | `true` | Refuse players who are falling, burning or in lava |
| `show-boss-bar` | `true` | Show the queue boss bar |

### session

| Setting | Default | Meaning |
|---|---|---|
| `max-concurrent` | `1` | Events at once. Staff tests do not count. Needs enough separate arenas |
| `loading-max-seconds` | `10` | Longest wait for clients to load the arena |
| `countdown-seconds` | `5` | The countdown before GO |
| `results-seconds` | `6` | Time on the results screen |
| `hard-cap-seconds` | `300` | Absolute match limit |
| `preparing-timeout-seconds` | `10` | Longest wait to save player states |
| `restore-timeout-seconds` | `15` | Longest wait to return players |
| `minimum-ready-ticks` | `10` | Time a client gets to settle after it reported the arena loaded |
| `sync-pause-ticks` | `10` | Shared pause after everyone loaded |

### arena-selection

The automatic arena choice. Full guide: [Smart arena system](SMART_ARENA_SYSTEM.md).

| Setting | Default |
|---|---|
| `enabled` | `true` |
| `avoid-repeating-last-arena` | `true` |
| `allow-manual-override` | `true` |
| `missing-size-policy` | `BEST_COMPATIBLE` |
| `selection-strategy` | `CAPACITY_AND_SIZE` |
| `history-size` | `3` |
| `repeat-penalty` | `0.25` |
| `announce-arena` | `true` |
| `default-size-ranges` | SMALL 2-6, MEDIUM 7-14, LARGE 15-30 |

### latency

`max-compensation-ms` (150): extra reaction time for laggy players, capped so high ping is never an advantage.

### cinematics

| Setting | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Play intros |
| `skip-threshold` | `0.5` | Share of players who must vote to skip |
| `double-sneak-window-ms` | `450` | Sneak twice within this to vote |
| `camera` | `true` | Ride a camera. `false` watches from the spawn |
| `max-seconds` | `18` | Longest an intro may run |
| `pre-roll-ticks` | `15` | Camera holds still first, so clients start together |

### effects

| Setting | Default | Meaning |
|---|---|---|
| `default-profile` | `NORMAL` | For new players: `LOW`, `NORMAL` or `HIGH` |
| `particle-budget-per-tick` | `120` | Per session. Critical particles always pass |
| `max-display-entities` | `160` | Per session |

### performance

Visual quality of decorative effects. Gameplay is the same on every level. See [Performance](PERFORMANCE.md).

| Setting | Default | Meaning |
|---|---|---|
| `profile` | `BALANCED` | `LOW`, `BALANCED` or `HIGH` |
| `adaptive` | `true` | Lower the quality while the server struggles, raise it again afterwards |
| `adaptive-mspt-high` | `40` | Average tick time (ms) that counts as struggling |
| `adaptive-mspt-recover` | `25` | Average tick time (ms) that counts as recovered |
| `adaptive-seconds` | `10` | Seconds over the line before the level drops (twice as long to recover) |
| `adaptive-hold-seconds` | `60` | Seconds to wait after a change before the next one |

### guards

| Setting | Default | Meaning |
|---|---|---|
| `allowed-commands` | see file | Commands players may use during an event |
| `external-teleport-policy` | `LEAVE_MATCH` | Another plugin teleports a player away: `LEAVE_MATCH` means they forfeit and keep the destination; `CANCEL` cancels it |
| `spectator-bounds-margin` | `12` | How far spectators may fly outside the arena |

### storage

| Setting | Default | Meaning |
|---|---|---|
| `type` | `SQLITE` | `SQLITE`, `MYSQL` (also MariaDB), or `MEMORY` (testing only, nothing kept) |
| `sqlite-file` | `arcade.db` | File name |
| `table-prefix` | `arcade_` | Table prefix |
| `autosave-seconds` | `60` | How often changed profiles are saved |
| `mysql.*` | | `host`, `port`, `database`, `username`, `password`, `use-ssl` |

All database work runs on one separate thread, never on the server thread.

### commands

| Setting | Default | Meaning |
|---|---|---|
| `join-aliases` | `[event]` | More names for `/join` |
| `menu-aliases` | `[arcade, events]` | More names for `/minigames` |

## games.yml

```yaml
defaults:
  enabled: true
  hard-cap-seconds: 300

games:
  hexfall:
    enabled: true
    weight: 5
    min-players: 2
    max-players: 60
    overtime-after-seconds: 160
    tuning:
      crack-delay-start-ticks: 12
```

| Setting | Meaning |
|---|---|
| `enabled` | `false`: the game cannot be played. Staff tests still work |
| `weight` | Chance in the automatic rotation. 0: never scheduled, but can be started by hand |
| `min-players` | Fewest players to start. Two games need 3: Hot Potato and Balley |
| `max-players` | The most any arena of this game may take |
| `overtime-after-seconds` | When overtime starts |
| `hard-cap-seconds` | When the match ends in any case, ranked by the game's tie-break |
| `arena-selection` | This game's own size ranges and policy: [guide](SMART_ARENA_SYSTEM.md#per-game-gamesyml) |
| `tuning` | The game's own values: [Game guide](GAMES.md). A tick is 1/20 of a second |

## rewards.yml

Amounts, lobby rules, providers and the event streak. See [Admin guide](ADMIN_GUIDE.md#rewards).

## reward-studio.yml

Written by the Reward Studio (`/minigame rewards`); you do not need to edit it. The previous version is kept as
`reward-studio.yml.bak`. `skript-bridge-command` (default `arcadehook`) names the command custom actions run. See
[Reward Studio](REWARD_STUDIO.md) and [Skript integration](SKRIPT_INTEGRATION.md).

## messages.yml

Every text, in [MiniMessage](https://docs.advntr.dev/minimessage/format.html). Placeholders look like `<game>`. Missing keys use
the built-in text. Keep the placeholders: a text without `<seconds>` simply will not show the number.

## sounds.yml

Every sound cue: custom sound, vanilla fallback, volume, pitch, priority, on or off. See [Resource pack](RESOURCE_PACK.md) and
[Sounds](SOUNDS.md).

## arenas.yml

Written by `/minigame setup` and `/minigame arena`. Edit it by hand only while the server is stopped. It is checked on
startup, and a broken entry is skipped with an error in the console.

Fields of an arena:

| Field | Meaning |
|---|---|
| `game` | The game id |
| `world` | The world name |
| `enabled` | Whether it can be used |
| `center` | `x,y,z,yaw,pitch` |
| `bounds` | `x1,y1,z1,x2,y2,z2`, whole blocks, both corners included |
| `spectator` | `x,y,z,yaw,pitch` |
| `points` | Named lists of points, such as `spawns` |
| `regions` | Named lists of regions, such as `layers` |
| `options` | Named numbers, such as `capture-radius` |
| `setup-version` | The format version |
| `size` | `SMALL`, `MEDIUM`, `LARGE` or `ANY` |
| `display-name` | Optional: the name players see |
| `min-players`, `max-players` | Optional: its own capacity |
| `recommended-players` | Optional |
| `selection-weight` | Optional, default 1 |
| `tags` | Optional labels |

## How updates treat your files

Your first start writes a full copy of each file, and each line overrides the built-in default. So that an update can still
reach lines you never touched, a value exactly equal to an earlier version's default counts as unchanged, and the current
default applies. The console says how many lines that affected. Your files are not rewritten. To keep an old default on
purpose, change it slightly, for example a budget of 121 instead of 120.

## Worked example: a small survival server

```yaml
scheduler:
  enabled: true
  min-interval-minutes: 20
  max-interval-minutes: 40
  min-online-players: 3
queue:
  duration-seconds: 45
  blocked-worlds: [arcade, spawn_pvp]
session:
  max-concurrent: 1
effects:
  default-profile: NORMAL
```

These are changes to make in your `config.yml`, not a whole file.
