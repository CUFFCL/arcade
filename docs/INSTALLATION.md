# Installation

## What Arcade is

Arcade is a Paper plugin that adds short minigame events to a survival-style server. An
invitation appears in chat, players join, play a 2 to 5 minute game in a separate arena, collect
rewards and return exactly where they were, with the same items, health, effects and game mode. It has
11 games. Staff record each arena with a guided wizard, and the plugin chooses the right arena for the
number of players.

## Requirements

| What | Version |
|---|---|
| Server | Paper **1.21.11** (the plugin is built against this API, `api-version: 1.21`) |
| Java | **21** |
| Database | Built in: SQLite by default. MySQL or MariaDB optional |
| Required plugins | None |

### Optional plugins

| Plugin | What it adds | Without it |
|---|---|---|
| Vault plus an economy plugin | Currency rewards through Vault | Set `providers.currency: COMMAND` or `NONE` in `rewards.yml` |
| PlaceholderAPI | `%arcade_...%` placeholders | No placeholders; nothing else changes |
| WorldEdit or FAWE | Only if you paste maps as schematics | Build maps by hand; the plugin does not use it |

The plugin does not need a proxy, a Citizens-style NPC plugin or NMS access.

## Get the jar

Use the jar your team provides. To build it yourself from the source:

```bash
./gradlew build
```

The jar is written to `build/libs/Arcade-<version>.jar`. The Gradle wrapper downloads Gradle and
a Java 21 toolchain for you. This also runs the automated tests.

## Install

1. Stop the server.
2. Copy `Arcade-<version>.jar` into the `plugins/` folder.
3. Make sure there is only **one** Arcade jar in `plugins/`.
4. Start the server. Do not use `/reload` or a plugin manager: they are not supported.

## Where the files are

On the first start the plugin creates `plugins/Arcade/`:

| File or folder | What it holds |
|---|---|
| `config.yml` | Scheduler, queue, session timings, arena selection, effects, command guard, storage |
| `games.yml` | Each game: on or off, weight, player limits, overtime, tuning |
| `rewards.yml` | Rewards and how they are paid |
| `messages.yml` | Every text players see |
| `sounds.yml` | Every sound cue |
| `arenas.yml` | Your arenas. Written by the setup tools |
| `arcade.db` | Player statistics, reward ledger and match log (SQLite) |
| `recovery/` | Crash recovery: saved player states and arena blocks |
| `qa-reports.txt` | Lines written by `/minigame qa report` |

## Check that it loaded

In the console, look for:

```text
[Arcade] Arcade enabled: 11 games, 0 arenas, storage starting
[Arcade] Storage ready (sqlite)
```

In the game or the console, run `/plugins`: **Arcade** should be green. Then run
`/minigame version`:

```text
Arcade 1.1.0
Commit: abc1234
Built: 2026-11-06T00:00:39+01:00
Jar SHA-256: 95e09df9...
Resource pack: content ff8abc77, zip sha1 cb810feb...
Server pack: <your link or "none"> (matches this build: yes)
Paper: 1.21.11-132 (Minecraft 1.21.11)
```

Those values are examples. Compare the commit and jar hash with what you meant to install.

## First configuration

See [Getting started](GETTING_STARTED.md) for the checklist and
[Server configuration](SERVER_CONFIGURATION.md) for every setting. The usual first changes are:

- `scheduler.enabled: false` while you build arenas.
- `queue.allowed-worlds` or `queue.blocked-worlds`, if players in some worlds must not join.
- `rewards.yml`: the currency provider and amounts.

## Upgrading safely

1. **Back up first.** Copy the whole `plugins/Arcade/` folder. The parts you cannot rebuild are:
   - `arenas.yml`, your arenas
   - `arcade.db`, player statistics and the reward ledger (or your MySQL database)
   - `recovery/`, the saved state of anyone who was in a match when the server last stopped
2. Stop the server. Wait for it to finish; players in a match are returned home during shutdown.
3. Delete the old jar and copy in the new one. Two jars cause a startup error.
4. Start the server and read the console. It reports config values it did not accept and how many old
   default texts it updated.
5. Run `/minigame version` and `/minigame arena list`.

### What upgrades change for you

- **Your config files are not rewritten.** A setting you changed is kept. A line still holding an older
  version's default uses the new default, and the console says how many lines that affected.
- **New settings** work with their defaults, even when they are missing from your file. To see them,
  compare with the file in the jar, or delete a copy of the file on a test server and let it regenerate.
- **Arenas from before the size system** load as size `ANY` and keep working as before. On the first start
  the old file is kept as `arenas.yml.pre-size-system.bak`, and `arenas.yml` gets the new fields. See
  [Smart arena system](SMART_ARENA_SYSTEM.md#existing-arenas).

### Going back to an older version

Stop the server, restore your backup of `plugins/Arcade/` and put the old jar back. An older version
ignores the new arena fields, but do not rely on that across several versions: the backup is the safe path.

## Common startup problems

| What you see | Cause | Fix |
|---|---|---|
| `UnsupportedClassVersionError` | The server runs on Java older than 21 | Start it with Java 21; check with `java -version` |
| The plugin is red in `/plugins` | It failed on enable | Read the first error above it in the console |
| `Ambiguous plugin name` | Two Arcade jars | Keep one |
| `Database unavailable` | Wrong MySQL settings | Fix `storage` in `config.yml`; it runs on memory until restarted, so statistics are not kept |
| `No resource pack is set in server.properties` | No pack configured | Optional; see [Resource pack](RESOURCE_PACK.md) |
| `Arena 'x' in arenas.yml is invalid and was skipped` | A hand edit broke an entry | Fix that entry while the server is stopped; the message says what is wrong |

More in [Troubleshooting](TROUBLESHOOTING.md).
