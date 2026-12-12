# Arcade

Arcade is a minigame event plugin for Paper servers. An event is announced in chat, players join with one click,
play a two-to-five-minute match in a separate arena, receive rewards, and are returned to exactly where they were: the same
position, inventory, health, effects and game mode.

The plugin is designed for servers where most players are doing something else. A match only affects its own players, and
its cost to the server is measured (see [Performance](#performance)).

**New to Arcade? Start with [Getting started](docs/GETTING_STARTED.md).**

## Features

- **11 minigames** with intros, rounds, overtime and a guaranteed end.
- **Safe return home.** Player state is written to disk before anything changes; disconnects, crashes, plugin shutdown and
  teleports by other plugins are handled.
- **Smart arenas.** Register SMALL, MEDIUM and LARGE maps; the arena is chosen when the queue closes, from the number of
  players who actually joined, with rotation and hard capacity limits.
- **Reward Studio.** Configure real rewards in a menu: items, money, experience, permissions, commands and script actions,
  for winning, placing or taking part. Each earned reward is recorded before delivery and delivered at most once.
- **Isolation.** Particles, sounds, titles, boss bars, scoreboards and display entities reach only the match's players.
- **Guided arena setup** with a wand, clickable chat steps, outlines and a validation checklist.
- **Integrations:** Vault, PlaceholderAPI, Skript (no addon required), and a Java API with Bukkit events.

## The games

| Game | Objective |
|---|---|
| Hot Potato | Pass the potato by hitting another player before the fuse runs out |
| Balley | A ball chases one player through walls; hit it back and it chases whoever you aim at |
| Pulse Tiles | Stand on the called colour before the other colours drop away |
| Hexfall | Every tile you touch falls; stay above the bottom layer |
| Beacon Blitz | Hold the active beacon to score; the first to the target wins |
| Core Collapse | Jump over the shockwave rings from the core |
| Meteor Panic | Leave the marked circles before the meteors land |
| Simon Says | Obey only commands that begin with SIMON SAYS |
| Void Gaze | Stay out of the Eye's sight when it opens |
| Rift Run | Stand in the right rift when the timer ends |
| Time Bomb | Collect clock fragments and steal time to keep your timer above zero |

Rules, controls, overtime and settings for each game: [Game guide](docs/GAMES.md).

## Smart arena system

Each arena has a size and a player capacity. When a queue closes, the plugin picks an enabled, free arena of the right size
for the number of players, avoids repeating the previous arena, and never exceeds an arena's maximum. If no size fits, it
falls back to the closest arena that can hold the players, or cancels the event with a clear message.

```text
/minigame arena size hexfall_big large
/minigame arena capacity hexfall_big 16 30
/minigame arena preview hexfall 22
```

See [Smart arena system](docs/SMART_ARENA_SYSTEM.md).

## Reward Studio

`/minigame rewards` opens an editor where staff choose a game (or global defaults), a condition (taking part, winning,
2nd or 3rd place, top 3 or 5, a win milestone) and a reward. An item reward is chosen by clicking the item in your own
inventory; it is copied with its name, enchantments and custom model data.

Each earned reward is written to a ledger (keyed by match, player and reward) before it is delivered, so a repeated match
end, a reconnect or a restart cannot deliver it again. Items and experience are delivered when the player is back home; a
full inventory keeps the reward until the player has room (`/minigame claim`). Failed deliveries are retried when the player
joins. Money, permissions and commands are handed to other plugins: the arcade runs each of them once, but cannot undo an
external plugin that fails part-way. Every attempt is written to `reward-audit.log`. See
[Reward Studio](docs/REWARD_STUDIO.md#delivery-guarantees-and-limits).

## Integrations

| Plugin | Required | Used for |
|---|---|---|
| Vault + an economy plugin | No | Money rewards |
| Vault + a permission plugin | No | Permission rewards |
| PlaceholderAPI | No | `%arcade_*%` placeholders |
| Skript | No | Reward actions through the `arcadehook` command; events with the skript-reflect addon |

See [Skript and plugin integration](docs/SKRIPT_INTEGRATION.md) for events, the Java API and working `.sk` examples.

## Performance

Measured on the development machine (16 cores, Paper 1.21.11 with a 4 GB heap, headless test clients on the same machine):

| Load | Minimum TPS | Highest average MSPT | Match tick time (average / max) |
|---|---|---|---|
| 50 players in Hexfall | 20.0 | 8.72 ms | 0.48 ms / 9.97 ms |

Players outside a match receive none of its particles, sounds, titles, boss bars or display entities; this was checked for
all 11 games on a real Paper server with headless test clients. Decorative effects have three quality levels and can lower themselves while the server is
under sustained load; gameplay effects are never reduced. See [Performance](docs/PERFORMANCE.md).

Results depend on hardware, other plugins and player count; measure on your own server with a profiler such as spark.

## Requirements

| | |
|---|---|
| Server | Paper 1.21.11 (tested with build 132). Spigot and Folia are not supported |
| Java | 21 |
| Required plugins | None |
| Database | SQLite (built in), or MySQL / MariaDB |

## Tested

Version 1.1.0 was run on Paper 1.21.11 (build 132) with Java 21. All 11 games were played through full matches by six
headless test clients, arenas were created through the setup wizard, and the intros, Simon's voice cues (with and
without the resource pack) and a 12-player load test were checked. Headless clients cannot see or hear; on a real client only
Balley and Pulse Tiles were played, so most of [Visual QA](docs/VISUAL_QA.md) (looks, sound, subtitles) is still open. MySQL/MariaDB, Vault economies and PlaceholderAPI were not part of the
live test.

## Quick start

1. Download `Arcade-<version>.jar` from this repository's Releases page (or build it, see below). Stop the server, put the
   jar in `plugins/`, and start it.
2. Check the installed build: `/minigame version`.
3. Create an arena: `/minigame setup create hot_potato my_arena small`, then follow the steps in chat.
4. Test it alone: `/minigame setup test my_arena`.
5. Start an event: `/minigame start hot_potato`. Players join with `/join` or by clicking the invitation.

The full procedure: [Getting started](docs/GETTING_STARTED.md) and [Installation](docs/INSTALLATION.md).

## Commands and permissions

| Command | Permission | Purpose |
|---|---|---|
| `/minigames`, `/join` | everyone | Open the menu, join the current event |
| `/minigame leave`, `/minigame claim` | everyone | Leave a queue or match, collect waiting rewards |
| `/minigame start <game>`, `/minigame stop` | `arcade.start`, `arcade.admin` | Run events |
| `/minigame setup`, `/minigame arena` | `arcade.setup` | Build and manage arenas |
| `/minigame rewards` | `arcade.rewards` | Reward Studio |
| `/minigame reload`, `/minigame version` | `arcade.reload`, `arcade.admin` | Configuration and build information |

Every command and permission: [Commands and permissions](docs/COMMANDS_AND_PERMISSIONS.md).

## Documentation

**Setting up:** [Getting started](docs/GETTING_STARTED.md) · [Installation](docs/INSTALLATION.md) ·
[Server configuration](docs/SERVER_CONFIGURATION.md) · [Resource pack](docs/RESOURCE_PACK.md) ·
[Arena setup](docs/ARENA_SETUP.md) · [Smart arena system](docs/SMART_ARENA_SYSTEM.md)

**Running it:** [Admin guide](docs/ADMIN_GUIDE.md) · [Reward Studio](docs/REWARD_STUDIO.md) ·
[Commands and permissions](docs/COMMANDS_AND_PERMISSIONS.md) · [Game guide](docs/GAMES.md) ·
[Player guide](docs/PLAYER_GUIDE.md) · [Staff testing](docs/STAFF_TESTING.md) · [Performance](docs/PERFORMANCE.md) ·
[Troubleshooting](docs/TROUBLESHOOTING.md) · [FAQ](docs/FAQ.md)

**Development:** [Architecture](docs/ARCHITECTURE.md) · [Skript and plugin integration](docs/SKRIPT_INTEGRATION.md) ·
[Testing](docs/TESTING.md) ·
[Human playtest checklist](docs/HUMAN_PLAYTEST.md) · [Sounds](docs/SOUNDS.md) · [Simon's voice](docs/SIMON_VOICE.md) ·
[Changelog](CHANGELOG.md)

## Placeholders

With PlaceholderAPI: `%arcade_current_event%`, `%arcade_current_event_id%`, `%arcade_event_countdown%`,
`%arcade_event_joined%`, `%arcade_next_event%`, `%arcade_next_event_minutes%` (`off` while automatic events are disabled),
`%arcade_wins%`, `%arcade_games%`, `%arcade_top3%`, `%arcade_streak%`, `%arcade_tokens%`.

## Public API

```java
ArcadeApi api = Bukkit.getServicesManager().load(ArcadeApi.class);
api.startEvent("hot_potato", null);              // open an event
api.currentEvent().ifPresent(e -> ...);          // inspect the open event (SessionView)
api.registerRewardAction("vip_crate", ctx -> ...); // a Reward Studio custom action
api.registerEconomyProvider(myProvider);         // custom currency provider
api.registerIntegration(myCombatTagIntegration); // own state hooks and join denial
api.stats(uuid).thenAccept(stats -> ...);        // player statistics
```

Events are listed in [Skript and plugin integration](docs/SKRIPT_INTEGRATION.md#2-listening-to-arcade-events-skript-with-the-skript-reflect-addon-or-any-plugin).

## Building and testing

```bash
./gradlew build
python resourcepack/build_pack.py
```

The Gradle wrapper downloads Gradle and a Java 21 toolchain. The jar is written to `build/libs/` and the resource pack to
`build/resourcepack/`. The build compiles with warnings treated as errors and runs the test suite (JUnit and MockBukkit):
game rules, every game through a full mocked match, player state restoration, rewards, arena selection, permissions, and
checks that the documentation matches the commands, permissions and settings. GitHub Actions runs it for every push to
`main` and every pull request. See [Testing](docs/TESTING.md).

## Example maps

[`maps/`](maps/README.md) contains example arenas as WorldEdit schematics with their setup data. They are optional: any map
can be registered with [Arena setup](docs/ARENA_SETUP.md).

## Support

Start with [Troubleshooting](docs/TROUBLESHOOTING.md) and the [FAQ](docs/FAQ.md). `/minigame version` shows the exact build
and commit, which helps when reporting a problem.

## License

MIT. See [LICENSE](LICENSE). This covers the bundled audio too, including Simon's generated voice; see
[Simon's voice](docs/SIMON_VOICE.md#licence) for how it was made and the licences involved.
