# Commands and permissions

Every command the plugin registers. `DocsAccuracyTest` fails the build if a command in the code is missing here, or a
command here no longer exists.

`/mg` is a short form of `/minigame`. `/minigame` alone opens the menu for players and prints help in the console.
`/minigame help` lists the commands you may use. Every command has tab completion, and it only offers what you are
allowed to use.

## Permissions

| Permission | Default | What it allows |
|---|---|---|
| `arcade.join` | everyone | Join events |
| `arcade.stats` | everyone | View statistics |
| `arcade.admin` | op | `stop`, `overtime`, `kick`, `debug`, `version`, and looking at arenas |
| `arcade.setup` | op | `setup`, and changing arenas with `arena` |
| `arcade.start` | op | `start`, `schedule`, `next`, `arena select` |
| `arcade.reload` | op | `reload` |
| `arcade.qa` | op | `qa`. For staging and development servers |
| `arcade.rewards` | op | `rewards`: the Reward Studio and its log |
| `arcade.rewards.commands` | op | Create and edit command, permission and custom-action rewards, which run with server rights |
| `arcade.claim` | everyone | `claim`: collect rewards that wait for room |
| `arcade.bypass` | nobody | Use any command while in an event |
| `arcade.*` | op | All of the above except `bypass` |

## Player commands

### /minigames

Opens the arcade menu: the current event, the next event, your stats, streak, tokens and settings.

- **Aliases:** `/arcade`, `/events` (`commands.menu-aliases` in `config.yml`). `/minigame menu` does the same.
- **Permission:** none. **Who:** players.

### /join

Joins the open event.

- **Syntax:** `/join [game]`
- **Aliases:** `/event` (`commands.join-aliases`), `/minigame join [game]`
- **Permission:** `arcade.join`. **Who:** players.
- **Example:** `/join hexfall`
- **Result:** you are in the queue and see a boss bar with the time left.
- **Limits:** refused while you are dead, sleeping, in a vehicle, gliding, falling more than 3 blocks, burning, in
  lava, in a blocked world, or still being restored after a crash. The same rules are checked again when the queue
  closes. There is a short cooldown against spam.

### /minigame leave

Leaves the queue, or forfeits the match and returns you home.

- **Permission:** none. **Who:** players.
- **Result:** in a match you lose your streak and get no rewards. After the match has been decided, on the results
  screen, leaving costs nothing.

### /minigame menu

Opens the arcade menu. Same as `/minigames`.

### /minigame stats

Shows your statistics, or another online player's.

- **Syntax:** `/minigame stats [player]`
- **Permission:** `arcade.stats`. **Who:** players and the console (the console must name a player).
- **Example:** `/minigame stats Steve`
- **Result:** your own opens a menu per game; someone else's prints one line.

### /minigame effects

Sets how much you see.

- **Syntax:** `/minigame effects <low|normal|high>`
- **Permission:** none. **Who:** players.
- **Result:** saved for you. `low` keeps every gameplay warning and drops decoration.

### /minigame sounds

Turns cosmetic sounds on or off. Warnings always play.

- **Syntax:** `/minigame sounds [on|off]` (no argument switches it)
- **Permission:** none. **Who:** players.

### /minigame invites

Turns event invitations in chat on or off.

- **Syntax:** `/minigame invites [on|off]`
- **Permission:** none. **Who:** players.

### /minigame skip

Votes to skip the intro. Sneaking twice does the same.

- **Permission:** none. **Who:** players in a match.
- **Result:** the intro is skipped when half the players have voted (rounded up; `cinematics.skip-threshold`).

### /minigame cinematics

Says that intros play every match and only a skip vote skips them. There is nothing to set.

- **Permission:** none. **Who:** players.

### /minigame claim

Collects Reward Studio rewards that are waiting, for example because your inventory was full. They are also tried every
time you join.

- **Syntax:** `/minigame claim`
- **Permission:** `arcade.claim` (everyone). **Who:** players, after the event.

### /minigame spectate

Moves your camera after you are out.

- **Syntax:** `/minigame spectate <next|prev|free>`
- **Permission:** none. **Who:** eliminated players. The chat has buttons for the same actions.
- **Limits:** only inside your own match, and you stay near the arena.

## Running events

### /minigame start

Opens an event now.

- **Syntax:** `/minigame start <game> [arena]`
- **Permission:** `arcade.start`. **Who:** staff and the console.
- **Example:** `/minigame start hexfall`
- **Result without an arena:** the invitation goes out, and the arena is chosen when the queue closes.
- **Result with an arena:** the event uses that arena, and the queue is limited to its maximum.
- **Limits:** refused if the game is disabled, the concurrent limit is reached (`session.max-concurrent`), or no arena
  is free. Naming an arena is refused with `arena-selection.allow-manual-override: false`.

### /minigame schedule

Sets which game the next automatic event will be.

- **Syntax:** `/minigame schedule <game>`
- **Permission:** `arcade.start`. **Who:** staff and the console.
- **Example:** `/minigame schedule core_collapse`
- **Limits:** the game needs an available arena. It only happens if `scheduler.enabled` is true.

### /minigame next

Moves the next automatic event.

- **Syntax:** `/minigame next [seconds]` (default 30, between 5 and 86400)
- **Permission:** `arcade.start`. **Who:** staff and the console.
- **Example:** `/minigame next 60`

### /minigame stop

Stops events. Players go home and no rewards are paid.

- **Syntax:** `/minigame stop [id]` (no id stops all). The id is in `/minigame debug`, such as `HP-1A2B`.
- **Permission:** `arcade.admin`. **Who:** staff and the console.
- **Use this first** for a stuck match. See [Admin guide](ADMIN_GUIDE.md#resetting-a-stuck-event).

### /minigame overtime

Starts overtime now.

- **Syntax:** `/minigame overtime [id]`
- **Permission:** `arcade.admin`. **Who:** staff and the console.
- **Limits:** only while a match is running and not yet in overtime.

### /minigame kick

Removes a player from their event and returns them home.

- **Syntax:** `/minigame kick <player>`
- **Permission:** `arcade.admin`. **Who:** staff and the console.

### /minigame debug

Shows sessions, players, tasks, entities, tick times, particle budget, storage and the scheduler.

- **Permission:** `arcade.admin`. **Who:** staff and the console.

### /minigame version

Shows the version, commit and its time, jar hash, resource pack and server version.

- **Permission:** `arcade.admin`. **Who:** staff and the console.
- **Use:** to prove which jar is running, and whether the served pack matches it.

### /minigame reload

Rereads the config files.

- **Permission:** `arcade.reload`. **Who:** staff and the console.
- **Limits:** running events keep the settings they started with. Arenas are only reread when no event runs. `/reload`
  and plugin managers are not supported.

### /minigame rewards

Opens the Reward Studio, the in-game editor for item, experience, money, permission, command and script rewards. See
[Reward Studio](REWARD_STUDIO.md).

- **Syntax:** `/minigame rewards`, `/minigame rewards log [lines]`, `/minigame rewards reload`
- **Permission:** `arcade.rewards`; command, permission and custom-action rewards also need
  `arcade.rewards.commands`. **Who:** staff. `log` and `reload` also work from the console.

## Arenas: /minigame arena

For the size, capacity and choice of arenas. Everything works from the console except `test`. Creating an arena and
recording its points and regions is done with `/minigame setup`. Details: [Smart arena system](SMART_ARENA_SYSTEM.md).

Looking needs `arcade.admin` or `arcade.setup`:

| Command | What it does | Example |
|---|---|---|
| `/minigame arena list [game]` | Size, capacity and status of every arena | `/minigame arena list hexfall` |
| `/minigame arena info <arena>` | Everything about one arena, and whether it is free | `/minigame arena info hexfall_01` |
| `/minigame arena validate <arena>` | The validation checklist | `/minigame arena validate hexfall_01` |
| `/minigame arena preview <game> <players>` | Which arena would be chosen and why not the others. Changes nothing | `/minigame arena preview hexfall 10` |

Changing needs `arcade.setup`:

| Command | What it does | Example |
|---|---|---|
| `/minigame arena size <arena> <small\|medium\|large\|any>` | Sets the size | `/minigame arena size hexfall_01 large` |
| `/minigame arena capacity <arena> <min> <max>\|default` | Sets its own player range, or goes back to the size's range | `/minigame arena capacity hexfall_01 12 40` |
| `/minigame arena recommended <arena> <players>\|none` | The count it plays best at | `/minigame arena recommended hexfall_01 24` |
| `/minigame arena weight <arena> <number>` | How often it comes up among equals; above 0 | `/minigame arena weight hexfall_01 2` |
| `/minigame arena name <arena> <display name>\|default` | The name players see | `/minigame arena name hexfall_01 Crystal Spire` |
| `/minigame arena tag <arena> <add\|remove> <tag>` | A label for staff | `/minigame arena tag hexfall_01 add night` |
| `/minigame arena enable <arena>` | Enables it; only if valid | `/minigame arena enable hexfall_01` |
| `/minigame arena disable <arena>` | Disables it | `/minigame arena disable hexfall_01` |
| `/minigame arena test <arena>` | A private test match; players only | `/minigame arena test hexfall_01` |

Choosing needs `arcade.start`:

| Command | What it does | Example |
|---|---|---|
| `/minigame arena select <game> <arena>\|auto` | The next event of the game uses this arena, once. `auto` cancels it | `/minigame arena select hexfall hexfall_01` |

## Arena setup: /minigame setup

Needs `arcade.setup`. Players only, because the wizard uses where you stand. Step by step:
[Arena setup](ARENA_SETUP.md).

`/minigame setup` alone opens the setup menu.

Managing arenas:

| Command | What it does |
|---|---|
| `/minigame setup create <game> <arenaId> [small\|medium\|large]` | Starts the wizard for a new arena |
| `/minigame setup edit <arena>` | Walks through every step again with the current values |
| `/minigame setup validate <arena>` | Prints the checklist |
| `/minigame setup test <arena>` | A private test match: no invitation, rewards or stats |
| `/minigame setup clone <source> <newId> [here]` | Copies an arena; `here` moves its centre to where you stand. Copies start disabled |
| `/minigame setup enable <arena>` | Enables it; only if valid |
| `/minigame setup disable <arena>` | Disables it |
| `/minigame setup delete <arena> confirm` | Deletes it from `arenas.yml`. Your blocks stay |

During a setup (these are also buttons in chat):

| Command | What it does |
|---|---|
| `/minigame setup set` | Sets the current point, or saves the selection |
| `/minigame setup add` | Adds a point to a step that takes several |
| `/minigame setup region` | Saves the selected region |
| `/minigame setup value <number>` | Sets a number step |
| `/minigame setup size <small\|medium\|large\|any>` | Sets the arena's size |
| `/minigame setup capacity <min> <max>\|default` | Sets its player range |
| `/minigame setup undo` | Removes the last entry of this step |
| `/minigame setup clear` | Clears this step |
| `/minigame setup next` | Next step, or the checklist after the last one |
| `/minigame setup back` | Previous step |
| `/minigame setup show` | Shows the current step again |
| `/minigame setup save [disabled]` | Saves and enables; `disabled` saves without enabling |
| `/minigame setup cancel` | Ends the setup without saving |
| `/minigame setup wand` | Gives you the selection wand again |
| `/minigame setup pos1` | Sets corner 1 to the block you look at or stand on |
| `/minigame setup pos2` | Sets corner 2 the same way |
| `/minigame setup selection` | Shows both corners and the size |

## Testing: /minigame qa

Needs `arcade.qa`. Players only. For staging and development servers. Previews pay nothing and record nothing,
and nobody else can join them. Guide: [Staff testing](STAFF_TESTING.md).

| Command | What it does |
|---|---|
| `/minigame qa` | The QA menu |
| `/minigame qa help` | Lists the QA commands |
| `/minigame qa cinematic [game\|all]` | Plays a game's intro |
| `/minigame qa elimination [game\|all]` | Plays its elimination effect |
| `/minigame qa overtime [game\|all]` | Plays its overtime |
| `/minigame qa victory [game\|all]` | Plays its victory |
| `/minigame qa game <game>` | Plays the game alone, with hit-box overlays where the game has them |
| `/minigame qa full <game>` | The whole run: loading, intro, countdown, game, overtime, victory |
| `/minigame qa effects <game> [low\|normal\|high]` | One seed on each effects level |
| `/minigame qa sounds` | The sound tester menu |
| `/minigame qa sound <id\|key> [custom\|fallback] [volume] [pitch]` | Plays one sound. `replay` plays the last again |
| `/minigame qa simon <mode>` | Simon Says scripts. Tab completion lists the modes |
| `/minigame qa simon voice [next\|back\|replay\|all\|<line>]` | Hear Simon's lines, with key, file and length |
| `/minigame qa next` | Next preview in a run |
| `/minigame qa replay` | The same preview again |
| `/minigame qa stop` | Ends the preview. `exit` does the same |
| `/minigame qa entities` | Lists temporary arcade entities |
| `/minigame qa cleanup` | Removes orphaned arcade entities |
| `/minigame qa report <text>` | Writes a line to `qa-reports.txt`, with the game, time and position |

## Game ids

Commands use these ids: `hot_potato`, `balley`, `pulse_tiles`, `hexfall`, `beacon_blitz`, `core_collapse`,
`meteor_panic`, `simon_says`, `void_gaze`, `rift_run`, `time_bomb`. The old id `blast_ball` still works for Balley.

## Commands during a match

While you are in a match, only the commands in `guards.allowed-commands` work. By default these are `minigame`, `mg`,
`minigames`, `join`, `event`, `msg`, `tell`, `w`, `r`, `reply` and `helpop`. `arcade.bypass` lifts this.
