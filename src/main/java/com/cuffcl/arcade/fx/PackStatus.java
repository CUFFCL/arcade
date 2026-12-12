package com.cuffcl.arcade.fx;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

/**
 * Which players have the Arcade resource pack loaded, as reported by their client. Kept for the
 * whole server run (it survives configuration reloads) and forgotten when a player quits.
 *
 * <p>A pack set in {@code server.properties} is offered while the client is still logging in, before
 * there is a player: Paper records the answer on the player but fires no
 * {@link PlayerResourcePackStatusEvent} for it (checked on Paper 1.21.11). Without an event the
 * player's recorded status is used ({@link #of(org.bukkit.entity.Player)}), so players who loaded the
 * pack that way are not mistaken for players without it.
 */
public final class PackStatus {

    /** What is known about one player's pack. */
    public enum State { UNKNOWN, LOADED, FAILED }

    private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

    private PackStatus() {
    }

    public static void report(UUID player, PlayerResourcePackStatusEvent.Status status) {
        switch (status) {
            case SUCCESSFULLY_LOADED -> STATES.put(player, State.LOADED);
            case DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED -> STATES.put(player, State.FAILED);
            default -> {
                // ACCEPTED / DOWNLOADED: still on the way, nothing decided yet
            }
        }
    }

    public static void set(UUID player, State state) {
        if (state == State.UNKNOWN) {
            STATES.remove(player);
        } else {
            STATES.put(player, state);
        }
    }

    public static State of(UUID player) {
        return STATES.getOrDefault(player, State.UNKNOWN);
    }

    /** As {@link #of(UUID)}, falling back to the status Paper recorded for the player's last pack answer. */
    public static State of(Player player) {
        State reported = STATES.get(player.getUniqueId());
        if (reported != null) {
            return reported;
        }
        PlayerResourcePackStatusEvent.Status recorded = recordedStatus(player);
        if (recorded == null) {
            return State.UNKNOWN;
        }
        return switch (recorded) {
            case SUCCESSFULLY_LOADED -> State.LOADED;
            case DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED -> State.FAILED;
            default -> State.UNKNOWN;
        };
    }

    private static boolean recordedStatusAvailable = true;

    @SuppressWarnings("deprecation")
    private static PlayerResourcePackStatusEvent.Status recordedStatus(Player player) {
        if (!recordedStatusAvailable) {
            return null;
        }
        try {
            return player.getResourcePackStatus();
        } catch (RuntimeException unsupported) {
            recordedStatusAvailable = false;
            return null;
        }
    }

    public static void forget(UUID player) {
        STATES.remove(player);
    }

    /** Tests only. */
    public static void clear() {
        STATES.clear();
        recordedStatusAvailable = true;
    }
}
