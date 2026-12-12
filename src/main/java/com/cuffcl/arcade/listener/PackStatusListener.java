package com.cuffcl.arcade.listener;

import com.cuffcl.arcade.fx.PackStatus;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

/**
 * Remembers whether each player's client loaded the resource pack, so custom sounds go only to
 * players who can hear them and everyone else gets the vanilla fallback.
 */
public final class PackStatusListener implements Listener {

    @EventHandler(priority = EventPriority.MONITOR)
    public void onStatus(PlayerResourcePackStatusEvent event) {
        PackStatus.report(event.getPlayer().getUniqueId(), event.getStatus());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        PackStatus.forget(event.getPlayer().getUniqueId());
    }
}
