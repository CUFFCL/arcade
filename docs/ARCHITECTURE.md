# Architecture

## Goals

1. The rest of the server is never affected by a minigame: only participants receive game state, and every
   participant gets their own state back exactly.
2. Nothing blocks the server thread: storage and file IO run on background threads, teleports load
   chunks asynchronously, and per-tick work is bounded.
3. Game rules are pure and testable; the Bukkit layer only renders them.

## Packages

```
com.cuffcl.arcade
├── ArcadePlugin      entry point, wiring, safe shutdown
├── ArcadeCore               service container (no static singletons)
├── api                      ArcadeApi, SessionView, PlayerStatsView, Bukkit events
├── arena                    Arena (immutable), ArenaDraft, ArenaManager, ArenaValidator,
│   │                        ArenaBlockTracker, ArenaRestoreJournal, ArenaRecovery
│   └── setup                SetupService (wizard), SetupSession, SetupStep, SetupWand, SetupListener
├── animation                Transforms (display transformations), Effects
├── cinematic                CinematicScript, IntroCinematics, SkipVoteTracker, CinematicPreference
├── command                  MinigameCommand, AdminCommands, SetupCommand, JoinCommand, AliasRegistrar
├── config                   ConfigManager, ConfigReader, ConfigIssues, ArcadeSettings, GameSettings,
│                            RewardSettings, Messages
├── debug                    DebugService, TickTimer
├── fx                       SessionFx, ParticleBudget, EffectsProfile, SoundService, SoundIds, SoundCue
├── game                     GameDefinition, GameRegistry, ArcadeGame, GameContext, ColorZone
│   └── games                BuiltinGames + one package per game (rules + game + tuning)
├── integration              PlayerStateIntegration, IntegrationRegistry, ArcadePlaceholders
├── listener                 SessionEventRouter, ProtectionListener, ConnectionListener, EntityGuardListener
├── queue                    QueueService, JoinValidator
├── reward                   RewardPlanner, PlannedReward, RewardService, provider interfaces
│   └── provider             VaultEconomyProvider, CommandRewardProvider, InternalTokenProvider
├── scheduler                EventScheduler, GameSelector
├── session                  GameSession, phases, SessionManager, SessionGameContext, Participant,
│                            PlacementTracker, TaskScheduler, SessionHud, SessionEntities, ArcadeTeleporter
├── snapshot                 PlayerSnapshot, SnapshotCodec, SnapshotService, RecoveryJournal, RecoveryService
├── spectator                SpectatorService
├── state                    GameState, GameStateMachine
├── stats                    ProfileService, StatsRecorder, StreakPolicy
├── storage                  StorageBackend, SqlStorageBackend, SqlDialect, MemoryStorageBackend,
│                            StorageService, ProfileData
├── ui                       MainMenu, GameStatsMenu, SetupMenu, InvitationBroadcaster, ResultsPresenter
│   └── menu                 Menu, MenuListener, ItemBuilder
└── util                     Vec3, Cuboid, MathUtil, Ticks, ProgressBar, WeightedPicker,
                             ServerCompat, MainThread, Executors2
```

## Session lifecycle

A `GameSession` is one event from invitation to restoration. Its `GameStateMachine` only allows
these transitions (anything else throws):

```
IDLE ─► QUEUEING ─► PREPARING ─► LOADING ─► [CINEMATIC] ─► COUNTDOWN ─► RUNNING ─► [OVERTIME] ─► FINISHING ─► RESTORING ─► CLOSED
          │            │            └────────────┴────────────┴────────────┴───────────┴──► RESTORING (stop/error)
          └────────────┴──► CLOSED (cancelled before anyone was moved)
```

Each state has a phase object (`QueuePhase`, `PreparePhase`, `LoadingPhase`, `CinematicPhase`,
`CountdownPhase`, `PlayPhase` for RUNNING and OVERTIME, `FinishPhase`, `RestorePhase`).
`SessionManager` owns one repeating Bukkit task that ticks every session; an exception in a
session is logged with its seed and the session is stopped safely.

- **Queue**: invitation broadcast (to players with permission, invites enabled, allowed world),
  boss bar for queued players, reminders, one extension when short of players, cancellation.
- **Preparing**: freezes the participant list, creates the game, journals arena blocks, captures
  every snapshot and writes it to disk. While preparing, players' inventories and damage are
  locked so the captured state stays exact. Only when a player's journal is durable on disk does
  anything about them change.
- **Loading**: applies the arena state (clean inventory, adventure mode, full health, collision
  off, movement frozen with transient attribute modifiers) and teleports asynchronously. A player
  is ready after the client confirms the world (Paper event) or after a ping-based minimum with the
  chunk loaded; loading ends as soon as everyone is ready, at most `loading-max-seconds`.
- **Cinematic**: every player watches the intro from a smoothly interpolated camera (detaching is
  cancelled and counts as a sneak for the skip vote). When the share of players set by
  `cinematics.skip-threshold` (half by default) has voted, the intro is skipped for everyone.
- **Countdown**: 5..1, the game name, GO; players unfreeze on the GO tick and the game starts.
- **Play**: game tick, eliminations applied at the end of each tick (simultaneous eliminations
  never leave zero players), overtime after `overtime-after-seconds` or when the game asks, hard
  cap, HUD refresh (sidebar every 10 ticks, action bars every 5).
- **Finishing**: ranking, stats, streaks, reward plan and payout, signature victory animation,
  results; then restoration after `results-seconds`.
- **Restoring**: spectator cameras are released first (Paper carries spectators riding a player's
  camera along with that player's teleport, which would pull them to someone else's
  location). Each player is then teleported home asynchronously while still in the protected arena
  state and bound to the session; the player snapshot (game mode, inventory, health, effects, fall
  distance ...) is applied only on arrival, so nothing can fall, take damage or be dropped in the
  arena during the chunk load. The journal is deleted after the restore; failed teleports are
  retried twice and then fall back to the main world spawn (snapshot kept for staff review).
  Display entities removed, tasks cancelled, arena blocks restored (batched), arena unlocked.

## Isolation

- `SessionManager.sessionOf(player)` is a hash lookup; every listener returns immediately for
  players not in a session.
- Game input (move, jump, sneak, sprint, swing, right click, hotbar, melee, flight toggle) is only
  forwarded for alive participants of a running session.
- Each session has its own scoreboard (sidebar, collision-free teams, glow colours) and boss bar.
  Titles, action bars, sounds and particles are sent per participant only.
- Display entities are non-persistent, hidden by default and shown only to participants, tagged
  with the session id; any tagged entity loaded without an owning session is removed.
- `ProtectionListener` cancels damage, hunger, item movement, container access, block changes,
  portals and non-whitelisted commands for participants. Teleports by other plugins either make
  the player forfeit (keeping the new destination, with their own state restored) or are
  cancelled (`guards.external-teleport-policy`). Spectator menu teleports out of the arena and
  ender pearls/portals are always cancelled.

## Snapshots and recovery

`PlayerSnapshot` holds location, inventory, armour, off-hand, held slot, XP, health, food,
saturation, exhaustion, absorption, potion effects, game mode, flight, speeds, fire/freeze ticks,
fall distance, air, glowing, collision and integration data. `SnapshotCodec` stores items with
Paper's versioned item serialisation.

`RecoveryJournal` writes `recovery/players/<uuid>.snapshot.yml` atomically and fsyncs it.
Persistent markers on the player (`session` when arena state is applied, `restored` when the player's own
state is restored) are saved by the server together with the inventory, which makes recovery
idempotent:

| Situation | Behaviour |
|---|---|
| Quit while queued / preparing | Removed; nothing was changed; journal deleted |
| Quit in the arena | Forfeit; state restored immediately in the quit event; location restored on next join |
| Rejoin before or after the match ended | Journal applied: teleport home (state already restored) |
| Server crash mid match | On join: marker says not restored → full restore + teleport home |
| Crash right after a restore | Marker matches the journal → only teleport if still in an arena; journal deleted |
| Plugin disabled / server stopping | Every participant restored and teleported synchronously |
| Death in the arena | Inventory kept, no drops, respawn in the arena; restored after respawn |
| Teleport home fails | Retried twice, then main world spawn; snapshot kept and logged |

Attribute modifiers used for freezing are transient (never saved), and all modifiers in the
plugin's namespace are removed on join as a safety net. Player state integrations
(`PlayerStateIntegration`) capture and restore their own state through the snapshot instead of the
arcade serialising another plugin's data.

### Journal durability

A journal is the only copy of the state it protects until the restored state is on disk. Player
journals are deleted only after `ServerCompat.savePlayerData` wrote the restored player
(`JournalCommitter`, four synchronous saves per tick at most; a failed write keeps the journal; the restored-session marker stops the next join from applying it twice).
Arena block journals wait (`ArenaRestoreJournal.deleteWhenSaved`) until the arena's chunks unloaded
or the world was saved, plus a margin; a journal found on start only puts back blocks that differ.

## Rewards

`RewardPlanner` (pure) turns the ranking into reward slots (`participation`, `placement:N`,
`winner_bonus`, `streak_mystery`) with all chance rolls made up front from the session seed.
`RewardService` claims every slot in an in-memory set and in the `reward_ledger` table (primary key
session/player/slot) before delivery, so a slot is paid at most once even across restarts; a failed
delivery is marked and retried on the player's next join (up to `max-delivery-attempts`). Only the
finishing phase of a session can create a plan.

## Storage

`StorageService` runs a single storage thread. `SqlStorageBackend` supports SQLite and
MySQL/MariaDB through `SqlDialect` (upserts, insert-ignore) with versioned migrations
(`<prefix>schema`). Tables: `players`, `game_stats`, `cinematics_seen`, `reward_ledger`, `matches`.
If initialisation fails, a `MemoryStorageBackend` takes over and a severe warning is logged.

## Games

A game is a `GameDefinition` (id, display data, player limits, scheduler weight, arena
requirements, tuning parser, factory) plus an `ArcadeGame` implementation that receives a
`GameContext`. The context exposes only session-scoped services: alive players, elimination,
finishing, HUD, particles, sounds, entities, the block tracker, the session task scheduler,
messages, latency compensation and a seeded random. Rules live in pure classes:

| Game | Pure rules |
|---|---|
| Hot Potato | `PotatoRules`, `LaunchPlanner` |
| Balley | `BalleyField` |
| Pulse Tiles | `PulseRules` |
| Hexfall | `TileGrid` |
| Beacon Blitz | `BeaconRules` |
| Core Collapse | `Shockwave`, `ShockwavePatterns` |
| Meteor Panic | `MeteorPlanner` |
| Simon Says | `SimonChallengeGenerator`, `ChallengeValidator`, `ChallengeEvaluator`, `InputLog`, `SimonStrikes` |
| Void Gaze | `GazeMath`, `BlockSight` |
| Rift Run | `RiftRules` |
| Time Bomb | `TimeBombClock` |

## Adding a game from another plugin

```java
GameDefinition def = GameDefinition.builder("my_game")
        .name("My Game")
        .icon(Material.SLIME_BALL)
        .players(2, 30)
        .overtimeAfter(150)
        .weight(10)
        .arena(ArenaRequirements.builder()
                .feature(ArenaFeature.points("targets", 3, 10, "Targets", "Add each target."))
                .build())
        .tuning(MyTuning::load)
        .factory(MyGame::new)
        .build();
Bukkit.getServicesManager().load(ArcadeApi.class).registerGame(def);
```

Add `games.my_game.*` messages (name, title, icon, tagline, how-to-play, overtime-title,
overtime-subtitle and your own keys) and an entry in `games.yml`. Setup, validation, scheduling,
menus and stats work automatically.

## Threading rules

- Bukkit API: main thread only. Futures from storage/IO hop back with `MainThread`.
- Storage thread: all SQL. IO thread: snapshot journals, arena journals, `arenas.yml`, config reload
  parsing.
- Snapshots are encoded on the main thread (consistent item state) and written on the IO thread.

## Visual QA previews

`QaService` (package `qa`) runs staff previews as **test sessions** (`SessionOptions.qa`, a
`QaRequest` attached to the session): no rewards, stats, streaks or wins, a one second private
queue, intros only for cinematic previews, a one second countdown for single-moment previews, and
eliminations reported but never applied. The service drives the moment from outside the session
(`qaPreviewElimination`, `forceOvertime`, `qaVictory`, `qaFinish`), counts the plugin-tagged
entities of the closed session to verify the cleanup, and offers NEXT / REPLAY / REPORT / STOP.
Games read `GameContext.qa()` for QA-only behaviour: Simon Says scripts and debug lines
(`SimonQa`) and Core Collapse hit-box overlays. Effects comparisons pass a fixed seed and
a forced effects profile (`GameSession.effectsOf`).

Camera handling: spectator cameras are released with `ServerCompat.releaseCamera`, which only acts
in spectator mode (Paper throws otherwise and can report a stale camera after leaving spectator
mode) and never throws. If anything fails while players are being returned, `GameSession.fail`
performs an emergency synchronous restore instead of leaving players in the arena.

## Configuration defaults across versions

The first start copies every bundled file into the plugin folder, and each line there overrides the
bundled default. `ConfigManager.upgradeOldDefaults` keeps upgrades effective: a value equal to an
earlier bundled default recorded in `src/main/resources/defaults-history.yml` is treated as never
customised and replaced (in memory) by the current default. Regenerate the history with
`python tools/defaults-history/generate.py` before a release whenever a default text or value changed;
`DefaultsHistoryTest` checks every recorded key still exists.

## Server capability fallbacks

`ServerCompat` probes optional features once: sidebar number formatting (falls back to plain
lines), per-player entity visibility (falls back to normal visibility), display billboards,
`Bukkit.isStopping`. `ArcadeTeleporter` falls back to synchronous teleports and `BlockSight` to a
voxel traversal if asynchronous teleports or block ray tracing are unavailable.

On Paper 1.21.11 every native path is available; each fallback only triggers when the native call
throws, so the fallbacks never replace the real behaviour on Paper (verified on a live server: no
fallback message is logged on startup or during matches).
