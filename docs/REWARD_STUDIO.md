# Reward Studio

The Reward Studio is an in-game menu for real rewards: items, experience, money, permissions, commands and script
actions, for winning, placing or taking part, per game or for every game. No files to edit, no code.

It works next to the basic rewards in `rewards.yml` (currency, battle pass XP, tokens, streaks). Use either, or both.

## Opening it

```text
/minigame rewards
```

Needs `arcade.rewards`. Command, permission and custom-action rewards also need
`arcade.rewards.commands`, because they run with server rights. Give that one only to trusted staff.

The menus:

1. **Pick a game**, or **Global defaults** (paid in every game that has *Global defaults: ON*).
2. **Pick when the reward is earned** (the condition).
3. **Add reward**, choose what it gives, and set it up in the editor. Click a reward to edit it again.

Every change saves itself. The file is `plugins/Arcade/reward-studio.yml`, and the version before the last change is
kept as `reward-studio.yml.bak`. You can also write it by hand and run `/minigame rewards reload`; a plain item can then be
written as `item: m:DIAMOND` (items chosen in the menu keep all their data and are stored encoded).

## Conditions

| Condition | Who earns it |
|---|---|
| Taking part | Everyone who finishes the match |
| Winning | The winner |
| 2nd place, 3rd place | Exactly that place |
| Top 3, Top 5 | Places 1 to 3, or 1 to 5 |
| 3rd, 10th, 25th win (milestone) | The winner, once, on that win of this game. In Global defaults: that win of any game |

Who counts: matches that started with at least `min-participants` players (`rewards.yml`, default 3). Players who leave
before the end, staff test matches and QA previews never earn anything. Milestones count wins for players whose profile is
loaded, which is everyone online.

## Reward types

| Type | What it does | Delivered |
|---|---|---|
| **Item** | A copy of any item: name, lore, enchantments, custom model data, plugin data. Amount up to 36 stacks | When the player is back in their own world |
| **Experience** | Vanilla experience points | When the player is back in their own world |
| **Money** | Through your economy plugin, via Vault (or the provider in `rewards.yml`) | At once |
| **Permission** | A permission node, through Vault and your permission plugin | At once |
| **Console command** | A command run by the console | At once |
| **Player command** | A command run as the player | When the player is back in their own world |
| **Custom action** | Handed to another plugin or a Skript script, see [Skript integration](SKRIPT_INTEGRATION.md) | At once |

Every reward has a **chance** (100% means always) and can be **disabled** without deleting it.

## Examples

### Win Balley, get $500

1. `/minigame rewards` → **Balley** → **Winning** → **Add reward** → **Money (Vault)**.
2. Click **+100** until the amount is 500 (or click the amount and type `500`).
3. It is saved. Close the menu.

Needs Vault and an economy plugin. Without them the editor's **Test** says so.

### Win Hexfall, get a custom item

1. Hold the item in your own inventory, exactly as players should get it.
2. `/minigame rewards` → **Hexfall** → **Winning** → **Add reward** → **Item**.
3. Click the item **in your own inventory** (the lower half of the screen). It is copied; your item stays where it is.
4. Set the amount. Done.

### Second place, $250; everyone, $50

- **Balley** → **2nd place** → Money, 250.
- **Global defaults** → **Taking part** → Money, 50. Every game pays it, unless the game's *Global defaults* is OFF.

### Third win, an achievement reward

**Global defaults** → **3rd win (milestone)** → for example an item or a console command. Paid once, when a player wins
their third match.

### A command

**Console command**, then click **Set the command** and type for example:

```text
give {player} diamond 3
```

Leave out the `/`. Placeholders: `{player}`, `{uuid}`, `{game}`, `{match}`, `{place}`, `{arena}`. Nothing else in braces
is accepted. The values come from the arcade and are checked before use: a player name is only letters, digits, `_` and
similar characters, so nothing a player types can end up in a console command.

## Testing a reward

In the editor:

- **Preview** shows in chat exactly what a player gets, and for commands an example with the placeholders filled in.
- **Test** runs it for you: items and experience are given to you; money, permissions and commands are checked and shown,
  not run (the command must exist on the server); custom actions are sent with `test` so the script can tell.

Every test is written to the reward log.

## Delivery guarantees and limits

- Every reward a player earns is a separate entry in the reward ledger (in the database), keyed by match, player and
  reward. It can be paid only once: a second match-end, a restart or a double join cannot pay it again.
- **Items, experience and player commands wait until the player is back in their own world.** During the match their inventory is
  not theirs to keep.
- **Inventory full?** The item is kept for them. They are told, make room, and type `/minigame claim`. Nothing is dropped
  or lost. It is also retried every time they join.
- **Offline, or a provider failed** (no economy, a command that fails): the reward is retried when they join, up to
  `max-delivery-attempts` (`rewards.yml`).
- **The exact reward is stored with the entry**, so a later edit in the studio does not change what an earlier match paid.
- **If the database is unavailable** when a match ends, rewards are still delivered with in-memory protection against
  duplicates for the rest of that uptime, and the console logs a warning.
- **External commands cannot promise exactly-once** by themselves. The arcade runs each one once; if the command itself
  fails half way, or its plugin is down, the arcade cannot undo it. Prefer Money and Permission rewards for
  value that matters, and keep commands simple.

## The reward log

`plugins/Arcade/reward-audit.log`, one line per event:

```text
2026-11-07T15:02:11 REWARD match=f41c... player=Steve/1b2f... game=balley slot=studio:g:win:ab12cd result=DELIVERED paid 500 through vault
2026-11-07T15:02:11 REWARD match=f41c... player=Alex/77aa... game=balley slot=studio:d:participation:x9k2mm result=WAITING inventory full: kept until there is room (/minigame claim)
2026-11-07T15:00:02 EDIT by Admin: save balley/win/ab12cd MONEY amount=500 chance=1.0 enabled=true
```

Read the last lines in game or from the console:

```text
/minigame rewards log
/minigame rewards log 50
```

`result` is `DELIVERED`, `WAITING` (kept for the player), `FAILED` (retried when they join) or `WITHHELD` (another plugin
cancelled it).

## Commands and permissions

| Command | Permission | What it does |
|---|---|---|
| `/minigame rewards` | `arcade.rewards` | Opens the Reward Studio |
| `/minigame rewards log [lines]` | `arcade.rewards` | The last lines of the reward log |
| `/minigame rewards reload` | `arcade.rewards` | Rereads `reward-studio.yml` after a manual edit |
| `/minigame claim` | `arcade.claim` (everyone) | Collects rewards that wait for room |

## Troubleshooting

| Problem | Cause and fix |
|---|---|
| A player says they got nothing | `/minigame rewards log` and look for their name. `WAITING`: they must make room and `/minigame claim`. `FAILED`: the line says why |
| `no economy` | Install Vault and an economy plugin, then restart |
| `no permission plugin through Vault` | Install Vault and a permission plugin, or use a console command for your permission plugin |
| `no command '...' on this server` | The command does not exist. Check the spelling, without `/` |
| `nothing handled action` | No plugin or script handles that action id. See [Skript integration](SKRIPT_INTEGRATION.md) |
| Nothing at all after a 2-player match | Matches below `min-participants` (`rewards.yml`) pay nothing, on purpose |
| The studio shows "problem(s) in the file" | `reward-studio.yml` was edited by hand and a reward is invalid; the console says which. Fix it and `/minigame rewards reload` |
