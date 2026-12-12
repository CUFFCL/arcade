package com.cuffcl.arcade.session;

import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.queue.JoinValidator;
import com.cuffcl.arcade.snapshot.PlayerSnapshot;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.util.Ticks;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Freezes the participant list, creates the game, journals the arena and saves every player's
 * snapshot durably before anything about them is changed. Players are inventory-locked by the
 * protection listener while in this phase so their captured state stays valid.
 */
final class PreparePhase implements SessionPhase {

    private static final int CAPTURES_PER_TICK = 8;

    private final GameSession s;
    private final Deque<UUID> toCapture = new ArrayDeque<>();
    private final Set<UUID> inFlight = new HashSet<>();
    private CompletableFuture<Void> arenaJournal;
    private CompletableFuture<Void> arenaChunks;
    private boolean arenaJournalFailed;

    PreparePhase(GameSession session) {
        this.s = session;
    }

    @Override
    public void enter() {
        List<UUID> queued = new ArrayList<>(s.queue);
        s.queue.clear();
        int max = s.maxPlayers();
        for (UUID id : queued) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                s.core.sessions().unbind(id, s);
                continue;
            }
            s.hud.hideBossBar(player);
            // the rules for joining hold at the moment of leaving for the match, not only when the player queued:
            // a queue must not become a way out of a fight, a fall or anything else they joined before
            Optional<Component> denied = new JoinValidator(s.core).deny(player);
            if (denied.isPresent()) {
                player.sendMessage(denied.get());
                s.core.sessions().unbind(id, s);
                continue;
            }
            if (s.participants.size() >= max) {
                player.sendMessage(s.messages.prefixed("queue.full", Messages.ph("game", s.displayName())));
                s.core.sessions().unbind(id, s);
                continue;
            }
            s.participants.put(id, new Participant(id, player.getName()));
            toCapture.add(id);
        }
        int min = s.options.testMode() ? 1 : s.settings.minPlayers();
        if (s.participants.size() < min) {
            s.stop(GameSession.StopReason.NOT_ENOUGH_PLAYERS);
            return;
        }
        if (!s.lockInArena()) {
            return;
        }
        // Games read arena blocks while preparing (protected regions, floors): load the arena's chunks
        // asynchronously first instead of loading them synchronously on the server thread.
        arenaChunks = s.loadArenaChunks();
        for (Participant p : s.participants.values()) {
            Player player = Bukkit.getPlayer(p.id());
            if (player != null) {
                player.sendMessage(s.messages.prefixed("match.preparing", Messages.ph("game", s.displayName())));
            }
        }
    }

    @Override
    public void tick() {
        if (s.machine.state() != GameState.PREPARING) {
            return;
        }
        for (int i = 0; i < CAPTURES_PER_TICK && !toCapture.isEmpty(); i++) {
            capture(toCapture.poll());
        }
        if (arenaJournal == null && arenaChunks != null && arenaChunks.isDone() && !prepareGame()) {
            return;
        }
        if (arenaJournalFailed) {
            s.stop(GameSession.StopReason.ARENA_INVALID);
            return;
        }
        boolean timedOut = s.stateTicks > s.arcade.session().preparingTimeoutSeconds() * (long) Ticks.PER_SECOND;
        boolean done = toCapture.isEmpty() && inFlight.isEmpty() && arenaJournal != null && arenaJournal.isDone();
        if (!done && !timedOut) {
            return;
        }
        if (timedOut) {
            for (Participant p : new ArrayList<>(s.participants.values())) {
                if (!p.snapshotSaved()) {
                    s.core.logger().warning("Snapshot of " + p.name() + " was not saved in time; not moving them");
                    notifyDropped(p.id());
                    s.dropBeforeArena(p);
                }
            }
            if (arenaJournal == null || !arenaJournal.isDone()) {
                s.stop(GameSession.StopReason.ERROR);
                return;
            }
        }
        int min = s.options.testMode() ? 1 : s.settings.minPlayers();
        if (s.participants.size() < min) {
            s.stop(GameSession.StopReason.NOT_ENOUGH_PLAYERS);
            return;
        }
        s.transition(GameState.LOADING);
    }

    /** Creates and prepares the game once the arena chunks are loaded. Returns false if the event stopped. */
    private boolean prepareGame() {
        try {
            s.game = s.definition.factory().apply(s.context);
            s.game.prepare();
            arenaJournal = s.blocks.journal();
        } catch (RuntimeException ex) {
            s.core.logger().log(Level.SEVERE, "Game " + s.definition.id() + " failed to prepare on arena "
                    + s.arena.id(), ex);
            s.stop(GameSession.StopReason.ARENA_INVALID);
            return false;
        }
        arenaJournal.whenCompleteAsync((ok, ex) -> {
            if (ex != null) {
                arenaJournalFailed = true;
                s.core.logger().log(Level.SEVERE, "Could not journal arena " + s.arena.id(), ex);
            }
        }, s.core.mainThread());
        return true;
    }

    private void capture(UUID id) {
        Participant participant = s.participants.get(id);
        Player player = Bukkit.getPlayer(id);
        if (participant == null) {
            return;
        }
        if (player == null) {
            s.dropBeforeArena(participant);
            return;
        }
        PlayerSnapshot snapshot;
        try {
            snapshot = s.core.snapshots().capture(player, s.id());
        } catch (RuntimeException ex) {
            s.core.logger().log(Level.SEVERE, "Could not capture state of " + player.getName(), ex);
            notifyDropped(id);
            s.dropBeforeArena(participant);
            return;
        }
        s.snapshots.put(id, snapshot);
        inFlight.add(id);
        s.core.journal().write(snapshot).whenCompleteAsync((ok, ex) -> {
            inFlight.remove(id);
            Participant current = s.participants.get(id);
            if (current == null) {
                s.core.journal().delete(id, s.id());
                return;
            }
            if (ex != null) {
                s.core.logger().log(Level.SEVERE, "Could not persist recovery snapshot of " + current.name()
                        + "; they stay where they are", ex);
                notifyDropped(id);
                s.dropBeforeArena(current);
                return;
            }
            current.snapshotSaved(true);
        }, s.core.mainThread());
    }

    private void notifyDropped(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            player.sendMessage(s.messages.prefixed("match.snapshot-failed"));
        }
    }
}
