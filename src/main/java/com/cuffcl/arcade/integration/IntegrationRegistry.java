package com.cuffcl.arcade.integration;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** Holds registered {@link PlayerStateIntegration}s and isolates their failures from the arcade. */
public final class IntegrationRegistry {

    private final Map<String, PlayerStateIntegration> integrations = new LinkedHashMap<>();
    private final Logger logger;

    public IntegrationRegistry(Logger logger) {
        this.logger = logger;
    }

    public void register(PlayerStateIntegration integration) {
        if (integrations.putIfAbsent(integration.id(), integration) != null) {
            throw new IllegalArgumentException("Integration '" + integration.id() + "' is already registered");
        }
    }

    public boolean unregister(String id) {
        return integrations.remove(id) != null;
    }

    public Collection<PlayerStateIntegration> all() {
        return Collections.unmodifiableCollection(integrations.values());
    }

    public Map<String, Map<String, String>> captureAll(Player player) {
        Map<String, Map<String, String>> out = new HashMap<>();
        for (PlayerStateIntegration integration : integrations.values()) {
            try {
                Map<String, String> data = integration.capture(player);
                if (data != null && !data.isEmpty()) {
                    out.put(integration.id(), Map.copyOf(data));
                }
            } catch (RuntimeException ex) {
                logger.log(Level.SEVERE, "Integration '" + integration.id() + "' failed to capture state for "
                        + player.getName(), ex);
            }
        }
        return out;
    }

    public void enterArena(Player player) {
        for (PlayerStateIntegration integration : integrations.values()) {
            try {
                integration.onEnterArena(player);
            } catch (RuntimeException ex) {
                logger.log(Level.SEVERE, "Integration '" + integration.id() + "' failed on arena entry for "
                        + player.getName(), ex);
            }
        }
    }

    /** Restores every integration; returns false if any integration failed. */
    public boolean restoreAll(Player player, Map<String, Map<String, String>> data) {
        boolean ok = true;
        for (PlayerStateIntegration integration : integrations.values()) {
            try {
                integration.restore(player, data.getOrDefault(integration.id(), Map.of()));
            } catch (RuntimeException ex) {
                ok = false;
                logger.log(Level.SEVERE, "Integration '" + integration.id() + "' failed to restore state for "
                        + player.getName(), ex);
            }
        }
        return ok;
    }

    public Optional<Component> denyJoin(Player player) {
        for (PlayerStateIntegration integration : integrations.values()) {
            try {
                Optional<Component> reason = integration.denyJoin(player);
                if (reason != null && reason.isPresent()) {
                    return reason;
                }
            } catch (RuntimeException ex) {
                logger.log(Level.SEVERE, "Integration '" + integration.id() + "' failed join check", ex);
            }
        }
        return Optional.empty();
    }
}
