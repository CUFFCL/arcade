package com.cuffcl.arcade.integration;

import java.util.Map;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/**
 * Hook for other plugins that own player state (combat tags, nations, scoreboards,
 * vanish, custom HUDs). The arcade never serialises another plugin's data itself; instead each
 * integration captures the small amount of state it needs and restores it afterwards.
 * All methods are called on the main thread and must be fast.
 */
public interface PlayerStateIntegration {

    /** Stable id used as the key for persisted data. */
    String id();

    /**
     * Captures integration owned state right before the player leaves for a match. The returned map is
     * persisted in the crash recovery journal.
     */
    default Map<String, String> capture(Player player) {
        return Map.of();
    }

    /** Called after the arena state has been applied to the player. */
    default void onEnterArena(Player player) {
    }

    /** Restores state captured by {@link #capture(Player)}; data may originate from a crash journal. */
    default void restore(Player player, Map<String, String> data) {
    }

    /** Returns a reason when the player may not join an event right now (e.g. combat tagged). */
    default Optional<Component> denyJoin(Player player) {
        return Optional.empty();
    }
}
