# Admin guide

How to run Arcade day to day. Every command is in [Commands and permissions](COMMANDS_AND_PERMISSIONS.md).

## How an event runs

1. **Invitation.** Everyone who can join sees it. The queue stays open for `queue.duration-seconds` (30).
2. **Queue.** Players join with the button or `/join`. If too few have joined when the timer ends, it extends once
   (`queue.extension-seconds`), and then cancels.
3. **Lock-in.** When the queue closes, the player list is final and the arena is chosen for that many players.
4. **Preparing.** Each player's state is saved to disk before anything about them changes.
5. **Loading.** Players are teleported. The plugin waits until each client has really loaded the arena, for at most
   `session.loading-max-seconds` (10), and shows `Loading Players: X/Y`.
6. **Intro.** Plays every match. Players can vote to skip it: half of them (`cinematics.skip-threshold`), by sneaking
   twice, clicking or `/minigame skip`.
7. **Countdown.** 5 to 1, with a one-line instruction, then GO.
8. **Match,** then **overtime** to force an end. `hard-cap-seconds` (300) ends it in any case.
9. **Results.** Winner, placements and rewards, for `session.results-seconds` (6), with a countdown home.
10. **Return.** Everyone is back where they were with the same items, health, food, effects, game mode and flight.
    The arena's blocks are restored and the arena is freed.

## Starting and stopping

```text
/minigame start hexfall           Open a Hexfall event; the arena is chosen when the queue closes
/minigame start hexfall big_one   Use that arena
/minigame stop                    Stop every event; players go home, no rewards
/minigame stop HP-1A2B            Stop one event (the id is in /minigame debug)
/minigame overtime                Start overtime now
/minigame kick Steve              Send one player home
```

## Inviting players

Starting an event sends the invitation to everyone who has `arcade.join`, is not in a blocked world and has
not turned invitations off. Reminders go out at `queue.reminder-seconds`. To invite only some worlds, set
`queue.allowed-worlds`.

Players join with the button, `/join`, `/event`, or the `/minigames` menu.

## Managing the queue

- A player leaves the queue with `/minigame leave`.
- `/minigame kick <player>` removes someone from the queue or the match.
- The queue is full at the lowest of the game's `max-players` and the largest capacity among free arenas. It closes at
  once when it is full.

## Automatic events and rotation

```yaml
scheduler:
  enabled: true
  min-interval-minutes: 10
  max-interval-minutes: 20
  min-online-players: 4
  history-size: 3
  repeat-penalty: 0.15
```

The scheduler waits a random time between the two intervals, then starts a game if enough players are online and no
event is running. It picks by each game's `weight` in `games.yml`, never repeats the last game while another is
available, and makes recent ones less likely. Only games with a working arena are considered.

```text
/minigame schedule core_collapse   That game is next
/minigame next 60                  The next event starts in 60 seconds
```

To take a game out of rotation, set its `weight: 0` (it can still be started by hand), or `enabled: false` (it
cannot be played at all).

## Arenas

- Create one: [Arena setup](ARENA_SETUP.md).
- Sizes and automatic choice: [Smart arena system](SMART_ARENA_SYSTEM.md).
- Check them: `/minigame arena list`, `/minigame arena preview <game> <players>`.
- Take one out for repairs: `/minigame arena disable <arena>`.

Arena worlds can load after the plugin starts. An arena becomes available as soon as its world is loaded.

## Where players return

Players return to where they stood when the queue closed. If that world is gone, they go to the main world's spawn, and
the console says so.

Keep arenas in a separate world if you can. Set that world in `queue.blocked-worlds` so nobody joins from inside it.

## Rewards

For rewards set up in game (items, money, experience, permissions, commands, script actions), use the
[Reward Studio](REWARD_STUDIO.md): `/minigame rewards`. The settings below are the basic rewards in `rewards.yml`;
both are paid.

`rewards.yml` holds the amounts and how they are paid.

| Setting | Default |
|---|---|
| Fewer than `min-participants` (3) players | No rewards at all, against farming |
| Below `small-lobby-threshold` (6) players | Currency and XP multiplied by `small-lobby-multiplier` (0.5) |
| Participation | 100 currency, 25 battle pass XP |
| 1st, 2nd, 3rd | 1500, 900, 500 currency |
| Winner bonus | 150 battle pass XP, 1 token, 5% cosmetic chance |

Providers:

| Reward | Options |
|---|---|
| `providers.currency` | `VAULT`, `COMMAND` (runs `currency-command`), `NONE` |
| `providers.battlepass` | `COMMAND`, `NONE` |
| `providers.tokens` | `INTERNAL`, `COMMAND`, `NONE` |
| `providers.cosmetic` | `COMMAND`, `NONE` |

Each reward slot is paid once per match. A delivery that fails is retried the next time that player joins. A player who
leaves a match early gets nothing and loses their streak.

## Effects and sounds

- `effects.default-profile` sets what new players see. Each player can change it with `/minigame effects`.
- `effects.particle-budget-per-tick` and `effects.max-display-entities` limit each session.
- `sounds.yml` holds every sound: its custom sound, vanilla fallback, volume and pitch. Custom sounds need the
  [resource pack](RESOURCE_PACK.md).

## Texts

Every text is in `messages.yml`, in MiniMessage format. Missing keys use the built-in text. After editing, run
`/minigame reload`.

## Testing and debugging

- `/minigame setup test <arena>` tests an arena alone, with no rewards or stats.
- `/minigame qa` previews intros, sounds and effects. See [Staff testing](STAFF_TESTING.md).
- `/minigame debug` shows what is running.
- `debug: true` in `config.yml` logs more. Keep it off in production.

## Handling errors

| You see | Do this |
|---|---|
| `Unexpected exception in ... of event XX; stopping it safely` | The event stopped and players went home. Send the console text and the seed to the developer |
| `Could not teleport X into arena; returning them home` | Check the world and spawn with `/minigame arena validate` |
| `Database unavailable` | Fix `storage`. The server runs on memory until restarted, so statistics are not kept |

## Resetting a stuck event

Work down this list. Stop as soon as it is solved.

1. `/minigame debug` shows which event and in which state.
2. `/minigame stop <id>` returns everyone home. This is safe at any time.
3. Wait about 15 seconds (`session.restore-timeout-seconds`). Sessions close themselves.
4. Still stuck on one player: `/minigame kick <player>`.
5. Restart the server. On shutdown, every player is returned. Anyone offline is restored when they next join, and arenas
   with changed blocks are restored at startup.

Do not delete anything in `recovery/` while a player is waiting to be restored: those files hold their items.

## After a crash

Nothing needs doing. Players are restored from `recovery/players/` when they next join, including their items and
position. Arenas are restored from `recovery/arenas/` at startup, and stay locked until that is finished.

## Public API

Other plugins can use `ArcadeApi` and Bukkit events. A combat-tag plugin should register an integration, so its players
cannot join during a fight:

```java
ArcadeApi api = Bukkit.getServicesManager().load(ArcadeApi.class);
api.registerIntegration(myCombatTagIntegration);
```

See [Architecture](ARCHITECTURE.md).
