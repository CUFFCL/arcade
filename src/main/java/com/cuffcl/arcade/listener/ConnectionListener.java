package com.cuffcl.arcade.listener;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.arena.setup.SetupService;
import com.cuffcl.arcade.cinematic.SkinLookup;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.snapshot.RecoveryService;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

/** Join/quit handling: profile loading, crash recovery, reward retries and session departures. */
public final class ConnectionListener implements Listener {

    private final ArcadeCore core;
    private final RecoveryService recovery;
    private final SetupService setup;

    public ConnectionListener(ArcadeCore core, RecoveryService recovery, SetupService setup) {
        this.core = core;
        this.recovery = recovery;
        this.setup = setup;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        core.snapshots().clearArenaModifiers(player);
        SkinLookup.prefetch(core.plugin(), player);
        core.profiles().load(player).whenComplete((profile, ex) -> {
            if (ex != null) {
                core.logger().log(Level.WARNING, "Profile of " + player.getName() + " could not be loaded", ex);
            }
        });
        Bukkit.getScheduler().runTaskLater(core.plugin(), () -> {
            if (player.isOnline()) {
                recovery.check(player);
                core.rewards().retryPending(player);
            }
        }, 5L);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        GameSession session = core.sessions().sessionOf(player);
        if (session != null) {
            try {
                session.handleQuit(player);
            } catch (RuntimeException ex) {
                core.logger().log(Level.SEVERE, "Failed to handle quit of " + player.getName() + " in event "
                        + session.shortId() + "; the recovery journal will restore them on next join", ex);
            }
        }
        setup.end(player);
        core.profiles().unload(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (core.sessions().sessionOf(player) == null && core.journal().has(player.getUniqueId())) {
            Bukkit.getScheduler().runTaskLater(core.plugin(), () -> {
                if (player.isOnline()) {
                    recovery.check(player);
                }
            }, 2L);
        }
    }
}
