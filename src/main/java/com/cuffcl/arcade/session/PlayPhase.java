package com.cuffcl.arcade.session;

import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.util.Ticks;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * RUNNING and OVERTIME: drives the game tick, applies eliminations, starts overtime, enforces the
 * hard time cap and refreshes the HUD at low frequency.
 */
final class PlayPhase implements SessionPhase {

    private final GameSession s;
    private boolean overtimeAnnounced;

    PlayPhase(GameSession session) {
        this.s = session;
    }

    @Override
    public void enter() {
        if (s.machine.is(GameState.OVERTIME) && !overtimeAnnounced) {
            overtimeAnnounced = true;
            if (!s.game.showsOwnOvertimeBanner()) {
                SessionHud.title(s.viewers(), s.gameMessage("overtime-title"), s.gameMessage("overtime-subtitle"), 4, 40, 10);
                s.sounds.play(s.viewers(), SoundIds.OVERTIME);
                s.broadcast(s.messages.prefixed("match.overtime", Messages.comp("title", s.gameMessage("overtime-title"))));
            }
            try {
                s.game.onOvertime();
            } catch (RuntimeException ex) {
                s.fail("overtime", ex);
            }
        }
    }

    @Override
    public void tick() {
        s.gameTicks++;
        s.game.tick();
        if (!s.machine.state().isPlaying()) {
            return;
        }
        if (s.gameTicks % 10 == 0) {
            checkBounds();
        }
        s.processEliminations();
        if (!s.machine.state().isPlaying()) {
            return;
        }
        if (s.game.isFinished()) {
            s.finishMatch(s.game.timeoutRanking());
            return;
        }
        long hardCap = Math.min(s.settings.hardCapSeconds(), s.arcade.session().hardCapSeconds()) * (long) Ticks.PER_SECOND;
        if (s.gameTicks >= hardCap) {
            s.broadcast(s.messages.prefixed("match.time-up"));
            s.finishMatch(s.game.timeoutRanking());
            return;
        }
        if (s.machine.is(GameState.RUNNING) && s.game.usesTimedOvertime()
                && s.gameTicks >= s.settings.overtimeAfterSeconds() * (long) Ticks.PER_SECOND) {
            s.enterOvertime();
        }
        if (s.gameTicks % 10 == 0) {
            updateSidebar(hardCap);
        }
        if (s.gameTicks % 5 == 0) {
            updateActionBars();
        }
    }

    private void checkBounds() {
        double voidLevel = s.arena.voidLevel();
        for (Player p : new ArrayList<>(s.alivePlayers())) {
            Location loc = p.getLocation();
            if (loc.getY() < voidLevel) {
                s.game.onFallOut(p);
                continue;
            }
            if (!s.arena.bounds().expand(2).contains(loc.getX(), loc.getY(), loc.getZ())) {
                if (overVoid(loc, voidLevel)) {
                    // ran off an open edge: the fall decides, or the edge would be a free way back to the spawn
                    continue;
                }
                s.returnToSpawn(p);
                p.sendActionBar(s.messages.get("match.out-of-bounds"));
            }
        }
        if (s.gameTicks % 20 == 0) {
            s.core.spectators().enforceBounds(s);
        }
    }

    /** Nothing solid between the feet and the void level. */
    private boolean overVoid(Location loc, double voidLevel) {
        for (int y = loc.getBlockY(); y >= voidLevel; y--) {
            if (s.world.getBlockAt(loc.getBlockX(), y, loc.getBlockZ()).getType().isSolid()) {
                return false;
            }
        }
        return true;
    }

    private void updateSidebar(long hardCap) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.empty());
        lines.add(s.messages.get("hud.alive", Messages.ph("alive", s.alivePlayers().size()),
                Messages.ph("total", s.participants.size())));
        lines.add(s.messages.get("hud.time", Messages.ph("time", Ticks.formatClock(s.gameTicks))));
        if (s.machine.is(GameState.OVERTIME)) {
            lines.add(s.messages.get("hud.overtime"));
        }
        List<Component> extra = s.game.sidebar();
        if (!extra.isEmpty()) {
            lines.add(Component.empty());
            lines.addAll(extra);
        }
        lines.add(Component.empty());
        lines.add(s.messages.get("hud.footer", Messages.ph("id", s.shortId())));
        s.hud.sidebar(s.messages.get("hud.sidebar-title", Messages.ph("game", s.displayName())), lines);
    }

    private void updateActionBars() {
        for (Player p : s.viewers()) {
            if (s.isAlive(p.getUniqueId())) {
                Component bar = s.game.actionBar(p);
                if (bar != null) {
                    p.sendActionBar(bar);
                }
            } else {
                p.sendActionBar(s.messages.get("spectator.actionbar", Messages.ph("alive", s.alivePlayers().size()),
                        Messages.ph("time", Ticks.formatClock(s.gameTicks))));
            }
        }
    }
}
