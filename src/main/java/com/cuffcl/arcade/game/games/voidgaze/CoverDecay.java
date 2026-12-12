package com.cuffcl.arcade.game.games.voidgaze;

import com.cuffcl.arcade.util.Vec3;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Anti-camping for Void Gaze. A player who stays within {@code radius} blocks of the same spot is
 * camping: after {@code campTicks} their cover starts to warn, then destabilises, then disappears
 * (for everyone) for a while. Moving away before it disappears calms it down again. Pure: no
 * server objects; the game turns stage changes into visuals and block changes.
 */
public final class CoverDecay {

    /** What the cover protecting a player is doing. */
    public enum Stage { SAFE, WARNING, DESTABILIZING, GONE }

    public record Settings(double radius, int campTicks, int warnTicks, int destabilizeTicks) {

        public int goneAfter() {
            return campTicks + warnTicks + destabilizeTicks;
        }
    }

    private static final class Track {
        Vec3 anchor;
        long since;
        Stage stage = Stage.SAFE;
    }

    private final Settings settings;
    private final Map<UUID, Track> tracks = new HashMap<>();

    public CoverDecay(Settings settings) {
        this.settings = settings;
    }

    /**
     * Records a player's position. Returns the new stage when it changed (GONE is returned once,
     * after which the player's timer starts over), or {@code null} when nothing changed.
     */
    public Stage update(UUID player, Vec3 position, long now) {
        Track track = tracks.get(player);
        if (track == null) {
            track = new Track();
            track.anchor = position;
            track.since = now;
            tracks.put(player, track);
            return null;
        }
        double dx = position.x() - track.anchor.x();
        double dz = position.z() - track.anchor.z();
        if (dx * dx + dz * dz > settings.radius() * settings.radius()) {
            track.anchor = position;
            track.since = now;
            if (track.stage != Stage.SAFE) {
                track.stage = Stage.SAFE;
                return Stage.SAFE;
            }
            return null;
        }
        long camped = now - track.since;
        Stage desired = camped >= settings.goneAfter() ? Stage.GONE
                : camped >= settings.campTicks() + settings.warnTicks() ? Stage.DESTABILIZING
                : camped >= settings.campTicks() ? Stage.WARNING : Stage.SAFE;
        if (desired == track.stage) {
            return null;
        }
        if (desired == Stage.GONE) {
            // the cover is gone; staying put now simply means standing in the open
            track.since = now;
            track.stage = Stage.SAFE;
            return Stage.GONE;
        }
        track.stage = desired;
        return desired;
    }

    public Stage stage(UUID player) {
        Track track = tracks.get(player);
        return track == null ? Stage.SAFE : track.stage;
    }

    /** Ticks this player has stayed at their current spot. */
    public long campedTicks(UUID player, long now) {
        Track track = tracks.get(player);
        return track == null ? 0 : now - track.since;
    }

    public void forget(UUID player) {
        tracks.remove(player);
    }

    public int tracked() {
        return tracks.size();
    }
}
