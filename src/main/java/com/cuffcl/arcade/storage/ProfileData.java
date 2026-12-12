package com.cuffcl.arcade.storage;

import com.cuffcl.arcade.cinematic.CinematicPreference;
import com.cuffcl.arcade.fx.EffectsProfile;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Persistent per-player arcade data: lifetime stats, per-game stats, streak, tokens and settings.
 * Instances are owned by one thread at a time; use {@link #copy()} to hand data to the storage
 * thread.
 */
public final class ProfileData {

    /** Per-game statistics. */
    public static final class GameStat {
        public int played;
        public int wins;
        public int top3;
        public int bestPlacement;

        public GameStat copy() {
            GameStat c = new GameStat();
            c.played = played;
            c.wins = wins;
            c.top3 = top3;
            c.bestPlacement = bestPlacement;
            return c;
        }
    }

    private final UUID id;
    public String name;
    public int gamesPlayed;
    public int wins;
    public int top3;
    public int streak;
    public long lastEventMillis;
    public long tokens;
    public CinematicPreference cinematics;
    public EffectsProfile effects;
    public boolean sounds = true;
    public boolean invites = true;
    public final Map<String, GameStat> games = new HashMap<>();
    public final Set<String> cinematicsSeen = new HashSet<>();

    public ProfileData(UUID id, String name, CinematicPreference defaultCinematics, EffectsProfile defaultEffects) {
        this.id = id;
        this.name = name;
        this.cinematics = defaultCinematics;
        this.effects = defaultEffects;
    }

    public UUID id() {
        return id;
    }

    public GameStat game(String gameId) {
        return games.computeIfAbsent(gameId, k -> new GameStat());
    }

    public ProfileData copy() {
        ProfileData c = new ProfileData(id, name, cinematics, effects);
        c.gamesPlayed = gamesPlayed;
        c.wins = wins;
        c.top3 = top3;
        c.streak = streak;
        c.lastEventMillis = lastEventMillis;
        c.tokens = tokens;
        c.sounds = sounds;
        c.invites = invites;
        games.forEach((k, v) -> c.games.put(k, v.copy()));
        c.cinematicsSeen.addAll(cinematicsSeen);
        return c;
    }
}
