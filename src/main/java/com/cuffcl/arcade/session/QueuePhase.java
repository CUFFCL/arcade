package com.cuffcl.arcade.session;

import com.cuffcl.arcade.api.event.ArcadeMatchEndEvent;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.util.Ticks;
import java.util.ArrayList;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Invitation open: players join; extends once if short of players, otherwise cancels. */
final class QueuePhase implements SessionPhase {

    private final GameSession s;
    private long endsAtTick;
    private long durationTicks;
    private int extensionsUsed;

    QueuePhase(GameSession session) {
        this.s = session;
    }

    @Override
    public void enter() {
        int seconds = s.options.queueSeconds() > 0 ? s.options.queueSeconds() : s.arcade.queue().durationSeconds();
        durationTicks = seconds * (long) Ticks.PER_SECOND;
        endsAtTick = s.ticks + durationTicks;
        if (!s.options.testMode()) {
            s.core.invitations().broadcastInvite(s);
        }
        updateBossBar();
    }

    int secondsLeft() {
        return (int) Math.max(0, (endsAtTick - s.ticks + Ticks.PER_SECOND - 1) / Ticks.PER_SECOND);
    }

    int minimumPlayers() {
        return s.options.testMode() ? 1 : s.settings.minPlayers();
    }

    @Override
    public void tick() {
        prune();
        long remaining = endsAtTick - s.ticks;
        if (remaining % Ticks.PER_SECOND == 0) {
            s.refreshQueueLimit();
            updateBossBar();
            int seconds = (int) (remaining / Ticks.PER_SECOND);
            if (!s.options.testMode() && seconds > 0 && s.arcade.queue().reminderSeconds().contains(seconds)) {
                s.core.invitations().broadcastReminder(s, seconds);
            }
        }
        if (s.queue.size() >= s.maxPlayers()) {
            s.transition(GameState.PREPARING);
            return;
        }
        if (remaining > 0) {
            return;
        }
        int needed = minimumPlayers() - s.queue.size();
        if (needed <= 0) {
            s.transition(GameState.PREPARING);
            return;
        }
        if (extensionsUsed < s.arcade.queue().maxExtensions() && s.arcade.queue().extensionSeconds() > 0
                && !s.options.testMode()) {
            extensionsUsed++;
            long extension = s.arcade.queue().extensionSeconds() * (long) Ticks.PER_SECOND;
            endsAtTick = s.ticks + extension;
            durationTicks = extension;
            s.core.invitations().broadcastExtension(s, needed, s.arcade.queue().extensionSeconds());
            updateBossBar();
            return;
        }
        for (UUID id : new ArrayList<>(s.queue)) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                p.sendMessage(s.messages.prefixed("queue.not-enough", Messages.ph("game", s.displayName())));
                s.sounds.play(p, SoundIds.QUEUE_CANCEL);
            }
        }
        s.core.logger().info("Event " + s.shortId() + " cancelled: " + s.queue.size() + "/" + minimumPlayers()
                + " players");
        s.outcome = ArcadeMatchEndEvent.Outcome.CANCELLED;
        s.close();
    }

    private void prune() {
        if (s.ticks % 10 != 0) {
            return;
        }
        s.queue.removeIf(id -> {
            if (Bukkit.getPlayer(id) == null) {
                s.core.sessions().unbind(id, s);
                return true;
            }
            return false;
        });
    }

    private void updateBossBar() {
        float progress = durationTicks <= 0 ? 0f : (float) Math.max(0, endsAtTick - s.ticks) / durationTicks;
        s.hud.bossBar(s.messages.get("queue.bossbar", Messages.ph("game", s.displayName()),
                        Messages.ph("seconds", secondsLeft()), Messages.ph("joined", s.queue.size()),
                        Messages.ph("min", minimumPlayers()), Messages.ph("max", s.maxPlayers())),
                progress, s.queue.size() >= minimumPlayers() ? BossBar.Color.GREEN : BossBar.Color.YELLOW);
    }
}
