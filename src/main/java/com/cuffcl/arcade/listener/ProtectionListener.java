package com.cuffcl.arcade.listener;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.config.ArcadeSettings;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.Participant;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.ui.menu.Menu;
import com.destroystokyo.paper.event.player.PlayerStartSpectatingEntityEvent;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/**
 * Keeps participants isolated from the rest of the server: no damage, hunger, item movement, block changes,
 * container access or unrelated commands while they are in an event. Players being prepared are
 * locked the same way so their captured snapshot stays exact.
 */
public final class ProtectionListener implements Listener {

    public static final String BYPASS_PERMISSION = "arcade.bypass";

    private final ArcadeCore core;

    public ProtectionListener(ArcadeCore core) {
        this.core = core;
    }

    /** True if the player is preparing or inside an arena (not yet restored). */
    private boolean isProtected(Player player) {
        GameSession session = core.sessions().sessionOf(player);
        if (session == null) {
            return false;
        }
        Participant participant = session.participant(player.getUniqueId());
        if (participant == null || participant.restored()) {
            return false;
        }
        return session.state() == GameState.PREPARING || participant.inArena();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && isProtected(player)) {
            event.setCancelled(true);
            if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
                GameSession session = core.sessions().sessionOf(player);
                if (session.state().isPlaying() && session.isAlive(player.getUniqueId())) {
                    session.game().onFallOut(player);
                } else {
                    core.teleporter().teleportNow(player, session.arena().spectator().toLocation(session.arena().world()));
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && isProtected(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player player && isProtected(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (isProtected(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && isProtected(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player && isProtected(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player && isProtected(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player player && isProtected(player)
                && !(event.getInventory().getHolder() instanceof Menu)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        if (isProtected(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (isProtected(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemDamage(PlayerItemDamageEvent event) {
        if (isProtected(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExp(PlayerExpChangeEvent event) {
        if (isProtected(event.getPlayer())) {
            event.setAmount(0);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (isProtected(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (isProtected(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent event) {
        if (isProtected(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (!isProtected(player) || player.hasPermission(BYPASS_PERMISSION)) {
            return;
        }
        String raw = event.getMessage();
        String label = raw.length() > 1 ? raw.substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT) : "";
        int colon = label.indexOf(':');
        if (colon >= 0) {
            label = label.substring(colon + 1);
        }
        if (!core.settings().guards().allowedCommands().contains(label)) {
            event.setCancelled(true);
            player.sendMessage(core.messages().prefixed("guard.command-blocked"));
        }
    }

    /**
     * Nobody starts riding a camera once players are being sent home. The cameras are released when that
     * starts, but a spectator's click can still be handled while a teleport waits for its chunks; a camera
     * started then would carry them along with that player to where they came from.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onStartSpectating(PlayerStartSpectatingEntityEvent event) {
        GameSession session = core.sessions().sessionOf(event.getPlayer());
        if (session != null && session.state() == GameState.RESTORING) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (!isProtected(player) || core.teleporter().isOwnTeleport(player, event.getTo())) {
            return;
        }
        GameSession session = core.sessions().sessionOf(player);
        Location to = event.getTo();
        // Above or below the arena (its void included) is never a destination to hand a player
        // their own state at: they would fall out of the world with their real items.
        boolean overArena = to.getWorld() != null && to.getWorld().equals(session.arena().world())
                && session.arena().bounds().expand(core.settings().guards().spectatorBoundsMargin())
                .containsColumn(to.getX(), to.getZ());
        boolean insideArena = to.getWorld() != null && to.getWorld().equals(session.arena().world())
                && session.arena().bounds().expand(core.settings().guards().spectatorBoundsMargin())
                .contains(to.getX(), to.getY(), to.getZ());
        switch (event.getCause()) {
            case SPECTATE -> {
                if (!insideArena) {
                    event.setCancelled(true);
                }
            }
            case ENDER_PEARL, NETHER_PORTAL, END_PORTAL, END_GATEWAY, CONSUMABLE_EFFECT -> event.setCancelled(true);
            default -> {
                if (insideArena) {
                    return;
                }
                if (overArena) {
                    event.setCancelled(true);
                    core.logger().warning("Cancelled a teleport of " + player.getName() + " to " + to.getBlockX() + " "
                            + to.getBlockY() + " " + to.getBlockZ() + " (over or under the arena of event "
                            + session.shortId() + ", cause " + event.getCause() + "); they stay in the event");
                    return;
                }
                if (core.settings().guards().externalTeleportPolicy() == ArcadeSettings.TeleportPolicy.CANCEL) {
                    event.setCancelled(true);
                    player.sendMessage(core.messages().prefixed("guard.teleport-blocked"));
                } else {
                    core.logger().info(player.getName() + " was teleported out of event " + session.shortId()
                            + " by " + event.getCause() + "; they forfeit and keep the new destination");
                    session.releaseForExternalTeleport(player);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getPlayer();
        if (!isProtected(player)) {
            return;
        }
        event.setKeepInventory(true);
        event.getDrops().clear();
        event.setKeepLevel(true);
        event.setDroppedExp(0);
        event.deathMessage(null);
        GameSession session = core.sessions().sessionOf(player);
        if (session.state().isPlaying() && session.isAlive(player.getUniqueId())) {
            session.game().onFallOut(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        GameSession session = core.sessions().sessionOf(player);
        if (session == null) {
            return;
        }
        Participant participant = session.participant(player.getUniqueId());
        if (participant == null) {
            return;
        }
        if (session.state().isInArena() && !participant.hasLeft()) {
            Location spawn = participant.isAlive() ? participant.spawn() : null;
            event.setRespawnLocation(spawn != null ? spawn
                    : session.arena().spectator().toLocation(session.arena().world()));
            Bukkit.getScheduler().runTask(core.plugin(), () -> {
                if (player.isOnline() && session.state().isInArena() && !participant.isAlive()) {
                    core.spectators().makeSpectator(session, player);
                }
            });
        } else {
            Bukkit.getScheduler().runTask(core.plugin(), () -> session.handleRespawned(player));
        }
    }
}
