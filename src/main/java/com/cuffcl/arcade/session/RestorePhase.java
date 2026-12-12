package com.cuffcl.arcade.session;

import com.cuffcl.arcade.util.ServerCompat;
import com.cuffcl.arcade.util.Ticks;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Returns every participant to where they came from. Online players are restored immediately (teleports run
 * asynchronously); disconnected players are restored from the journal when they next join.
 */
final class RestorePhase implements SessionPhase {

    private final GameSession s;

    RestorePhase(GameSession session) {
        this.s = session;
    }

    @Override
    public void enter() {
        s.tasks.cancelAll();
        s.entities.removeAll();
        // nobody may ride another participant's camera home (see GameSession#detachCameras)
        for (Participant participant : s.participants.values()) {
            Player player = Bukkit.getPlayer(participant.id());
            if (player != null) {
                ServerCompat.releaseCamera(player);
            }
        }
        for (Participant participant : s.participants.values()) {
            if (participant.restored()) {
                continue;
            }
            Player player = Bukkit.getPlayer(participant.id());
            if (player == null) {
                continue;
            }
            try {
                s.restorePlayer(player, participant);
            } catch (RuntimeException ex) {
                s.core.logger().log(Level.SEVERE, "Restore failed for " + player.getName()
                        + "; the recovery journal will retry on their next join", ex);
                participant.inTransit(false);
                s.core.sessions().unbind(participant.id(), s);
            }
            if (participant.restored()) {
                s.core.sessions().unbind(participant.id(), s);
            }
        }
        s.markCachesDirty();
    }

    @Override
    public void tick() {
        boolean pending = false;
        for (Participant participant : s.participants.values()) {
            if (participant.restored()) {
                continue;
            }
            Player player = Bukkit.getPlayer(participant.id());
            if (player != null && (player.isDead() || participant.inTransit())) {
                pending = true;
            }
        }
        boolean timeout = s.stateTicks > s.arcade.session().restoreTimeoutSeconds() * (long) Ticks.PER_SECOND;
        if (!pending || timeout) {
            s.close();
        }
    }
}
