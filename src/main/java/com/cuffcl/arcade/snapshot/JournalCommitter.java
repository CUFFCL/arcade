package com.cuffcl.arcade.snapshot;

import com.cuffcl.arcade.util.ServerCompat;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Deletes player recovery journals once the restored own state is on disk. A restore only
 * changes the player in memory; the journal is the only durable copy until the player's data is
 * saved. Saves are synchronous disk writes, so a crowd arriving home in the same tick is spread
 * over a few ticks. Main thread only.
 */
public final class JournalCommitter {

    static final int SAVES_PER_TICK = 4;

    private record Pending(UUID playerId, String sessionId) {
    }

    private final RecoveryJournal journal;
    private final Deque<Pending> queue = new ArrayDeque<>();
    private BukkitTask task;

    public JournalCommitter(RecoveryJournal journal) {
        this.journal = journal;
    }

    public void start(Plugin plugin) {
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> process(SAVES_PER_TICK), 1L, 1L);
    }

    /** Saves and commits everything still queued (plugin disable). */
    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        process(Integer.MAX_VALUE);
    }

    /** The player's own state was restored for this session; delete the journal once it is saved. */
    public void commit(UUID playerId, String sessionId) {
        queue.add(new Pending(playerId, sessionId));
    }

    public int pending() {
        return queue.size();
    }

    private void process(int budget) {
        for (int i = 0; i < budget && !queue.isEmpty(); i++) {
            Pending p = queue.poll();
            Player player = Bukkit.getPlayer(p.playerId());
            // An offline player's data was written when they quit, after the restore.
            if (player == null || ServerCompat.savePlayerData(player)) {
                journal.delete(p.playerId(), p.sessionId());
            }
        }
    }
}
