package com.cuffcl.arcade.scheduler;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.config.ArcadeSettings;
import com.cuffcl.arcade.config.GameSettings;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

/**
 * Starts events automatically at slightly unpredictable intervals, choosing games by weight while
 * avoiding repeats. Staff can force a start or pick the next scheduled game.
 */
public final class EventScheduler {

    /** Result of a start request. */
    public record StartResult(GameSession session, String errorKey) {
        public boolean ok() {
            return session != null;
        }
    }

    private static final long RETRY_MILLIS = 60_000;

    private final ArcadeCore core;
    private final Random random = new Random();
    private final Deque<String> history = new ArrayDeque<>();
    private long nextEventAtMillis;
    private String forcedNext;
    private BukkitTask task;
    private boolean warnedNothingPlayable;

    public EventScheduler(ArcadeCore core) {
        this.core = core;
    }

    public void start() {
        reschedule();
        task = Bukkit.getScheduler().runTaskTimer(core.plugin(), this::check, 100L, 20L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /** Picks a new random time for the next automatic event. */
    public void reschedule() {
        ArcadeSettings.Scheduler cfg = core.settings().scheduler();
        long min = cfg.minIntervalMinutes() * 60_000L;
        long max = cfg.maxIntervalMinutes() * 60_000L;
        long delay = min + (max > min ? (long) (random.nextDouble() * (max - min)) : 0);
        nextEventAtMillis = System.currentTimeMillis() + delay;
        core.debug().log("Next automatic event in " + delay / 1000 + "s");
    }

    private void check() {
        ArcadeSettings settings = core.settings();
        if (!settings.scheduler().enabled() || System.currentTimeMillis() < nextEventAtMillis) {
            return;
        }
        if (core.sessions().activeCount() >= settings.session().maxConcurrent()
                || Bukkit.getOnlinePlayers().size() < settings.scheduler().minOnlinePlayers()) {
            nextEventAtMillis = System.currentTimeMillis() + RETRY_MILLIS;
            return;
        }
        String gameId = forcedNext != null ? forcedNext : selectGame().orElse(null);
        forcedNext = null;
        if (gameId == null) {
            if (!warnedNothingPlayable) {
                core.logger().warning("No game can be scheduled: enable a game and set up at least one valid arena "
                        + "(/minigame setup)");
                warnedNothingPlayable = true;
            }
            nextEventAtMillis = System.currentTimeMillis() + RETRY_MILLIS * 5;
            return;
        }
        warnedNothingPlayable = false;
        StartResult result = startNow(gameId, null, SessionOptions.scheduled());
        if (!result.ok()) {
            core.logger().warning("Scheduled event " + gameId + " could not start: " + result.errorKey());
            nextEventAtMillis = System.currentTimeMillis() + RETRY_MILLIS;
            return;
        }
        reschedule();
    }

    /** Weighted choice among enabled games that currently have a usable arena. */
    public Optional<String> selectGame() {
        Map<String, Double> weights = new LinkedHashMap<>();
        for (GameDefinition def : core.games().all()) {
            GameSettings gs = core.config().current().game(def.id());
            if (gs == null || !gs.enabled() || gs.weight() <= 0) {
                continue;
            }
            if (core.arenas().available(def.id()).isEmpty()) {
                continue;
            }
            weights.put(def.id(), gs.weight());
        }
        return GameSelector.select(weights, List.copyOf(history), core.settings().scheduler().repeatPenalty(), random);
    }

    /** Opens an event immediately. */
    public StartResult startNow(String gameId, String arenaId, SessionOptions options) {
        Optional<GameDefinition> def = core.games().find(gameId);
        if (def.isEmpty()) {
            return new StartResult(null, "start.unknown-game");
        }
        GameSettings gs = core.config().current().game(def.get().id());
        if (gs == null || !gs.enabled() && !options.testMode()) {
            return new StartResult(null, "start.game-disabled");
        }
        if (!options.testMode() && core.sessions().activeCount() >= core.settings().session().maxConcurrent()) {
            return new StartResult(null, "start.busy");
        }
        var rules = core.settings().arenaSelection();
        Optional<Arena> arena;
        boolean fixed = true;
        if (arenaId != null && !options.testMode() && !rules.allowManualOverride()) {
            return new StartResult(null, "start.manual-disabled");
        }
        if (arenaId == null && !options.testMode() && rules.allowManualOverride()) {
            // staff picked the arena of this game's next event with /minigame arena select
            Optional<Arena> forced = core.arenas().takeForcedNext(def.get().id());
            if (forced.isPresent() && !core.arenas().isInUse(forced.get().id())
                    && core.arenas().available(def.get().id()).contains(forced.get())) {
                arenaId = forced.get().id();
            } else if (forced.isPresent()) {
                core.logger().warning("The arena chosen for the next " + def.get().id() + " event ("
                        + forced.get().id() + ") cannot be used now; choosing automatically");
            }
        }
        if (arenaId != null) {
            arena = core.arenas().get(arenaId);
            if (arena.isEmpty() || !arena.get().gameId().equals(def.get().id())) {
                return new StartResult(null, "start.unknown-arena");
            }
            if (core.arenas().isInUse(arena.get().id())) {
                return new StartResult(null, "start.arena-busy");
            }
            if (!core.arenas().validate(arena.get()).isValid()) {
                return new StartResult(null, "start.arena-invalid");
            }
        } else if (rules.enabled() && !options.testMode()) {
            // the arena is chosen when the queue closes; this one is only held until then
            arena = core.arenas().reserveCandidate(def.get().id(), random);
            fixed = false;
            if (arena.isEmpty()) {
                return new StartResult(null, "start.no-arena");
            }
        } else {
            arena = core.arenas().pickFor(def.get().id(), random);
            if (arena.isEmpty()) {
                return new StartResult(null, "start.no-arena");
            }
        }
        try {
            GameSession session = core.sessions().create(def.get(), arena.get(), options, fixed);
            if (!options.testMode()) {
                history.addFirst(def.get().id());
                while (history.size() > Math.max(1, core.settings().scheduler().historySize())) {
                    history.removeLast();
                }
            }
            return new StartResult(session, null);
        } catch (RuntimeException ex) {
            core.logger().log(Level.SEVERE, "Could not start " + gameId, ex);
            return new StartResult(null, "start.failed");
        }
    }

    /** Sets the game of the next automatic event. */
    public void scheduleNext(String gameId) {
        forcedNext = gameId;
    }

    public String forcedNext() {
        return forcedNext;
    }

    /** Whether events start automatically (scheduler.enabled). */
    public boolean automaticEnabled() {
        return core.settings().scheduler().enabled();
    }

    /** Milliseconds until the next automatic event, or -1 while automatic events are off. */
    public long millisUntilNext() {
        if (!automaticEnabled()) {
            return -1;
        }
        return Math.max(0, nextEventAtMillis - System.currentTimeMillis());
    }

    /** Whole minutes until the next automatic event (at least 1), or -1 while automatic events are off. */
    public int minutesUntilNext() {
        if (!automaticEnabled()) {
            return -1;
        }
        return (int) Math.max(1, Math.round(millisUntilNext() / 60_000.0));
    }

    /** Moves the next automatic event to {@code seconds} from now. */
    public void setNextIn(long seconds) {
        nextEventAtMillis = System.currentTimeMillis() + seconds * 1000L;
    }

    public List<String> history() {
        return new ArrayList<>(history);
    }
}
