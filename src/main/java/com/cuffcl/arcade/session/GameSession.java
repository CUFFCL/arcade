package com.cuffcl.arcade.session;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.api.SessionView;
import com.cuffcl.arcade.api.event.ArcadeArenaSelectedEvent;
import com.cuffcl.arcade.api.event.ArcadeMatchEndEvent;
import com.cuffcl.arcade.api.event.ArcadePlayerEliminatedEvent;
import com.cuffcl.arcade.api.event.ArcadeQueueJoinEvent;
import com.cuffcl.arcade.api.event.ArcadeQueueLeaveEvent;
import com.cuffcl.arcade.api.event.ArcadeStateChangeEvent;
import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.arena.ArenaBlockTracker;
import com.cuffcl.arcade.arena.ArenaManager;
import com.cuffcl.arcade.cinematic.SkipVoteTracker;
import com.cuffcl.arcade.config.ArcadeSettings;
import com.cuffcl.arcade.config.GameSettings;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.config.RewardSettings;
import com.cuffcl.arcade.debug.TickTimer;
import com.cuffcl.arcade.fx.EffectsProfile;
import com.cuffcl.arcade.fx.PackStatus;
import com.cuffcl.arcade.fx.ParticleBudget;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.fx.SoundService;
import com.cuffcl.arcade.game.ArcadeGame;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.snapshot.PlayerSnapshot;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.state.GameStateMachine;
import com.cuffcl.arcade.stats.StatsRecorder;
import com.cuffcl.arcade.stats.StreakPolicy;
import com.cuffcl.arcade.storage.StorageBackend;
import com.cuffcl.arcade.util.Cuboid;
import com.cuffcl.arcade.util.ServerCompat;
import com.cuffcl.arcade.util.Ticks;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.util.Vector;

/**
 * One arcade event from invitation to restoration. A session only ever touches its own
 * participants; every per-player decision starts with an O(1) membership lookup.
 */
public final class GameSession implements SessionView {

    /** Result of a join attempt. */
    public enum JoinOutcome { JOINED, ALREADY_QUEUED, NOT_OPEN, FULL, DENIED }

    /** Why a session was stopped early. */
    public enum StopReason { ADMIN, NOT_ENOUGH_PLAYERS, ARENA_INVALID, NO_ARENA_FOR_PLAYERS, ERROR, SHUTDOWN, QA_DONE }

    record PendingElimination(UUID playerId, String causeKey, Location at) { }

    final ArcadeCore core;
    private final String id;
    private final String shortId;
    final GameDefinition definition;
    Arena arena;
    World world;
    /** The event stays on this arena: staff named it, or the size system is off. */
    final boolean arenaFixed;
    /** Set when the queue closed and the arena was settled. After this it never changes. */
    private boolean arenaLocked;
    /** Most players the queue takes now; follows which arenas are free while it is open. */
    private int queueLimit;
    final GameSettings settings;
    final ArcadeSettings arcade;
    final RewardSettings rewardSettings;
    final Messages messages;
    final SoundService sounds;
    final SessionOptions options;
    final long seed;
    final Random random;
    final GameStateMachine machine = new GameStateMachine();
    final Set<UUID> queue = new LinkedHashSet<>();
    final Map<UUID, Participant> participants = new LinkedHashMap<>();
    final Map<UUID, PlayerSnapshot> snapshots = new HashMap<>();
    final PlacementTracker placements = new PlacementTracker();
    final TaskScheduler tasks = new TaskScheduler();
    final SessionHud hud;
    final SessionEntities entities;
    final SessionFx fx;
    final ParticleBudget particleBudget;
    ArenaBlockTracker blocks;
    final TickTimer tickTimer = new TickTimer(200);
    final List<PendingElimination> pendingEliminations = new ArrayList<>();
    final SessionGameContext context;
    private final Map<GameState, SessionPhase> phases = new EnumMap<>(GameState.class);
    private SessionPhase phase;
    private final List<long[]> ticketedChunks = new ArrayList<>();
    ArcadeGame game;
    long ticks;
    long stateTicks;
    long gameTicks;
    long startedAtMillis;
    final long createdAtMillis = System.currentTimeMillis();
    List<UUID> finalRanking = List.of();
    ArcadeMatchEndEvent.Outcome outcome = ArcadeMatchEndEvent.Outcome.COMPLETED;
    private List<Player> aliveCache = List.of();
    private List<Player> viewerCache = List.of();
    private boolean cachesDirty = true;
    private boolean arenaReleased;
    /** Majority vote to skip the intro; open from loading until the intro ends. One per match. */
    SkipVoteTracker skipVotes;
    /** Whether an intro will play after loading (decided once when loading starts). */
    boolean cinematicPlanned;
    /** Set once the votes reached the threshold; the intro is skipped (or cut short) for everyone. */
    boolean cinematicSkipped;
    private static final int STANDING_SEARCH_RADIUS = 24;
    private final Map<UUID, Long> lastSkipSneak = new HashMap<>();
    private boolean cameraReleasing;
    private boolean finalTwoAnnounced;

    GameSession(ArcadeCore core, GameDefinition definition, Arena arena, SessionOptions options, boolean arenaFixed) {
        this.core = core;
        this.definition = definition;
        this.arena = arena;
        this.world = arena.world();
        this.options = options;
        this.arenaFixed = arenaFixed;
        var snapshot = core.config().current();
        this.settings = snapshot.game(definition.id());
        this.arcade = snapshot.settings();
        this.rewardSettings = snapshot.rewards();
        this.messages = snapshot.messages();
        this.sounds = snapshot.sounds();
        refreshQueueLimit();
        UUID uuid = UUID.randomUUID();
        this.id = uuid.toString();
        this.shortId = abbreviation(definition.id()) + "-" + uuid.toString().substring(0, 4).toUpperCase(Locale.ROOT);
        this.seed = options.seed() != 0 ? options.seed() : uuid.getMostSignificantBits() ^ System.nanoTime();
        this.random = new Random(seed);
        this.hud = new SessionHud(messages.get("hud.sidebar-title", Messages.ph("game", displayName())));
        this.particleBudget = new ParticleBudget(arcade.effects().particleBudgetPerTick());
        this.entities = new SessionEntities(core.plugin(), id, core.entityTag(), arcade.effects().maxDisplayEntities(),
                this::viewers);
        this.fx = new SessionFx(particleBudget, this::viewers, this::effectsOf, () -> ticks);
        this.blocks = new ArenaBlockTracker(world, arena.id(), core.arenaJournal());
        this.context = new SessionGameContext(this);
        this.tasks.errorHandler(ex -> fail("scheduled task", ex));
        phases.put(GameState.QUEUEING, new QueuePhase(this));
        phases.put(GameState.PREPARING, new PreparePhase(this));
        phases.put(GameState.LOADING, new LoadingPhase(this));
        phases.put(GameState.CINEMATIC, new CinematicPhase(this));
        phases.put(GameState.COUNTDOWN, new CountdownPhase(this));
        PlayPhase play = new PlayPhase(this);
        phases.put(GameState.RUNNING, play);
        phases.put(GameState.OVERTIME, play);
        phases.put(GameState.FINISHING, new FinishPhase(this));
        phases.put(GameState.RESTORING, new RestorePhase(this));
        machine.onTransition((from, to) -> {
            stateTicks = 0;
            SessionPhase previous = phase;
            phase = phases.get(to);
            if (previous != null && previous != phase) {
                previous.exit();
            }
            Bukkit.getPluginManager().callEvent(new ArcadeStateChangeEvent(this, from, to));
            core.debug().log("Session " + shortId + " " + from + " -> " + to);
            if (phase != null) {
                phase.enter();
            }
        });
        core.logger().info("Event " + shortId + " created: " + definition.id() + " on arena " + arena.id()
                + " (seed " + seed + ", by " + options.initiator() + ")");
    }

    private static String abbreviation(String gameId) {
        StringBuilder sb = new StringBuilder();
        for (String part : gameId.split("_")) {
            if (!part.isEmpty()) {
                sb.append(Character.toUpperCase(part.charAt(0)));
            }
        }
        return sb.length() == 0 ? "EV" : sb.toString();
    }

    // ------------------------------------------------------------------ lifecycle driving

    /** Opens the invitation queue. */
    public void openQueue() {
        machine.transition(GameState.QUEUEING);
    }

    /** Called once per server tick by the session manager. */
    void tick() {
        if (machine.state().isTerminal()) {
            return;
        }
        tickTimer.begin();
        try {
            ticks++;
            stateTicks++;
            if (machine.state().isInArena()) {
                tasks.tick();
            }
            if (phase != null && !machine.state().isTerminal()) {
                phase.tick();
            }
            if (machine.state().isInArena() && !machine.state().isTerminal()) {
                guardMovementAbilities();
            }
        } catch (RuntimeException ex) {
            fail("session tick", ex);
        } finally {
            tickTimer.end();
        }
    }

    void fail(String where, RuntimeException ex) {
        core.logger().log(Level.SEVERE, "Unexpected exception in " + where + " of event " + shortId
                + " (seed " + seed + "); stopping it safely", ex);
        if (machine.is(GameState.RESTORING)) {
            // the failure happened while returning players: stop() would do nothing now, so make
            // sure nobody is left behind in the arena
            emergencyRestore();
            return;
        }
        stop(StopReason.ERROR);
    }

    /** Returns every participant who is not home yet, synchronously and one by one. */
    private void emergencyRestore() {
        for (Participant participant : participants.values()) {
            Player player = Bukkit.getPlayer(participant.id());
            if (player == null || participant.restored() || player.isDead()) {
                continue;
            }
            try {
                ServerCompat.releaseCamera(player);
                PlayerSnapshot snapshot = snapshots.get(participant.id());
                if (snapshot == null) {
                    continue;
                }
                participant.inTransit(false);
                restoreStateOnly(player, participant);
                if (core.teleporter().teleportNow(player, core.snapshots().returnLocation(snapshot))) {
                    core.committer().commit(participant.id(), id);
                }
                core.sessions().unbind(participant.id(), this);
            } catch (RuntimeException failure) {
                core.logger().log(Level.SEVERE, "Emergency restore failed for " + player.getName()
                        + "; the recovery journal restores them on their next join", failure);
            }
        }
        markCachesDirty();
    }

    void transition(GameState to) {
        machine.transition(to);
    }

    // ------------------------------------------------------------------ arena lock-in

    /** Recomputes how many players the queue may take: what the best arena for them could hold. */
    void refreshQueueLimit() {
        int limit = arenaFixed ? core.arenas().capacityOf(arena).max() : core.arenas().largestCapacity(definition.id(), arena.id());
        queueLimit = Math.max(1, Math.min(limit, settings.maxPlayers()));
    }

    /** Most players this event takes. */
    public int maxPlayers() {
        return queueLimit;
    }

    /** True once the arena is settled for this match; it does not change after that. */
    public boolean isArenaLocked() {
        return arenaLocked;
    }

    public boolean isArenaFixed() {
        return arenaFixed;
    }

    /**
     * The lock-in: the queue has closed and the player count is known, so the arena is settled now and
     * stays settled, whoever leaves later. Returns false if the event had to stop.
     */
    boolean lockInArena() {
        int players = participants.size();
        if (!arenaFixed) {
            ArenaManager.Decision decision = core.arenas().select(definition.id(), players, arena.id(), random);
            if (decision.arena().isEmpty()) {
                core.logger().warning("Event " + shortId + " (" + definition.id() + "): no arena for " + players
                        + " players. " + decision.rejected());
                stop(StopReason.NO_ARENA_FOR_PLAYERS);
                return false;
            }
            Arena chosen = decision.arena().get();
            if (!chosen.id().equals(arena.id())) {
                if (!core.arenas().moveLock(arena.id(), chosen.id())) {
                    core.logger().warning("Event " + shortId + ": arena " + chosen.id() + " was taken; staying on " + arena.id());
                    if (!core.arenas().capacityOf(arena).holds(players)) {
                        stop(StopReason.NO_ARENA_FOR_PLAYERS);
                        return false;
                    }
                } else {
                    bindArena(chosen);
                }
            }
            core.logger().info("Event " + shortId + ": " + players + " players, wanted " + decision.preferredSize()
                    + ", chose " + arena.id() + " (" + arena.profile().size() + ", " + decision.fit() + ")");
        } else if (world == null || arena.world() == null) {
            core.logger().warning("Event " + shortId + ": world of arena " + arena.id() + " is not loaded");
            stop(StopReason.ARENA_INVALID);
            return false;
        } else {
            core.logger().info("Event " + shortId + ": " + players + " players on " + arena.id() + ", set by staff");
        }
        arenaLocked = true;
        fire(new ArcadeArenaSelectedEvent(this, arena.id(), players, !arenaFixed));
        if (!options.testMode()) {
            core.arenas().recordPlayed(definition.id(), arena.id());
            if (arcade.arenaSelection().announce()) {
                for (Participant p : participants.values()) {
                    Player player = Bukkit.getPlayer(p.id());
                    if (player != null) {
                        player.sendMessage(messages.prefixed("match.arena-selected", Messages.ph("arena", arena.displayName()),
                                Messages.ph("players", players)));
                    }
                }
            }
        }
        return true;
    }

    private void bindArena(Arena chosen) {
        arena = chosen;
        world = chosen.world();
        blocks = new ArenaBlockTracker(world, chosen.id(), core.arenaJournal());
    }

    // ------------------------------------------------------------------ queue

    public JoinOutcome join(Player player) {
        if (!machine.is(GameState.QUEUEING)) {
            return JoinOutcome.NOT_OPEN;
        }
        if (queue.contains(player.getUniqueId())) {
            return JoinOutcome.ALREADY_QUEUED;
        }
        if (queue.size() >= maxPlayers()) {
            return JoinOutcome.FULL;
        }
        ArcadeQueueJoinEvent event = new ArcadeQueueJoinEvent(this, player);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            if (event.denyReason() != null) {
                player.sendMessage(event.denyReason());
            }
            return JoinOutcome.DENIED;
        }
        queue.add(player.getUniqueId());
        core.sessions().bind(player.getUniqueId(), this);
        if (arcade.queue().showBossBar()) {
            hud.showBossBar(player);
        }
        sounds.play(player, SoundIds.QUEUE_JOIN);
        if (sounds.detectsPack() && PackStatus.of(player) == PackStatus.State.FAILED) {
            player.sendMessage(messages.prefixed("queue.no-pack"));
        }
        return JoinOutcome.JOINED;
    }

    /** Leaves the queue (only while queueing). */
    public boolean leaveQueue(Player player) {
        if (!machine.is(GameState.QUEUEING) || !queue.remove(player.getUniqueId())) {
            return false;
        }
        hud.hideBossBar(player);
        core.sessions().unbind(player.getUniqueId(), this);
        sounds.play(player, SoundIds.QUEUE_LEAVE);
        fire(new ArcadeQueueLeaveEvent(this, player));
        return true;
    }

    // ------------------------------------------------------------------ participants & caches

    void markCachesDirty() {
        cachesDirty = true;
    }

    private void rebuildCaches() {
        if (!cachesDirty) {
            return;
        }
        List<Player> alive = new ArrayList<>();
        List<Player> viewers = new ArrayList<>();
        for (Participant p : participants.values()) {
            if (p.hasLeft() || !p.inArena()) {
                continue;
            }
            Player player = Bukkit.getPlayer(p.id());
            if (player == null) {
                continue;
            }
            viewers.add(player);
            if (p.isAlive()) {
                alive.add(player);
            }
        }
        aliveCache = Collections.unmodifiableList(alive);
        viewerCache = Collections.unmodifiableList(viewers);
        cachesDirty = false;
    }

    public List<Player> alivePlayers() {
        rebuildCaches();
        return aliveCache;
    }

    public List<Player> viewers() {
        rebuildCaches();
        return viewerCache;
    }

    public Participant participant(UUID playerId) {
        return participants.get(playerId);
    }

    public boolean isAlive(UUID playerId) {
        Participant p = participants.get(playerId);
        return p != null && p.isAlive() && p.inArena();
    }

    public boolean isQueued(UUID playerId) {
        return queue.contains(playerId);
    }

    public ArcadeGame game() {
        return game;
    }

    PlayerSnapshot snapshot(UUID playerId) {
        return snapshots.get(playerId);
    }

    // ------------------------------------------------------------------ eliminations & finishing

    void requestElimination(Player player, String causeKey) {
        if (!machine.state().isPlaying() || !isAlive(player.getUniqueId())) {
            return;
        }
        for (PendingElimination pending : pendingEliminations) {
            if (pending.playerId().equals(player.getUniqueId())) {
                return;
            }
        }
        pendingEliminations.add(new PendingElimination(player.getUniqueId(), causeKey, player.getLocation()));
    }

    /**
     * Applies this tick's eliminations. If they would eliminate every remaining player, the one
     * with the best tie-break survives, so a match always has a winner.
     */
    void processEliminations() {
        if (pendingEliminations.isEmpty()) {
            return;
        }
        List<PendingElimination> batch = new ArrayList<>(pendingEliminations);
        pendingEliminations.clear();
        batch.removeIf(p -> !isAlive(p.playerId()));
        if (batch.isEmpty()) {
            return;
        }
        if (options.qa() != null) {
            for (PendingElimination pending : batch) {
                Player player = Bukkit.getPlayer(pending.playerId());
                if (player != null) {
                    player.sendMessage(messages.prefixed("qa.would-eliminate", Messages.comp("reason",
                            context.message(pending.causeKey(), Messages.ph("player", player.getName())))));
                    if ("fell".equals(pending.causeKey())) {
                        // nothing eliminates a QA tester: without this one who fell off kept falling
                        // through the void, told "would be eliminated" every check, until they stopped the run
                        returnToSpawn(player);
                        Location landing = standingSpotNear(player.getLocation());
                        if (landing != null) {
                            core.teleporter().teleportNow(player, landing);
                        }
                    }
                }
            }
            return;
        }
        Map<UUID, Double> tieBreak = new HashMap<>();
        for (PendingElimination p : batch) {
            tieBreak.put(p.playerId(), game.tieBreakScore(p.playerId()) + random.nextDouble() * 1.0E-6);
        }
        batch.sort(Comparator.comparingDouble(p -> tieBreak.get(p.playerId())));
        if (batch.size() >= alivePlayers().size()) {
            batch.remove(batch.size() - 1);
        }
        for (PendingElimination pending : batch) {
            applyElimination(pending);
        }
    }

    /** Puts a player back on their own spawn (or the arena centre), with no fall damage or speed carried over. */
    void returnToSpawn(Player player) {
        Participant participant = participants.get(player.getUniqueId());
        Location back = participant != null && participant.spawn() != null ? participant.spawn()
                : arena.center().toLocation(world);
        player.setFallDistance(0f);
        player.setVelocity(new Vector());
        core.teleporter().teleportNow(player, back);
    }

    /**
     * The nearest place in the arena where a player can stand, highest floor first, for a QA tester
     * whose spawn may have collapsed. Null if no floor is left. Only runs when a tester falls out.
     */
    private Location standingSpotNear(Location from) {
        int cx = from.getBlockX();
        int cz = from.getBlockZ();
        int top = from.getBlockY();
        int bottom = (int) Math.ceil(arena.voidLevel());
        for (int r = 0; r <= STANDING_SEARCH_RADIUS; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    for (int y = top; y > bottom; y--) {
                        if (world.getBlockAt(cx + dx, y - 1, cz + dz).getType().isSolid()
                                && !world.getBlockAt(cx + dx, y, cz + dz).getType().isSolid()
                                && !world.getBlockAt(cx + dx, y + 1, cz + dz).getType().isSolid()) {
                            return new Location(world, cx + dx + 0.5, y, cz + dz + 0.5, from.getYaw(), from.getPitch());
                        }
                    }
                }
            }
        }
        return null;
    }

    private void applyElimination(PendingElimination pending) {
        Participant participant = participants.get(pending.playerId());
        Player player = Bukkit.getPlayer(pending.playerId());
        if (participant == null || player == null) {
            return;
        }
        participant.markEliminated(gameTicks);
        placements.recordElimination(pending.playerId());
        markCachesDirty();
        int remaining = alivePlayers().size();
        try {
            game.eliminationEffect(player, pending.at());
        } catch (RuntimeException ex) {
            core.logger().log(Level.WARNING, "Elimination effect failed in " + definition.id(), ex);
        }
        hud.glow(player, SessionHud.Glow.NONE);
        core.spectators().makeSpectator(this, player);
        game.onEliminated(player);
        int place = remaining + 1;
        sounds.play(player, SoundIds.ELIMINATION_SELF);
        SessionHud.title(player, messages.get("match.eliminated-title"), eliminatedSubtitle(pending.causeKey(), place),
                4, 40, 10);
        broadcast(messages.prefixed("match.eliminated-broadcast",
                Messages.comp("reason", context.message(pending.causeKey(), Messages.ph("player", player.getName()))),
                Messages.ph("player", player.getName()), Messages.ph("remaining", remaining)));
        if (remaining == 2 && !finalTwoAnnounced && context.startingCount() > 2) {
            finalTwoAnnounced = true;
            sounds.play(viewers(), SoundIds.FINAL_PHASE);
            for (Player p : viewers()) {
                p.sendActionBar(messages.get("match.final-two"));
            }
        }
        Bukkit.getPluginManager().callEvent(new ArcadePlayerEliminatedEvent(this, player, pending.causeKey(), remaining));
    }

    /** "THE EYE SAW YOU • #4" when the game has a line for the cause, else the placement line. */
    Component eliminatedSubtitle(String causeKey, int place) {
        String key = "games." + definition.id() + ".out." + causeKey;
        if (messages.has(key)) {
            return messages.get("match.eliminated-subtitle-reason", Messages.comp("reason", messages.get(key)),
                    Messages.ph("place", place));
        }
        return messages.get("match.eliminated-subtitle", Messages.ph("place", place));
    }

    /** Effects profile used to render for a viewer (QA previews can force one for comparisons). */
    EffectsProfile effectsOf(Player player) {
        if (options.qa() != null && options.qa().effects() != null) {
            return options.qa().effects();
        }
        return core.profiles().effects(player);
    }

    // ------------------------------------------------------------------ visual QA previews

    private void requireQa() {
        if (options.qa() == null) {
            throw new IllegalStateException("Only available in QA preview sessions");
        }
    }

    /** QA: plays the game's elimination presentation on the player without eliminating them. */
    public void qaPreviewElimination(Player player, String causeKey) {
        requireQa();
        if (!machine.state().isPlaying() || game == null) {
            return;
        }
        try {
            game.eliminationEffect(player, player.getLocation());
        } catch (RuntimeException ex) {
            core.logger().log(Level.WARNING, "Elimination effect failed in " + definition.id(), ex);
        }
        sounds.play(player, SoundIds.ELIMINATION_SELF);
        SessionHud.title(player, messages.get("match.eliminated-title"), eliminatedSubtitle(causeKey, 2), 4, 40, 10);
        player.sendMessage(messages.prefixed("match.eliminated-broadcast",
                Messages.comp("reason", context.message(causeKey, Messages.ph("player", player.getName()))),
                Messages.ph("player", player.getName()), Messages.ph("remaining", 1)));
        Participant participant = participants.get(player.getUniqueId());
        GameMode before = player.getGameMode();
        player.setGameMode(GameMode.SPECTATOR);
        tasks.later(50, () -> {
            if (player.isOnline() && participant != null && !participant.restored() && machine.state().isInArena()) {
                player.setGameMode(before);
                Location spawn = participant.spawn();
                if (spawn != null) {
                    core.teleporter().teleportNow(player, spawn);
                }
            }
        });
    }

    /** QA: ends the match with the player as the winner (visual only; QA sessions never pay or record). */
    public void qaVictory(Player player) {
        requireQa();
        finishMatch(List.of(player.getUniqueId()));
    }

    /** QA: ends the preview and returns everyone home. */
    public void qaFinish() {
        if (options.qa() != null) {
            stop(StopReason.QA_DONE);
        }
    }

    /** Ticks since GO (0 before the match runs). */
    public long gameTicks() {
        return gameTicks;
    }

    /** Ends the match with the given surviving ranking. */
    void finishMatch(List<UUID> survivorsBestFirst) {
        if (!machine.state().isPlaying()) {
            return;
        }
        List<UUID> survivors = new ArrayList<>(survivorsBestFirst);
        for (Player p : alivePlayers()) {
            if (!survivors.contains(p.getUniqueId())) {
                survivors.add(p.getUniqueId());
            }
        }
        survivors.removeIf(id -> !isAlive(id));
        finalRanking = placements.ranking(survivors);
        outcome = ArcadeMatchEndEvent.Outcome.COMPLETED;
        machine.transition(GameState.FINISHING);
    }

    void enterOvertime() {
        if (machine.is(GameState.RUNNING)) {
            machine.transition(GameState.OVERTIME);
        }
    }

    /** Staff/QA shortcut: starts overtime now. Returns false when the match is not running. */
    public boolean forceOvertime() {
        if (!machine.is(GameState.RUNNING)) {
            return false;
        }
        enterOvertime();
        return true;
    }

    // ------------------------------------------------------------------ leaving

    /** Handles a participant or queued player disconnecting. */
    public void handleQuit(Player player) {
        UUID id = player.getUniqueId();
        GameState state = machine.state();
        if (queue.contains(id) && state == GameState.QUEUEING) {
            queue.remove(id);
            hud.hideBossBar(player);
            core.sessions().unbind(id, this);
            fire(new ArcadeQueueLeaveEvent(this, player));
            return;
        }
        Participant participant = participants.get(id);
        if (participant == null) {
            return;
        }
        if (state == GameState.PREPARING) {
            dropBeforeArena(participant);
            return;
        }
        markLeft(participant);
        if (participant.inArena() && !participant.restored()) {
            restoreStateOnly(player, participant);
        }
        core.sessions().unbind(id, this);
    }

    /** Voluntary leave with {@code /minigame leave}. Forfeits and returns the player home now. */
    public boolean leave(Player player) {
        UUID id = player.getUniqueId();
        if (leaveQueue(player)) {
            return true;
        }
        Participant participant = participants.get(id);
        if (participant == null || participant.restored()) {
            return false;
        }
        if (machine.is(GameState.PREPARING)) {
            dropBeforeArena(participant);
            return true;
        }
        markLeft(participant);
        if (participant.inArena()) {
            restorePlayer(player, participant);
        }
        if (!participant.inTransit()) {
            core.sessions().unbind(id, this);
        }
        return true;
    }

    /**
     * Another plugin or a command is teleporting the player away. The player forfeits, gets their
     * own state back and keeps the new destination.
     */
    public void releaseForExternalTeleport(Player player) {
        UUID id = player.getUniqueId();
        Participant participant = participants.get(id);
        if (participant == null || participant.restored()) {
            return;
        }
        if (machine.is(GameState.PREPARING)) {
            dropBeforeArena(participant);
            player.sendMessage(messages.prefixed("match.left-external", Messages.ph("game", displayName())));
            return;
        }
        markLeft(participant);
        detachCameras(player);
        if (participant.inArena()) {
            restoreStateOnly(player, participant);
            core.committer().commit(id, this.id);
        }
        core.sessions().unbind(id, this);
        player.sendMessage(messages.prefixed("match.left-external", Messages.ph("game", displayName())));
    }

    private void markLeft(Participant participant) {
        if (participant.isAlive()) {
            // once the result stands, leaving is just going home: no forfeit, no broken streak
            boolean decided = machine.is(GameState.FINISHING) || machine.is(GameState.RESTORING);
            participant.markLeft();
            if (decided) {
                markCachesDirty();
                return;
            }
            placements.recordLeave(participant.id());
            markCachesDirty();
            if (phase instanceof CinematicPhase cinematic) {
                cinematic.playerLeft(participant.id());
            }
            if (skipVotes != null) {
                // a player who is gone never counts towards the requirement, voted or not
                skipVotes.removeEligible(participant.id());
                lastSkipSneak.remove(participant.id());
                refreshSkipVotes();
            }
            if (game != null && machine.state().isInArena()) {
                try {
                    game.onLeave(participant.id());
                } catch (RuntimeException ex) {
                    core.logger().log(Level.WARNING, "Game leave handler failed", ex);
                }
            }
            if (!options.testMode()) {
                String name = participant.name();
                String gameId = definition.id();
                core.profiles().update(participant.id(), name, data -> {
                    StatsRecorder.recordLeave(data, gameId);
                    StreakPolicy.breakStreak(data);
                });
            }
            Player online = Bukkit.getPlayer(participant.id());
            broadcast(messages.prefixed("match.left-broadcast", Messages.ph("player", participant.name()),
                    Messages.ph("remaining", alivePlayers().size())));
            if (online != null) {
                online.sendMessage(messages.prefixed("match.you-forfeited", Messages.ph("game", displayName())));
            }
        } else if (!participant.hasLeft() && participant.status() == Participant.Status.ELIMINATED) {
            markCachesDirty();
        }
    }

    /** Removes a participant whose own state was never touched (still preparing). */
    void dropBeforeArena(Participant participant) {
        participants.remove(participant.id());
        PlayerSnapshot snapshot = snapshots.remove(participant.id());
        core.snapshots().forgetScoreboard(participant.id());
        if (snapshot != null) {
            core.journal().delete(participant.id(), id);
        }
        core.sessions().unbind(participant.id(), this);
        markCachesDirty();
    }

    /** Restores everything except location (used on disconnect; location is restored on rejoin). */
    void restoreStateOnly(Player player, Participant participant) {
        PlayerSnapshot snapshot = snapshots.get(participant.id());
        hud.detach(player);
        core.snapshots().unfreeze(player);
        if (snapshot == null) {
            core.logger().severe("No snapshot in memory for " + player.getName() + " in event " + shortId
                    + "; relying on the recovery journal");
            return;
        }
        core.snapshots().restoreState(player, snapshot);
        participant.restored(true);
        participant.inArena(false);
        markCachesDirty();
    }

    /**
     * Returns the player to where they came from and applies their own state once they arrive.
     * Until then they keep the protected arena state and stay bound to this session, so nothing can
     * fall, burn or be dropped in the arena while the asynchronous teleport loads the destination.
     */
    void restorePlayer(Player player, Participant participant) {
        PlayerSnapshot snapshot = snapshots.get(participant.id());
        if (snapshot == null) {
            core.logger().severe("No snapshot in memory for " + player.getName() + " in event " + shortId);
            participant.restored(true);
            return;
        }
        if (player.isDead()) {
            participant.inArena(false);
            markCachesDirty();
            return;
        }
        if (participant.inTransit()) {
            return;
        }
        detachCameras(player);
        hud.detach(player);
        core.snapshots().unfreeze(player);
        player.setVelocity(new Vector());
        player.setFallDistance(0f);
        participant.inTransit(true);
        returnHome(player, participant, snapshot, 0);
    }

    /**
     * Releases spectator cameras around a player who is about to be teleported home. Paper carries
     * every spectator riding a player's camera along with that player's teleport, which would pull
     * other participants to this player's home location (their base).
     */
    void detachCameras(Player leaving) {
        ServerCompat.releaseCamera(leaving);
        for (UUID id : participants.keySet()) {
            Player other = Bukkit.getPlayer(id);
            if (other != null && other != leaving && leaving.equals(other.getSpectatorTarget())) {
                ServerCompat.releaseCamera(other);
            }
        }
    }

    private void returnHome(Player player, Participant participant, PlayerSnapshot snapshot, int attempt) {
        Location destination = core.snapshots().returnLocation(snapshot);
        core.teleporter().teleport(player, destination).whenCompleteAsync((ok, ex) -> {
            if (!player.isOnline()) {
                // The quit handler restored the state; the journal returns them home on their next join.
                participant.inTransit(false);
                return;
            }
            if (Boolean.TRUE.equals(ok) && ex == null) {
                arrive(player, participant, snapshot, true);
                return;
            }
            if (attempt < 2) {
                core.logger().warning("Teleport home failed for " + player.getName() + " (attempt " + (attempt + 1)
                        + "), retrying");
                returnHome(player, participant, snapshot, attempt + 1);
            } else {
                core.logger().severe("Could not return " + player.getName() + " to " + destination
                        + "; sending them to the main world spawn. Their snapshot stays on disk for staff review.");
                core.teleporter().teleportNow(player, Bukkit.getWorlds().get(0).getSpawnLocation());
                arrive(player, participant, snapshot, false);
            }
        }, core.mainThread());
    }

    /** Fires an API event; another plugin's failure never breaks the match. */
    void fire(Event event) {
        try {
            Bukkit.getPluginManager().callEvent(event);
        } catch (RuntimeException ex) {
            core.logger().log(Level.WARNING, "A plugin failed while handling " + event.getEventName(), ex);
        }
    }

    /** Applies the own state at the destination and releases the player from this session. */
    private void arrive(Player player, Participant participant, PlayerSnapshot snapshot, boolean deleteJournal) {
        participant.inTransit(false);
        if (!participant.restored()) {
            core.snapshots().restoreState(player, snapshot);
            participant.restored(true);
            participant.inArena(false);
        }
        player.setVelocity(new Vector());
        // the journal goes only once the restored state is on disk: a crash before the server's
        // next player-data save would otherwise lose both
        if (deleteJournal) {
            core.committer().commit(snapshot.playerId(), snapshot.sessionId());
        }
        core.sessions().unbind(participant.id(), this);
        markCachesDirty();
        sounds.play(player, SoundIds.RETURN_HOME);
        // rewards that wait for the player to be home (items, XP, player commands) are delivered now
        Bukkit.getScheduler().runTaskLater(core.plugin(), () -> {
            if (player.isOnline() && core.sessions().sessionOf(player) == null) {
                core.rewards().retryPending(player);
            }
        }, 10L);
    }

    /** Completes a deferred restore once a dead participant respawned. */
    public void handleRespawned(Player player) {
        Participant participant = participants.get(player.getUniqueId());
        if (participant == null || participant.restored()) {
            return;
        }
        if (machine.state().isInArena() && !participant.hasLeft()) {
            return;
        }
        restorePlayer(player, participant);
    }

    // ------------------------------------------------------------------ stopping

    /** Stops the event early. Players are returned home; no rewards are granted. */
    public void stop(StopReason reason) {
        GameState state = machine.state();
        if (state == GameState.CLOSED || state == GameState.RESTORING) {
            return;
        }
        outcome = reason == StopReason.ERROR ? ArcadeMatchEndEvent.Outcome.ERROR : ArcadeMatchEndEvent.Outcome.CANCELLED;
        String key = switch (reason) {
            case ADMIN -> "match.stopped-admin";
            case NOT_ENOUGH_PLAYERS -> "queue.not-enough";
            case ARENA_INVALID -> "match.stopped-arena";
            case NO_ARENA_FOR_PLAYERS -> "match.stopped-no-arena";
            case ERROR -> "match.stopped-error";
            case SHUTDOWN -> "match.stopped-shutdown";
            case QA_DONE -> "qa.preview-done";
        };
        Component message = messages.prefixed(key, Messages.ph("game", displayName()));
        if (state == GameState.IDLE || state == GameState.QUEUEING) {
            for (UUID id : queue) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) {
                    p.sendMessage(message);
                    hud.hideBossBar(p);
                }
            }
            close();
            return;
        }
        if (state == GameState.PREPARING) {
            for (Participant p : new ArrayList<>(participants.values())) {
                Player player = Bukkit.getPlayer(p.id());
                if (player != null) {
                    player.sendMessage(message);
                }
                dropBeforeArena(p);
            }
            close();
            return;
        }
        broadcast(message);
        machine.transition(GameState.RESTORING);
    }

    /** Synchronous emergency teardown for plugin disable / server stop. */
    public void shutdownNow() {
        GameState state = machine.state();
        if (state == GameState.CLOSED) {
            return;
        }
        if (state == GameState.IDLE || state == GameState.QUEUEING || state == GameState.PREPARING) {
            for (Participant p : new ArrayList<>(participants.values())) {
                participants.remove(p.id());
                if (snapshots.remove(p.id()) != null) {
                    core.journal().deleteNow(p.id(), id);
                }
            }
            for (UUID id : queue) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) {
                    hud.hideBossBar(p);
                }
            }
            close();
            return;
        }
        outcome = ArcadeMatchEndEvent.Outcome.CANCELLED;
        for (Participant participant : participants.values()) {
            Player player = Bukkit.getPlayer(participant.id());
            if (player == null || participant.restored()) {
                continue;
            }
            PlayerSnapshot snapshot = snapshots.get(participant.id());
            if (snapshot == null) {
                continue;
            }
            try {
                player.sendMessage(messages.prefixed("match.stopped-shutdown", Messages.ph("game", displayName())));
                if (player.isDead()) {
                    continue;
                }
                restoreStateOnly(player, participant);
                if (core.teleporter().teleportNow(player, core.snapshots().returnLocation(snapshot))
                        && ServerCompat.savePlayerData(player)) {
                    core.journal().deleteNow(participant.id(), id);
                }
            } catch (RuntimeException ex) {
                core.logger().log(Level.SEVERE, "Emergency restore failed for " + player.getName()
                        + "; the recovery journal will restore them on next join", ex);
            }
        }
        if (machine.canTransition(GameState.RESTORING)) {
            machine.transition(GameState.RESTORING);
        }
        blocks.restoreAllNow();
        arenaReleased = true;
        core.arenas().release(arena.id());
        close();
    }

    /**
     * Loads every chunk of the arena asynchronously and holds it with a plugin ticket for the rest of
     * the event, so preparation and gameplay never load arena chunks on the server thread.
     */
    CompletableFuture<Void> loadArenaChunks() {
        Cuboid b = arena.bounds();
        List<CompletableFuture<?>> loads = new ArrayList<>();
        for (int cx = b.minX() >> 4; cx <= b.maxX() >> 4; cx++) {
            for (int cz = b.minZ() >> 4; cz <= b.maxZ() >> 4; cz++) {
                int x = cx;
                int z = cz;
                CompletableFuture<?> load;
                try {
                    load = world.getChunkAtAsync(x, z).thenAcceptAsync(chunk -> {
                        if (!machine.is(GameState.CLOSED) && chunk.addPluginChunkTicket(core.plugin())) {
                            ticketedChunks.add(new long[] {x, z});
                        }
                    }, core.mainThread());
                } catch (RuntimeException unsupported) {
                    // server implementations without asynchronous chunk loading load on first access
                    load = CompletableFuture.completedFuture(null);
                }
                loads.add(load.exceptionally(ex -> {
                    core.logger().log(Level.WARNING, "Could not preload arena chunk " + x + "," + z + " of " + arena.id(), ex);
                    return null;
                }));
            }
        }
        return CompletableFuture.allOf(loads.toArray(CompletableFuture[]::new));
    }

    private void releaseArenaChunks() {
        for (long[] c : ticketedChunks) {
            try {
                world.removePluginChunkTicket((int) c[0], (int) c[1], core.plugin());
            } catch (RuntimeException ex) {
                core.logger().log(Level.FINE, "Chunk ticket release failed", ex);
            }
        }
        ticketedChunks.clear();
    }

    /** Final cleanup: entities, tasks, HUD, blocks, arena lock. */
    void close() {
        if (machine.is(GameState.CLOSED)) {
            return;
        }
        tasks.close();
        releaseArenaChunks();
        if (game != null) {
            try {
                game.cleanup();
            } catch (RuntimeException ex) {
                core.logger().log(Level.WARNING, "Game cleanup failed for " + definition.id(), ex);
            }
        }
        entities.removeAll();
        List<Player> online = new ArrayList<>();
        for (UUID id : participants.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                online.add(p);
            }
        }
        for (UUID id : queue) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                online.add(p);
            }
        }
        hud.dispose(online);
        if (!arenaReleased) {
            arenaReleased = true;
            if (blocks.hasProtectedRegions() && core.plugin().isEnabled()) {
                blocks.restoreAll(core.plugin(), 2000, () -> core.arenas().release(arena.id()));
            } else {
                blocks.restoreAllNow();
                core.arenas().release(arena.id());
            }
        }
        GameState before = machine.state();
        machine.transition(GameState.CLOSED);
        core.sessions().unregister(this);
        if (before.hasFrozenParticipants() || before == GameState.RESTORING) {
            Bukkit.getPluginManager().callEvent(new ArcadeMatchEndEvent(this, finalRanking, outcome));
            recordMatch();
        }
        core.logger().info("Event " + shortId + " closed (" + outcome + ", " + participants.size() + " players)");
    }

    private void recordMatch() {
        if (options.testMode() || startedAtMillis == 0) {
            return;
        }
        UUID winner = finalRanking.isEmpty() ? null : finalRanking.get(0);
        StorageBackend.MatchRecord record = new StorageBackend.MatchRecord(id, definition.id(), arena.id(),
                startedAtMillis, System.currentTimeMillis(), participants.size(), winner, seed, outcome.name());
        core.storage().submit("record match", b -> {
            b.recordMatch(record);
            return null;
        });
    }

    // ------------------------------------------------------------------ messaging helpers

    void broadcast(Component message) {
        for (Player p : viewers()) {
            p.sendMessage(message);
        }
    }

    public String displayName() {
        return messages.has("games." + definition.id() + ".name")
                ? PlainTextComponentSerializer.plainText()
                .serialize(messages.get("games." + definition.id() + ".name"))
                : definition.displayName();
    }

    Component gameMessage(String key, TagResolver... resolvers) {
        String full = "games." + definition.id() + "." + key;
        if (messages.has(full)) {
            return messages.get(full, resolvers);
        }
        return messages.get("games.common." + key, resolvers);
    }

    // ------------------------------------------------------------------ SessionView

    @Override
    public String id() {
        return id;
    }

    @Override
    public String shortId() {
        return shortId;
    }

    @Override
    public String gameId() {
        return definition.id();
    }

    @Override
    public String gameDisplayName() {
        return displayName();
    }

    @Override
    public String arenaId() {
        return arena.id();
    }

    @Override
    public GameState state() {
        return machine.state();
    }

    @Override
    public Set<UUID> queued() {
        return Collections.unmodifiableSet(queue);
    }

    @Override
    public Set<UUID> participants() {
        return Collections.unmodifiableSet(participants.keySet());
    }

    @Override
    public List<UUID> alive() {
        List<UUID> out = new ArrayList<>();
        for (Player p : alivePlayers()) {
            out.add(p.getUniqueId());
        }
        return out;
    }

    @Override
    public int secondsUntilStart() {
        if (!machine.is(GameState.QUEUEING) || !(phase instanceof QueuePhase q)) {
            return -1;
        }
        return q.secondsLeft();
    }

    @Override
    public long elapsedSeconds() {
        return gameTicks / Ticks.PER_SECOND;
    }

    @Override
    public boolean isTestSession() {
        return options.testMode();
    }

    public GameDefinition definition() {
        return definition;
    }

    public Arena arena() {
        return arena;
    }

    public GameSettings settings() {
        return settings;
    }

    public SessionHud hud() {
        return hud;
    }

    public SessionEntities entities() {
        return entities;
    }

    public ParticleBudget particleBudget() {
        return particleBudget;
    }

    public TickTimer tickTimer() {
        return tickTimer;
    }

    public TaskScheduler tasks() {
        return tasks;
    }

    public long seed() {
        return seed;
    }

    public ArenaBlockTracker blocks() {
        return blocks;
    }

    public Collection<Participant> participantStates() {
        return Collections.unmodifiableCollection(participants.values());
    }

    public boolean isCinematic() {
        return machine.is(GameState.CINEMATIC);
    }

    /**
     * Survival flight, gliding and leftover "allow flight" are never kept by alive participants in an
     * arena: only a game's double-jump grant may set allow flight, and actual flying is switched off
     * at once (it is how a double jump is detected, never a way to hover over a vanished floor).
     */
    void guardMovementAbilities() {
        boolean playing = machine.state().isPlaying();
        for (Participant participant : participants.values()) {
            if (!participant.isAlive() || participant.hasLeft() || !participant.inArena()
                    || participant.watchingCinematic()) {
                continue;
            }
            Player p = Bukkit.getPlayer(participant.id());
            if (p == null || p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.CREATIVE) {
                continue;
            }
            // while the session holds a player in place (loading, countdown, the finish) allow-flight only
            // keeps a client held in mid-air from being kicked for floating; toggling flight stays cancelled
            boolean granted = isMovementLocked(participant.id());
            if (!granted && playing && game != null) {
                try {
                    granted = game.grantsFlight(p);
                } catch (RuntimeException ex) {
                    granted = false;
                }
            }
            if (p.isFlying()) {
                p.setFlying(false);
            }
            if (p.getAllowFlight() != granted) {
                p.setAllowFlight(granted);
            }
            if (p.isGliding()) {
                p.setGliding(false);
            }
        }
    }

    /** Whether skip votes are accepted now: an intro is planned or playing and not skipped yet. */
    public boolean isSkipVoteOpen() {
        return skipVotes != null && cinematicPlanned && !cinematicSkipped && !cameraReleasing
                && (machine.is(GameState.LOADING) || machine.is(GameState.CINEMATIC));
    }

    /**
     * The intro is over and the arcade itself is taking the players off the camera. Paper reports that
     * as a player leaving the camera, the same event as a sneak, twice within the double-sneak window:
     * it must neither count as a skip vote nor be cancelled.
     */
    public boolean isCameraReleasing() {
        return cameraReleasing;
    }

    void cameraReleasing(boolean releasing) {
        cameraReleasing = releasing;
    }

    /** Skip votes cast in this match so far. */
    public int skipVoteCount() {
        return skipVotes == null ? 0 : skipVotes.votes();
    }

    /** Opens skip voting for this match with every participant in the arena as an eligible voter. */
    void openSkipVoting(boolean planned) {
        cinematicPlanned = planned;
        cinematicSkipped = false;
        cameraReleasing = false;
        skipVotes = new SkipVoteTracker(arcade.cinematics().skipThreshold());
        lastSkipSneak.clear();
        for (Participant participant : participants.values()) {
            if (participant.isAlive() && !participant.hasLeft()) {
                skipVotes.addEligible(participant.id());
            }
        }
    }

    /** A vote to skip the intro (command, click or double sneak); duplicates are ignored. */
    public void voteSkip(Player player) {
        if (!isSkipVoteOpen()) {
            return;
        }
        if (skipVotes.vote(player.getUniqueId())) {
            sounds.play(player, SoundIds.CINEMATIC_SKIP);
            player.sendActionBar(messages.get("cinematic.voted"));
            refreshSkipVotes();
        } else if (skipVotes.hasVoted(player.getUniqueId())) {
            player.sendActionBar(messages.get("cinematic.already-voted"));
        }
    }

    /** Sneak press while voting is open (double-sneak skip detection). */
    public void cinematicSneak(Player player) {
        if (!isSkipVoteOpen()) {
            return;
        }
        long now = System.currentTimeMillis();
        Long previous = lastSkipSneak.put(player.getUniqueId(), now);
        if (previous != null && now - previous <= arcade.cinematics().doubleSneakWindowMillis()) {
            lastSkipSneak.remove(player.getUniqueId());
            voteSkip(player);
        }
    }

    /** Redraws the skip bar and marks the intro skipped once enough players voted. */
    void refreshSkipVotes() {
        if (skipVotes == null || !cinematicPlanned) {
            return;
        }
        int votes = skipVotes.votes();
        int required = skipVotes.required();
        hud.skipBar(messages.get(cinematicSkipped ? "cinematic.skip-bar-done" : "cinematic.skip-bar",
                Messages.ph("votes", votes), Messages.ph("required", required)),
                required == 0 ? 0f : votes / (float) required);
        if (!cinematicSkipped && skipVotes.shouldSkip()) {
            cinematicSkipped = true;
            hud.skipBar(messages.get("cinematic.skip-bar-done", Messages.ph("votes", votes),
                    Messages.ph("required", required)), 1f);
        }
    }

    void showSkipBar(boolean show) {
        for (Player p : viewers()) {
            if (show) {
                hud.showSkipBar(p);
            } else {
                hud.hideSkipBar(p);
            }
        }
    }

    /** Players frozen in place during protected phases. */
    public boolean isMovementLocked(UUID playerId) {
        GameState s = machine.state();
        Participant p = participants.get(playerId);
        if (p == null || !p.inArena() || !p.isAlive()) {
            return false;
        }
        return s == GameState.LOADING || s == GameState.COUNTDOWN || s == GameState.FINISHING
                || s == GameState.CINEMATIC && !p.watchingCinematic();
    }

    public long ticks() {
        return ticks;
    }

    public ArcadeCore core() {
        return core;
    }

    /** Final ranking (best first), empty until the match finished. */
    public List<UUID> finalRanking() {
        return Collections.unmodifiableList(finalRanking);
    }

    public SessionOptions options() {
        return options;
    }
}
