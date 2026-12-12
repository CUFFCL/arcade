package com.cuffcl.arcade.ui.menu;

import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;

/** Dispatches clicks in arcade menus and prevents any item movement in or out of them. */
public final class MenuListener implements Listener {

    private final Logger logger;

    public MenuListener(Logger logger) {
        this.logger = logger;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof Menu menu)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getClickedInventory() == null) {
            return;
        }
        if (event.getClickedInventory() != event.getView().getTopInventory()) {
            try {
                // a copy: the item itself never leaves the player's inventory
                ItemStack clicked = event.getCurrentItem();
                menu.onOwnInventoryClick(player, clicked == null ? null : clicked.clone());
            } catch (RuntimeException ex) {
                logger.log(Level.SEVERE, "Menu click failed in " + menu.getClass().getSimpleName(), ex);
                player.closeInventory();
            }
            return;
        }
        try {
            menu.handle(new Menu.Click(player, event.getClick(), event.getRawSlot()));
        } catch (RuntimeException ex) {
            logger.log(Level.SEVERE, "Menu click failed in " + menu.getClass().getSimpleName(), ex);
            player.closeInventory();
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof Menu) {
            event.setCancelled(true);
        }
    }
}
