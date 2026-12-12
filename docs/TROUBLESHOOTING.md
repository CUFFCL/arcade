# Troubleshooting

Start with these two commands. They answer most questions:

```text
/minigame version
/minigame debug
```

## Plugin doesn't load

1. Read the console from the top of the startup. The first error is the one that matters.
2. Run `/plugins`. A red name means it failed on enable.
3. Check the Paper version: it must be **1.21.11**. Run `/version`.
4. Check the Java version, below.
5. Check for two jars, below.

## Wrong Java version

`UnsupportedClassVersionError` means Java is older than 21.

1. Run `java -version` where the server starts.
2. Install Java 21, or point your start script or host's setting at it.
3. Restart.

## Missing dependencies

The plugin requires no other plugins.

- **Currency rewards missing:** `rewards.yml` uses `providers.currency: VAULT` by default, which needs Vault and an economy plugin.
  Install them, or use `COMMAND` with `currency-command`, or `NONE`.
- **Placeholders show as text:** install PlaceholderAPI.

## Old plugin jar still installed

Signs: `Ambiguous plugin name`, or `/minigame version` shows an old commit.

1. Stop the server.
2. In `plugins/`, keep only the newest `Arcade-*.jar`.
3. Start and check `/minigame version`.

## Version mismatch

`/minigame version` shows what is really running. Compare the commit and jar SHA-256 with what you meant to install. If the
last line says the pack does **not** match this build, see [Incorrect resource-pack SHA-1](#incorrect-resource-pack-sha-1).

## Arena fails validation

```text
/minigame arena validate <arena>
```

Each failed line says what to do.

| Message | Fix |
|---|---|
| `playable region configured` | The region is missing, smaller than 5x3x5 or larger than 256x128x256 |
| `center configured` | The centre is outside the region |
| `spectator spawn configured` | It is more than 48 blocks outside the region |
| `needs at least 3 point(s), has 2` | Add the missing points with `/minigame setup edit <arena>` |
| `is not fully inside the playable region` | Make the region larger, or redo that game region |
| `world loaded` | The world is not loaded. Load it, for example with Multiverse |
| `no invalid locations detected` | A spawn or the centre is not on safe solid ground. Stand somewhere safe and set it again |
| `player capacity configured` | `/minigame arena capacity <arena> default`, or fix the numbers |
| `enough spawn points` (warning) | Players would share spawns. Add spawns or lower the maximum |
| `no overlap with other arenas` (warning) | Those two arenas will never run at the same time |

## Missing arena regions

A game region was skipped, or the arena predates it.

1. `/minigame setup edit <arena>`.
2. Walk to that step with **[NEXT ▶]**.
3. Select the corners with the wand and click **[SAVE SELECTION]**.
4. Click **[SAVE & ENABLE]** at the end.

What each game needs: [Arena setup](ARENA_SETUP.md#per-game-checklists).

## No arena available for this many players

Players see "no free arena can hold this many players", or `/minigame start` says no arena is available.

1. Ask the plugin why:

   ```text
   /minigame arena preview <game> <players>
   ```

   It names each arena and the reason it was left out.
2. Common reasons:

   | Reason shown | Fix |
   |---|---|
   | `holds at most N players` | Raise it: `/minigame arena capacity <arena> <min> <max>`, or add a bigger arena |
   | `is for at least N players` | Your policy is `STRICT`, or lower that minimum, or add a smaller arena |
   | `disabled` | `/minigame arena enable <arena>` |
   | `in use` | Wait, or stop that event. An arena sharing blocks with one in use counts too |
   | `world 'x' is not loaded` | Load the world |
   | `not valid: ...` | `/minigame arena validate <arena>` |

3. Check `max-players` of the game in `games.yml`. It limits every arena of the game.

## No events start

1. `/minigame debug`: look at the scheduler line.
2. Check `scheduler.enabled: true` in `config.yml`.
3. Check `scheduler.min-online-players` against who is online.
4. Check that at least one game is `enabled`, has a `weight` above 0, and has a working arena.
5. To force it: `/minigame next 10`.

## Players don't teleport

1. `/minigame arena validate <arena>`.
2. Look in the console for `Could not teleport X into arena`.
3. Check that no other plugin cancels teleports into that world (world guards, region plugins, anti-cheat rules).
4. Check that the world allows the game mode the arena uses.

## Loading gets stuck

The plugin waits for each client to report it has loaded, for at most `session.loading-max-seconds` (10), then starts anyway.
So a match cannot stay in loading longer than that.

- If it always takes the full 10 seconds, the arena is far from the spawn chunks or the disk is slow. The chunks are loaded
  in advance, so check `/minigame debug` and server TPS.
- If one player always holds everyone up, their connection or client is slow. It is not a server problem.

## Intro doesn't play

1. `cinematics.enabled` must be `true`.
2. If the skip bar reached the required votes, it was skipped on purpose.
3. A broken intro never stops a match: look in the console for an error naming the game.

## Missing narrator

Simon's voice needs the resource pack.

1. The console says `No resource pack is set` if `server.properties` has none: see [Resource pack](RESOURCE_PACK.md).
2. Test it: `/minigame qa simon voice all`.
3. A player who declined the pack hears nothing from Simon, but sees every command. In their server list entry, set
   **Server Resource Packs** to **Enabled** or **Prompt**.
4. If a proxy sends the pack, set `custom-sounds.detection: ALWAYS` in `sounds.yml`.

## Incorrect resource-pack SHA-1

Signs: the client refuses the pack, or keeps using an old one, or `/minigame version` says it does not match.

1. Get the real hash of the file you uploaded. On Windows: `certutil -hashfile Arcade-ResourcePack.zip SHA1`. On Linux or
   macOS: `sha1sum Arcade-ResourcePack.zip`.
2. Put it in `resource-pack-sha1` in `server.properties`.
3. Restart the server.
4. Players may need to reconnect to download it.

## Players remain spectators

A player should never stay a spectator after going home.

1. Have them rejoin the server. A leftover state is restored on join.
2. Look in `plugins/Arcade/recovery/players/` for a file with their UUID, and in the console for `Restore failed`.
3. If it was the plugin being disabled while the server kept running, restart the server. `/reload` is not supported.

## Game doesn't finish

Every match ends at `hard-cap-seconds` (300) at the latest.

1. `/minigame debug` shows the state and time.
2. `/minigame overtime` starts overtime now.
3. `/minigame stop` ends it: no rewards, everyone goes home.
4. If that happens often for one game, its arena probably lets players reach somewhere safe. Check the game's checklist in
   [Arena setup](ARENA_SETUP.md#per-game-checklists).

## Restoration problems

A player says items are gone or they came back wrong.

1. **Do not delete anything in `recovery/`.**
2. Look for `plugins/Arcade/recovery/players/<uuid>.snapshot.yml`. It holds their saved state. It is applied when they join, and
   kept on disk if something could not be verified.
3. Check the console around that time for `Restore failed` or `Could not return`.
4. If another plugin changes inventories on world change (per-world inventories), make sure it does not treat the arena world as a
   separate inventory group. It would overwrite what the arcade restores.

## Missing rewards

Run `/minigame rewards log` and look for the player. `WAITING` means the reward is kept until they make room and type
`/minigame claim`; `FAILED` gives the reason and is retried when they join. Matches below `min-participants` pay nothing.
See [Reward Studio](REWARD_STUDIO.md#troubleshooting).

## Server lag

1. `/minigame debug` shows tick times per session, particles and entities.
2. Lower `effects.particle-budget-per-tick` and `effects.max-display-entities`.
3. `effects.default-profile: LOW` for new players.
4. Keep arena regions as small as the map allows: all their chunks stay loaded for the match.
5. Compare `/tps` with and without an event, so you know the arcade is the cause.

## Permission errors

- A player cannot join: they need `arcade.join`, which everyone has by default. Check your permissions plugin.
- Staff are refused: see the table in [Commands and permissions](COMMANDS_AND_PERMISSIONS.md#permissions). `/minigame arena` needs
  different nodes for looking, changing and choosing.
- A command is blocked during a match: add it to `guards.allowed-commands`, or give `arcade.bypass`.

## An arena stays "in use"

Arenas that changed blocks are freed only after their blocks are restored. That takes a moment after the match. If it stays:

1. `/minigame debug`: is a session still on it?
2. `/minigame stop` if so.
3. Restart the server: arenas are restored and freed at startup.

## Reporting a bug

Include: `/minigame version`, the time, the game and arena, the console text around it, and the seed from the log line
`Event XX created: ... (seed N, by ...)`. With the seed, a match can be replayed.
