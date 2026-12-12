package com.cuffcl.arcade.queue;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.ui.InvitationBroadcaster;
import java.util.Locale;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Decides whether a player may leave for a match for an event right now. */
public final class JoinValidator {

    private final ArcadeCore core;

    public JoinValidator(ArcadeCore core) {
        this.core = core;
    }

    public Optional<Component> deny(Player player) {
        var m = core.messages();
        if (!player.hasPermission(InvitationBroadcaster.JOIN_PERMISSION)) {
            return Optional.of(m.prefixed("join.no-permission"));
        }
        if (core.journal().has(player.getUniqueId())) {
            return Optional.of(m.prefixed("join.recovery-pending"));
        }
        var queue = core.settings().queue();
        String world = player.getWorld().getName().toLowerCase(Locale.ROOT);
        if (queue.blockedWorlds().contains(world) || !queue.allowedWorlds().isEmpty() && !queue.allowedWorlds().contains(world)) {
            return Optional.of(m.prefixed("join.world-blocked"));
        }
        if (player.isDead() || player.isSleeping()) {
            return Optional.of(m.prefixed("join.not-now"));
        }
        if (player.isInsideVehicle() || player.isGliding()) {
            return Optional.of(m.prefixed("join.in-vehicle"));
        }
        if (queue.denyWhileFalling() && (player.getFallDistance() > 3f || player.getFireTicks() > 0
                || player.getLocation().getBlock().getType() == Material.LAVA)) {
            return Optional.of(m.prefixed("join.in-danger"));
        }
        return core.integrations().denyJoin(player);
    }
}
