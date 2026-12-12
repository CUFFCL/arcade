package com.cuffcl.arcade.arena.setup;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;

/**
 * Handles setup wand clicks (left/right click blocks for corners, sneak + right click to act) and
 * keeps the wand a setup tool: it only works for staff in a setup, cannot be dropped, stored,
 * crafted with or used on entities, and does not survive the setup.
 */
public final class SetupListener implements Listener {

    private final SetupService setup;

    public SetupListener(SetupService setup) {
        this.setup = setup;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onWand(PlayerInteractEvent event) {
        if (!setup.wand().isWand(event.getItem())) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!player.hasPermission(SetupService.PERMISSION)) {
            setup.wand().removeFrom(player);
            return;
        }
        if (setup.session(player).isEmpty()) {
            // a wand that outlived its setup (for example handed back by crash recovery)
            setup.wand().removeFrom(player);
            setup.wandWithoutSetup(player);
            return;
        }
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Action action = event.getAction();
        Block clicked = event.getClickedBlock();
        if (clicked == null && (action == Action.LEFT_CLICK_AIR || action == Action.RIGHT_CLICK_AIR) && !player.isSneaking()) {
            // Clicks slightly out of reach (or in adventure mode) arrive as air clicks.
            clicked = player.getTargetBlockExact(SetupService.CORNER_REACH);
        }
        if (action == Action.RIGHT_CLICK_AIR && player.isSneaking() || action == Action.RIGHT_CLICK_BLOCK && player.isSneaking()) {
            setup.primaryAction(player);
        } else if ((action == Action.LEFT_CLICK_BLOCK || action == Action.LEFT_CLICK_AIR) && clicked != null) {
            setup.wandClick(player, clicked.getLocation(), true);
        } else if ((action == Action.RIGHT_CLICK_BLOCK || action == Action.RIGHT_CLICK_AIR) && clicked != null) {
            setup.wandClick(player, clicked.getLocation(), false);
        } else if (action == Action.RIGHT_CLICK_AIR) {
            setup.showStep(player);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent event) {
        if (setup.wand().isWand(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    /** The wand never leaves the player's own inventory (chests, furnaces, crafting tables...). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        InventoryView view = event.getView();
        if (ownInventory(view.getTopInventory().getType())) {
            return;
        }
        ItemStack hotbar = event.getHotbarButton() >= 0 ? event.getWhoClicked().getInventory().getItem(event.getHotbarButton()) : null;
        if (setup.wand().isWand(event.getCurrentItem()) || setup.wand().isWand(event.getCursor()) || setup.wand().isWand(hotbar)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (!setup.wand().isWand(event.getOldCursor()) || ownInventory(event.getView().getTopInventory().getType())) {
            return;
        }
        int topSize = event.getView().getTopInventory().getSize();
        if (event.getRawSlots().stream().anyMatch(slot -> slot < topSize)) {
            event.setCancelled(true);
        }
    }

    private static boolean ownInventory(InventoryType type) {
        return type == InventoryType.CRAFTING || type == InventoryType.CREATIVE;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCraft(PrepareItemCraftEvent event) {
        for (ItemStack item : event.getInventory().getMatrix()) {
            if (setup.wand().isWand(item)) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntity(PlayerInteractEntityEvent event) {
        if (setup.wand().isWand(event.getPlayer().getInventory().getItem(event.getHand()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityAt(PlayerInteractAtEntityEvent event) {
        if (setup.wand().isWand(event.getPlayer().getInventory().getItem(event.getHand()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player && setup.wand().isWand(player.getInventory().getItemInMainHand())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        if (setup.wand().isWand(event.getPlayer().getInventory().getItemInMainHand())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(setup.wand()::isWand);
    }

    /** A wand left over from a crash or an old version is taken away on join. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        if (setup.session(event.getPlayer()).isEmpty()) {
            setup.wand().removeFrom(event.getPlayer());
        }
    }
}
