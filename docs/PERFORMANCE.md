# Performance

Arcade shares the server with everyone on the main world. It is built so that a match costs little, and costs nothing for
players who are not in it.

## What players outside a match get

Nothing. Particles, sounds, titles, action bars, boss bars, the scoreboard and the match's display entities go only to
the match's participants and spectators. Display entities are hidden from everyone by default and shown only to them,
so other clients never even receive them. This holds for players on the main world and for players standing right next to an
arena. The test suite checks it for all 11 games (`EffectIsolationTest`): players outside received 0 particles, titles,
boss bars and sounds, and the check fails when effects are sent to everyone.

A separate world does not make a match free for the server: it runs on the same main thread. That cost is measured below.

## Visual quality: LOW, BALANCED, HIGH

```yaml
performance:
  profile: BALANCED
  adaptive: true
  adaptive-mspt-high: 40
  adaptive-mspt-recover: 25
  adaptive-seconds: 10
  adaptive-hold-seconds: 60
```

| Level | Decorative particles | Optional sounds |
|---|---|---|
| `LOW` | 35% | off |
| `BALANCED` (default) | 70% | on |
| `HIGH` | 100% | on |

**Only decoration changes.** Collision, hit detection, timing, warnings, gameplay particles (rings to jump, circles to
leave, the beacon) and important sounds are the same on every level.

**Adaptive quality.** With `adaptive: true`, the arcade checks the server's average tick time once a second. If it stays
above `adaptive-mspt-high` for `adaptive-seconds`, quality drops one level; once it stays below `adaptive-mspt-recover` for
twice as long, it comes back up, never above `profile`. After any change it waits `adaptive-hold-seconds`, so it cannot
flicker. Each change is logged: `Visual quality BALANCED -> LOW (average tick 43.2 ms)`.

Players can also choose for themselves with `/minigame effects <low|normal|high>`; that changes only what they see.

## Other limits

| Setting (`config.yml`) | Default | What it limits |
|---|---|---|
| `effects.particle-budget-per-tick` | 120 | Decorative particles per match per tick |
| `effects.max-display-entities` | 160 | Display entities per match |

Arena chunks load asynchronously before a match, player state and the database are written off the main thread, and
Reward Studio files and the reward log are written on their own thread.

## Measurements

Measured on the development PC (16 cores; Paper 1.21.11 with 4 GB heap; headless bots on the same PC), the same machine
for every row. TPS is the server's own 20-tick average; MSPT is the average milliseconds per tick; "session tick" is the
arcade's own time per tick for a match.

| Load (build) | TPS (min) | MSPT (worst average) | Match tick (average / max) |
|---|---|---|---|
| 50 players, all in Hexfall | 20.0 | 8.72 ms | 0.48 ms / 9.97 ms |

The same runs check that no entities, tasks or boss bars are left behind after the match.

### Idle server against active matches

Measured with 12 players stay on the main world the whole time and one
more stands in the arena world, next to the arena, without joining. Each row is sampled once a second. "Worst tick" is the
longest single tick in the 100 ticks before each sample; the first rows include the match start (teleports, arena
loading).

| Phase | TPS (min) | MSPT (median / p95) | Worst tick | Heap (max) | Entities / displays (max) |
|---|---|---|---|---|---|
| No match, 12 on the main world | 20.0 | 1.02 / 1.13 ms | 2.2 ms | 638 MB | 37 / 0 |
| Hexfall, 12 in the match + 12 outside | 20.0 | 1.97 / 2.65 ms | 41.7 ms | 1039 MB | 48 / 24 |
| Meteor Panic and Time Bomb at once (6 + 6) + 12 outside | 20.0 | 2.44 / 2.92 ms | 37.7 ms | 1029 MB | 55 / 18 |

Heap figures are the JVM's used heap before collection, so they mostly show when the collector last ran; the leak check
below uses the heap after a full collection.

**Network.** A Hexfall participant received 12.9 KiB/s (309 packets/s). A player on the main world received 0.4 to 0.7 KiB/s during the same matches, and none of the match's
particles, titles, action bars, boss bars, display entities or sounds. This is counted from the packets the clients
actually received.

**Repeated matches.** Eight Hot Potato matches in a row: heap after a full collection 445, 446, 446, 446, 447, 446, 450,
450 MB; 8 arcade tasks and 0 display entities after every match.

These numbers are from one PC with the bots on the same machine; a real server with real clients will differ. Measure on
your own server with spark.

## Tuning

- **The server is busy at peak times:** keep `adaptive: true`, or set `profile: LOW`.
- **Many players per match:** lower `effects.particle-budget-per-tick`; gameplay particles are not affected.
- **Big lobbies:** use LARGE arenas, see [Smart arena system](SMART_ARENA_SYSTEM.md); a crowded small arena is harder on
  clients than on the server.
- Use `spark` (`/spark profiler`) to see what costs time on your server. The arcade's work runs in one task per match.
