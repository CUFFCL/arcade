package com.cuffcl.arcade.spectator;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.Participant;
import com.cuffcl.arcade.util.Cuboid;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Turns eliminated participants into spectators. Spectators use spectator mode (no collisions,
 * no interactions, invisible to players), are kept near the arena and can cycle through the
 * remaining players.
 */
public final class SpectatorService {

    private final ArcadeCore core;

    public SpectatorService(ArcadeCore core) {
        this.core = core;
    }

    public void makeSpectator(GameSession session, Player player) {
        core.snapshots().unfreeze(player);
        player.getInventory().clear();
        player.setGameMode(GameMode.SPECTATOR);
        player.setAllowFlight(true);
        player.setFireTicks(0);
        player.setFallDistance(0);
        Location spot = session.arena().spectator().toLocation(session.arena().world());
        core.teleporter().teleport(player, spot);
        player.sendMessage(navigation(session));
    }

    private Component navigation(GameSession session) {
        var m = core.messages();
        return m.prefixed("spectator.now-spectating")
                .append(Component.space())
                .append(m.get("spectator.button-prev").clickEvent(ClickEvent.runCommand("/minigame spectate prev")))
                .append(Component.space())
                .append(m.get("spectator.button-next").clickEvent(ClickEvent.runCommand("/minigame spectate next")))
                .append(Component.space())
                .append(m.get("spectator.button-free").clickEvent(ClickEvent.runCommand("/minigame spectate free")))
                .append(Component.space())
                .append(m.get("spectator.button-leave").clickEvent(ClickEvent.runCommand("/minigame leave")));
    }

    /** Cycles the spectator camera to the next/previous alive player. */
    public boolean cycle(GameSession session, Player spectator, int direction) {
        List<Player> alive = session.alivePlayers();
        if (alive.isEmpty() || spectator.getGameMode() != GameMode.SPECTATOR) {
            return false;
        }
        int current = -1;
        if (spectator.getSpectatorTarget() instanceof Player target) {
            current = alive.indexOf(target);
        }
        int next = Math.floorMod(current + direction, alive.size());
        Player target = alive.get(next);
        core.teleporter().teleportNow(spectator, target.getLocation());
        spectator.setSpectatorTarget(target);
        spectator.sendActionBar(core.messages().get("spectator.watching",
                Messages.ph("player", target.getName())));
        return true;
    }

    public void freeCamera(GameSession session, Player spectator) {
        if (spectator.getGameMode() == GameMode.SPECTATOR) {
            spectator.setSpectatorTarget(null);
            core.teleporter().teleport(spectator, session.arena().spectator().toLocation(session.arena().world()));
        }
    }

    /** Keeps free-flying spectators inside the arena area. */
    public void enforceBounds(GameSession session) {
        Cuboid allowed = session.arena().bounds().expand(core.settings().guards().spectatorBoundsMargin());
        for (Participant participant : session.participantStates()) {
            if (participant.isAlive() || participant.hasLeft() || !participant.inArena()) {
                continue;
            }
            Player player = Bukkit.getPlayer(participant.id());
            if (player == null || player.getSpectatorTarget() != null) {
                continue;
            }
            Location loc = player.getLocation();
            if (!loc.getWorld().equals(session.arena().world())
                    || !allowed.contains(loc.getX(), loc.getY(), loc.getZ())) {
                core.teleporter().teleportNow(player, session.arena().spectator().toLocation(session.arena().world()));
                player.sendActionBar(core.messages().get("spectator.bounds"));
            }
        }
    }
}
