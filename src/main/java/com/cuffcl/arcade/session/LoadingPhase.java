package com.cuffcl.arcade.session;

import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.util.ProgressBar;
import com.cuffcl.arcade.util.ServerCompat;
import com.cuffcl.arcade.util.Ticks;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Applies arena state, teleports everyone (asynchronously, so chunk loading never stalls the
 * server) and waits until every client has really loaded the arena, for at most the configured
 * time. "Teleported" is not "loaded": after a world change the client sits on its loading screen
 * until it has the terrain. Paper 1.21 reports a client's "loaded" only when it joins the server, not
 * after a teleport into another world, so the signal used is the terrain delivery itself: Paper sends
 * chunks at the pace the client acknowledges them, and once every chunk around the spawn has reached
 * the client it is on screen a moment later. See {@link #isReady}.
 */
final class LoadingPhase implements SessionPhase {

    private final GameSession s;
    private int teleportsPending;
    /** State tick at which the shared pause after loading ends, or -1 while still loading. */
    private long syncUntil = -1;

    LoadingPhase(GameSession session) {
        this.s = session;
    }

    @Override
    public void enter() {
        List<Participant> list = new ArrayList<>(s.participants.values());
        int total = list.size();
        int index = 0;
        for (Participant participant : list) {
            Player player = Bukkit.getPlayer(participant.id());
            if (player == null) {
                continue;
            }
            Location spawn;
            try {
                spawn = s.game.spawnLocation(player, index++, total);
            } catch (RuntimeException ex) {
                s.core.logger().log(Level.SEVERE, "Spawn selection failed", ex);
                spawn = s.arena.center().toLocation(s.world);
            }
            participant.spawn(spawn);
            s.core.snapshots().applyArenaState(player, s.id());
            participant.inArena(true);
            s.hud.attach(player);
            s.hud.showBossBar(player);
            s.core.snapshots().freeze(player);
            teleport(player, participant, spawn, 0);
        }
        s.markCachesDirty();
        syncUntil = -1;
        s.openSkipVoting(CinematicPhase.anyoneWantsToWatch(s));
        if (s.cinematicPlanned) {
            s.refreshSkipVotes();
            s.showSkipBar(true);
        }
        updateHud();
    }

    private boolean warnedBlockedSpawn;

    /**
     * Ticks a client that never reports being loaded (Paper stopped waiting for it after 60 ticks) is
     * given after its teleport before it counts as ready anyway.
     */
    static final int UNREPORTED_READY_TICKS = 80;
    /** Chunks around the spawn (each way) that must have reached the client: 5 x 5, the arena around them. */
    static final int TERRAIN_RADIUS_CHUNKS = 2;

    private void teleport(Player player, Participant participant, Location spawn, int attempt) {
        teleportsPending++;
        participant.awaitClientLoad(!player.getWorld().equals(spawn.getWorld()));
        s.core.teleporter().teleport(player, spawn).whenCompleteAsync((ok, ex) -> {
            teleportsPending--;
            if (!s.machine.state().isInArena() || participant.hasLeft()) {
                return;
            }
            if (Boolean.TRUE.equals(ok) && ex == null) {
                try {
                    keepOutOfWalls(player, participant, spawn);
                } catch (RuntimeException failure) {
                    s.core.logger().log(Level.WARNING, "Spawn safety check failed in arena " + s.arena.id(), failure);
                }
                participant.teleportedAtTick(s.ticks);
            } else if (attempt == 0 && player.isOnline()) {
                teleport(player, participant, spawn, 1);
            } else {
                s.core.logger().warning("Could not teleport " + player.getName() + " into arena " + s.arena.id()
                        + "; returning them home");
                if (player.isOnline()) {
                    player.sendMessage(s.messages.prefixed("match.teleport-failed"));
                    s.leave(player);
                }
            }
        }, s.core.mainThread());
    }

    /** Moves a player whose spawn is inside blocks (or over nothing) to the nearest standable spot. */
    private void keepOutOfWalls(Player player, Participant participant, Location spawn) {
        SafeSpot.Blocks blocks = SafeSpot.of(s.world);
        if (SafeSpot.standable(blocks, spawn.getBlockX(), spawn.getBlockY(), spawn.getBlockZ())) {
            return;
        }
        Location safer = SafeSpot.adjust(spawn, blocks, s.arena.bounds());
        if (safer != null) {
            s.core.teleporter().teleportNow(player, safer);
            participant.spawn(safer);
        } else if (!warnedBlockedSpawn) {
            warnedBlockedSpawn = true;
            s.core.logger().warning("A spawn in arena " + s.arena.id() + " (" + spawn.getBlockX() + ", " + spawn.getBlockY()
                    + ", " + spawn.getBlockZ() + ") is inside blocks or over nothing, and no free spot is nearby;"
                    + " check the arena's spawn points and floor");
        }
    }

    /**
     * A player is ready when the server has them in the arena (teleport done) and their client has
     * the arena on screen:
     * <ul>
     *   <li>the client reported it finished loading (if the server reports that), then
     *       {@code minimum-ready-ticks} more to settle;</li>
     *   <li>otherwise, once every chunk within {@link #TERRAIN_RADIUS_CHUNKS} of the spawn has been
     *       delivered to the client: then {@code minimum-ready-ticks} plus a round trip, the time the
     *       last chunk needs to arrive and be drawn;</li>
     *   <li>a server that can tell neither: {@link #UNREPORTED_READY_TICKS} after the teleport (or a
     *       round trip for an arena in the same world, which has no loading screen).</li>
     * </ul>
     * Nobody waits longer than {@code loading-max-seconds}: the phase moves on and late clients catch up.
     */
    private boolean isReady(Participant participant, Player player) {
        if (participant.ready()) {
            return true;
        }
        if (participant.teleportedAtTick() < 0) {
            return false;
        }
        int settle = s.arcade.session().minimumReadyTicks();
        int roundTrip = Ticks.pingCompensation(player.getPing(), 20);
        long sinceTeleport = s.ticks - participant.teleportedAtTick();
        boolean ready;
        if (participant.awaitsClientLoad() && participant.clientLoadedAtTick() >= 0) {
            // the client says it has the terrain on screen
            ready = s.ticks - participant.clientLoadedAtTick() >= settle;
        } else {
            Location loc = player.getLocation();
            Boolean sent = ServerCompat.chunksSent(player, loc, TERRAIN_RADIUS_CHUNKS);
            if (sent != null) {
                if (sent && participant.terrainSentAtTick() < 0) {
                    participant.terrainSent(s.ticks);
                }
                ready = participant.terrainSentAtTick() >= 0
                        && s.ticks - participant.terrainSentAtTick() >= settle + roundTrip;
            } else {
                boolean chunkLoaded = loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4);
                ready = chunkLoaded && (participant.awaitsClientLoad()
                        ? participant.clientLoadTimedOut() && sinceTeleport >= UNREPORTED_READY_TICKS
                        : sinceTeleport >= Math.max(settle, roundTrip * 2L));
            }
        }
        if (ready) {
            participant.ready(true);
            if (s.core.debug().enabled()) {
                String via = participant.clientLoadedAtTick() >= 0 ? "client-report"
                        : participant.terrainSentAtTick() >= 0 ? "terrain-delivered" : "timing";
                s.core.debug().log("LOADING READY " + player.getName() + " tick=" + Bukkit.getCurrentTick() + " via=" + via
                        + " after=" + sinceTeleport + "t");
            }
        }
        return ready;
    }

    @Override
    public void tick() {
        int ready = 0;
        int total = 0;
        for (Participant participant : s.participants.values()) {
            if (participant.hasLeft() || !participant.inArena()) {
                continue;
            }
            Player player = Bukkit.getPlayer(participant.id());
            if (player == null) {
                continue;
            }
            total++;
            if (isReady(participant, player)) {
                ready++;
            }
        }
        if (syncUntil < 0 && s.stateTicks % 5 == 0) {
            updateHud(ready, total);
        }
        boolean timeout = s.stateTicks >= s.arcade.session().loadingMaxSeconds() * (long) Ticks.PER_SECOND;
        if (syncUntil < 0) {
            if (ready < total && !timeout) {
                return;
            }
            // everyone is in (or the slowest client timed out): one short pause shared by the whole
            // session, so the intro starts at the same moment for every player
            syncUntil = s.stateTicks + s.arcade.session().syncPauseTicks();
            s.hud.bossBar(s.messages.get("loading.bossbar-ready", Messages.ph("ready", ready),
                    Messages.ph("total", total)), 1f, BossBar.Color.GREEN);
            s.sounds.play(s.viewers(), SoundIds.LOADING_DONE);
        }
        if (s.stateTicks < syncUntil) {
            return;
        }
        for (Participant participant : new ArrayList<>(s.participants.values())) {
            Player player = Bukkit.getPlayer(participant.id());
            if (player != null && participant.inArena() && !participant.hasLeft() && participant.teleportedAtTick() < 0) {
                player.sendMessage(s.messages.prefixed("match.teleport-failed"));
                s.leave(player);
            }
        }
        int alive = s.alivePlayers().size();
        int min = s.options.testMode() ? 1 : Math.min(2, s.settings.minPlayers());
        if (alive < min) {
            s.stop(GameSession.StopReason.NOT_ENOUGH_PLAYERS);
            return;
        }
        try {
            s.game.onArenaReady();
        } catch (RuntimeException ex) {
            s.fail("arena ready", ex);
            return;
        }
        if (s.cinematicPlanned && s.cinematicSkipped) {
            SessionHud.title(s.viewers(), s.messages.get("cinematic.skipped-title"), Component.empty(), 4, 24, 8);
        }
        boolean cinematic = s.cinematicPlanned && !s.cinematicSkipped;
        if (!cinematic) {
            s.showSkipBar(false);
        }
        s.transition(cinematic ? GameState.CINEMATIC : GameState.COUNTDOWN);
    }

    private void updateHud() {
        updateHud(0, s.participants.size());
    }

    private void updateHud(int ready, int total) {
        String bar = ProgressBar.render(ready, Math.max(1, total), 16);
        s.hud.bossBar(s.messages.get("loading.bossbar", Messages.ph("bar", bar), Messages.ph("ready", ready),
                Messages.ph("total", total)), total == 0 ? 0f : ready / (float) total, BossBar.Color.BLUE);
        if (s.stateTicks % 20 == 0) {
            s.sounds.play(s.viewers(), SoundIds.LOADING_TICK);
        }
        s.refreshSkipVotes();
    }
}
