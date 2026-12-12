package com.cuffcl.arcade.session;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.state.GameState;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/**
 * Owns all sessions and the single repeating task that ticks them. Player-to-session lookup is a
 * hash map, so event listeners can reject non-participants in constant time.
 */
public final class SessionManager {

    private final ArcadeCore core;
    private final Map<String, GameSession> sessions = new LinkedHashMap<>();
    private final Map<UUID, GameSession> byPlayer = new HashMap<>();
    private BukkitTask ticker;

    public SessionManager(ArcadeCore core) {
        this.core = core;
    }

    public void start() {
        ticker = Bukkit.getScheduler().runTaskTimer(core.plugin(), this::tickAll, 1L, 1L);
    }

    private void tickAll() {
        if (sessions.isEmpty()) {
            return;
        }
        core.debug().managerTimer().begin();
        for (GameSession session : new ArrayList<>(sessions.values())) {
            try {
                session.tick();
            } catch (RuntimeException ex) {
                core.logger().log(Level.SEVERE, "Session " + session.shortId() + " crashed while ticking", ex);
                forceClose(session);
            }
        }
        core.debug().managerTimer().end();
    }

    private void forceClose(GameSession session) {
        try {
            session.shutdownNow();
        } catch (RuntimeException ex) {
            core.logger().log(Level.SEVERE, "Emergency shutdown of session " + session.shortId() + " failed", ex);
            sessions.remove(session.id());
            byPlayer.values().removeIf(s -> s == session);
            core.arenas().release(session.arenaId());
        }
    }

    /** Creates a session and opens its queue (or skips straight to preparing in test mode). */
    public GameSession create(GameDefinition definition, Arena arena, SessionOptions options) {
        return create(definition, arena, options, true);
    }

    /**
     * Creates a session and opens its queue.
     *
     * @param arenaFixed true: the event stays on this arena. False: this arena is only held while the
     *                   queue is open and the arena is chosen for the real player count when it closes.
     */
    public GameSession create(GameDefinition definition, Arena arena, SessionOptions options, boolean arenaFixed) {
        if (!core.arenas().lock(arena.id())) {
            throw new IllegalStateException("Arena " + arena.id() + " is already in use");
        }
        GameSession session;
        try {
            session = new GameSession(core, definition, arena, options, arenaFixed);
        } catch (RuntimeException ex) {
            core.arenas().release(arena.id());
            throw ex;
        }
        sessions.put(session.id(), session);
        session.openQueue();
        return session;
    }

    void bind(UUID playerId, GameSession session) {
        byPlayer.put(playerId, session);
    }

    void unbind(UUID playerId, GameSession session) {
        byPlayer.remove(playerId, session);
    }

    void unregister(GameSession session) {
        sessions.remove(session.id());
        byPlayer.values().removeIf(s -> s == session);
    }

    /** Session the player is queued in or playing in, or {@code null}. Constant time. */
    public GameSession sessionOf(UUID playerId) {
        return byPlayer.get(playerId);
    }

    public GameSession sessionOf(Player player) {
        return byPlayer.get(player.getUniqueId());
    }

    /** True if the player is inside an arena of an active session. */
    public boolean isInArena(Player player) {
        GameSession session = byPlayer.get(player.getUniqueId());
        if (session == null) {
            return false;
        }
        Participant participant = session.participant(player.getUniqueId());
        return participant != null && participant.inArena() && !participant.restored();
    }

    public Collection<GameSession> all() {
        return Collections.unmodifiableCollection(sessions.values());
    }

    public Optional<GameSession> find(String idOrShortId) {
        for (GameSession s : sessions.values()) {
            if (s.id().equals(idOrShortId) || s.shortId().equalsIgnoreCase(idOrShortId)) {
                return Optional.of(s);
            }
        }
        return Optional.empty();
    }

    /** The session currently accepting players, preferring the one closing soonest. */
    public Optional<GameSession> openQueue(String gameId) {
        GameSession best = null;
        for (GameSession s : sessions.values()) {
            if (s.state() != GameState.QUEUEING || s.isTestSession()) {
                continue;
            }
            if (gameId != null && !s.gameId().equals(gameId)) {
                continue;
            }
            if (best == null || s.secondsUntilStart() < best.secondsUntilStart()) {
                best = s;
            }
        }
        return Optional.ofNullable(best);
    }

    /** Number of sessions that count toward the concurrency limit. */
    public int activeCount() {
        int count = 0;
        for (GameSession s : sessions.values()) {
            if (!s.isTestSession() && !s.state().isTerminal()) {
                count++;
            }
        }
        return count;
    }

    public int boundPlayers() {
        return byPlayer.size();
    }

    public List<GameSession> snapshot() {
        return new ArrayList<>(sessions.values());
    }

    /** Synchronously ends every session; used when the plugin is disabled. */
    public void shutdown() {
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
        for (GameSession session : new ArrayList<>(sessions.values())) {
            forceClose(session);
        }
        sessions.clear();
        byPlayer.clear();
    }
}
