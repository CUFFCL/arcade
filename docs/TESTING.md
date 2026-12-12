# Testing

```bash
./gradlew build      # compile, run every test, package the jar
./gradlew test       # tests only
./gradlew test --tests "*SimonFuzzTest*"
```

Tests use JUnit 6 and MockBukkit (a mocked Paper server); SQLite tests use a temporary database.
Test reports: `build/reports/tests/test/index.html`.

## Local validation

GitHub Actions runs `./gradlew build` for every push to `main` and every pull request. Before pushing or building a
release:

```bash
./gradlew clean build
```

This compiles with deprecation and unchecked warnings treated as errors and runs every test below. For gameplay changes,
also play the affected game on a local Paper server with the [manual checklist](QA_CHECKLIST.md).

## Suites

| Area | Tests |
|---|---|
| Core | `GameStateMachineTest` (legal path, illegal transitions, terminal state), `TaskSchedulerTest`, `PlacementTrackerTest`, `GameSelectorTest` (weights, no back-to-back repeats, history penalty, disabled games) |
| Configuration | `DefaultConfigTest` (every bundled file parses without a single warning, invalid values fall back with useful paths, every voice token has a sound, every message is valid MiniMessage), `MessageKeyCoverageTest` (every message key referenced in the code exists) |
| Player state | `SnapshotServiceTest` (capture/apply/restore of inventory, armour, off-hand, slot, XP, health, food, effects, game mode, flight, location; codec round trip; journal write/read/session-safe delete; crash recovery on join; already-restored recovery keeps newer items) |
| Sessions | `SessionFlowIntegrationTest` (full match with exact restore, queue extension and cancellation, disconnect and rejoin without duplication, plugin disable mid-match, arena block restoration) |
| Rewards | `RewardPlannerTest` (participation, 1st/2nd/3rd, winner bonus, minimum lobby, small lobby, streak bonus, mystery slot, deterministic chances, payload round trip), `RewardServiceTest` (paid exactly once, duplicate payout blocked in memory and in the database after a restart, failed provider retried once on join, throwing provider isolated) |
| Stats & storage | `StreakAndStatsTest`, `SqlStorageBackendTest` (versioned migrations, profile round trip, idempotent ledger across restarts, pending rewards, match log) |
| Arenas | `ArenaValidationTest` (valid setup, missing data explained, points/regions outside bounds, oversize regions, per-game requirements, colour count, YAML round trip, cloning, block journal encoding) |
| Every game | `GameSmokeTest` runs **each of the 11 games** through a full mocked match: queue, preparation, loading, intro cinematic, countdown, 200 ticks of play, forced overtime, disconnect and reconnect (no duplication), players leaving until one wins, restoration to the exact own spot and inventory, no leftover entities or tasks, arena unlocked, blocks restored. Also staff stop mid-game and everyone leaving. |
| Hot Potato | potato counts for every lobby size and round (never an unreasonable share, at least one safe player), ramp, round length, passing, anti-return, invalid passes, explosions, fair holder selection, leaving holders, safe launch planning |
| Balley | `BalleyFieldTest`: a new ball chases a player in the match; the chase lasts until a hit, a blast or a leave; running in circles (radius 1 to 10) and sudden cuts never escape it; blocks play no part; one flight height; a target far out of the arena is not followed; a new target always has time to react; reach to contact leaves time to swing at every speed; a hit speeds it up and sends it after the player nearest the aim; rally speed capped and reset for a fresh ball; only the chased player can hit it; grace then blast or chase on; no skipped contact at full speed; a leaving target is replaced at once; two balls never chase one player; overtime; cost per tick. `LegacyGamesTest` and `ArenaLegacyGameTest`: the eleven-game lineup, BlastBall settings, rewards, arenas and statistics carried over to Balley, Sky Sweep data kept but ignored |
| Pulse Tiles | reveal progression 5/4/3/2/1.5 s, correct vs wrong zone, gaps, no back-to-back colour, final pulse colours |
| Hexfall | layer order, SOLID→CRACKED→GONE timing, ordering, restoration, crack-delay ramp and meltdown, meltdown only picks solid tiles |
| Beacon Blitz | solo scoring, contested rules (both modes), capture radius, target score bounds, relocation never repeats, golden beacon needs continuous uncontested control, resets on contest or leaving |
| Core Collapse | radius/crossing math, jumping clears a wave while standing is hit, swept collision for fast waves, latency compensation, **every pattern fair** across arena sizes and speeds, unfair pattern detection |
| Meteor Panic | wave sizes per phase, coverage and spacing limits, every strike escapable, extinction safe zones reachable by every player, edge forgiveness |
| Simon Says | `SimonEvaluatorTest` (real vs fake for jump, twice, stillness with reaction grace, stillness decoys, look directions, state-change decoys, colour zones, centre/edge/circle, slots and clicks, directional moves, sequences in order, conjunctions, bell, green cue, sound-gated movement, move-then-freeze, remember/recall, look at Simon), `SimonGeneratorTest` (seed determinism, phase difficulty, no recent repeats, variety, capability filtering, memory consistency, validator rejects ten kinds of invalid commands, strike rules, phase timing) |
| Simon fuzz | `SimonFuzzTest`: **45,000 generated commands** (150 seeds × 4 arena capability sets × 5 phases × 15) plus 5,000 under minimal capabilities. Every command must be valid, have a finite deadline, follow the prefix rule, be **possible** (a simulated perfect player passes), be **detectable** (an idle player fails active real commands), ignoring decoys must always pass and obeying observable decoys must fail. |
| Void Gaze | cone membership, cover hides fully covered players, no ray traces for players outside the cone, timing ramps, voxel line of sight through walls |
| Rift Run | prompt safety for every kind, difficulty unlocking, layouts always contain the target, decoys only late and colourless, moving rift positions |
| Time Bomb | drain and expiry, fragments capped, zero-sum stealing with attacker and pair cooldowns, teaming cannot create time, hazards, difficulty curves |
| Real-server regressions | `SessionFlowIntegrationTest`: own state applied only after arriving home, spectator cameras released before a player goes home, late `/join` says the event is under way, solo test session keeps running; `SetupSessionTest` (wizard refuses oversized/tiny regions, far spectator spawns, other worlds, tiles outside the region, out-of-range values); `ArenaRecoveryLateWorldTest` (arena locked until its world loads, then restored); `SafeSpotTest` (spawns inside walls moved to a free block); `HotPotatoStartTest` (holder at GO, no pass mid-launch); `SimonTypewriterTest`; `SkipVoteTrackerTest`; `RewardServiceTest` (two quick rejoins retry a failed reward once); `InputHardeningTest`, `ArenaIdHardeningTest`, `RewardNameSafetyTest`; `ResourcePackConsistencyTest` |
| Smart arenas | `ArenaSelectorTest` (thresholds, boundaries, ranges, fallbacks, weights, repetition, equal capacity, no valid arena), `SmartArenaSessionTest` (lock-in, reservation conflicts, leaving and disconnecting around the lock-in, migration, reload, overlapping arenas) |
| Exploits | `ExploitRegressionTest`, one test per confirmed exploit. `CommandPermissionTest`: every command and action refuses a player without its node, and hides from them |
| Overtime timing | `PulseOvertimeTest`, `RiftSoloTest` |
| Reward Studio | `RewardStudioTest` (configuration round trip, item data, planning, delivery, waiting rewards, restarts, missing Vault, custom actions), `StudioMatchTest` (rewards through real matches, nothing for cancelled or test matches), `StudioMenusTest` (permissions, navigation, item capture without moving items) |
| Effects and performance | `EffectIsolationTest`: players outside a match receive no particles, titles, boss bars, sounds or display entities in all 11 games; the quality levels change decoration only and do not flicker |
| Repository | `RepositoryHygieneTest`: no unused imports, no stray temporary files in the source tree, no conversational text in docs, code or messages. The compiler treats deprecation and unchecked warnings as errors |
| Documentation | `DocsAccuracyTest`: every command and permission is documented and every documented one exists, links and anchors resolve, YAML examples parse and load without a warning, each game has its full entry and arena checklist, settings named in the guide exist |
| Load | `LoadSimulationTest` (below) |

## Load and performance

`LoadSimulationTest` runs Core Collapse (the most entity-heavy game) with 10, 25, 50 and 100
mocked players and checks entity, task and particle bounds, listener leaks and cleanup. It also
runs the Balley engine with 100 targets for 6,000 ticks and generates 10,000 Simon commands.

Measured on the development machine (MockBukkit, so absolute numbers exclude network packets):

| Scenario | Result |
|---|---|
| Core Collapse, 10 / 25 / 50 / 100 players | average session tick 0.10–0.16 ms, at most 25 display entities, at most 3 session tasks, particle peak 40–49 per tick (budget now 120) |
| Balley engine, 100 players, 2 balls | 0.0015 ms per tick |
| Simon command generation (validated) | 0.008 ms per command |

Maximum tick times in tests are dominated by the first ticks of a fresh JVM (class loading); the
average covers the most recent 200 ticks. On a live server use `/minigame debug` to see
per-session average/maximum tick time, task and entity counts, particle usage and denials, and the
manager tick time.

Expected characteristics:

- Display entities per session are capped (`effects.max-display-entities`, default 160); typical
  games use 10–40.
- Particles: per-session cosmetic budget (`effects.particle-budget-per-tick`, default 120);
  gameplay-critical particles always pass. LOW profile viewers get 20 % of cosmetic particles.
- No per-player repeating tasks: one Bukkit task ticks all sessions.
- Block changes (Pulse Tiles, Hexfall) are limited per tick and restored in batches.

## Load on a real Paper server

Measured on a local Paper 1.21.11 server (build 132, Java 21) with headless protocol clients, on the development
machine (16 cores, server with 6 GB heap, clients on the same machine):

| Online / in the match | Game | Server TPS (min) | Worst average MSPT | Session tick (avg) | Leaks / warnings |
|---|---|---|---|---|---|
| 10 / 10 | Hot Potato | 20.0 | 2.2 ms | 0.13 ms | none |
| 25 / 25 | Hot Potato | 20.0 | 2.5 ms | 0.17 ms | none |
| 50 / 50 | Simon Says | 20.0 | 3.9 ms | 0.40 ms | none |
| 100 / 60 (cap; 40 told "full") | Simon Says | 20.0 | 5.3 ms | 0.35 ms | none |

With 6 players every game's peak was 1–26 display entities and 4 plugin tasks (the same as idle:
sessions add no Bukkit tasks). Warm session ticks stayed in single milliseconds at their maximum;
the very first match of a game type after a server start can take one slow tick (about 125 ms
measured for Hexfall) while the JVM loads and compiles that game's code. Arena chunks are loaded
asynchronously before a game is prepared, so cold arenas do not load chunks on the server thread.

## Manual QA

See [QA_CHECKLIST.md](QA_CHECKLIST.md).
