package com.cuffcl.arcade.game;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.arena.ArenaBlockTracker;
import com.cuffcl.arcade.config.GameSettings;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.EffectsProfile;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.fx.SoundService;
import com.cuffcl.arcade.session.SessionEntities;
import com.cuffcl.arcade.session.SessionHud;
import com.cuffcl.arcade.session.TaskScheduler;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Everything a game may use. A context is bound to exactly one session, and every service it
 * exposes only ever affects that session's participants.
 */
public interface GameContext {

    Plugin plugin();

    String sessionId();

    GameDefinition definition();

    GameSettings settings();

    /** Typed access to the game's parsed tuning record. */
    default <T> T tuning(Class<T> type) {
        return settings().tuning(type);
    }

    Arena arena();

    World world();

    /** A fresh copy of the arena centre location. */
    Location center();

    /** Seeded random for this session; the seed is logged so behaviour can be reproduced. */
    Random random();

    long seed();

    /** Ticks since GO. */
    long gameTicks();

    boolean isOvertime();

    /** Switches the session to overtime (idempotent). */
    void enterOvertime();

    /** Unmodifiable list of alive, online participants. */
    List<Player> alive();

    int aliveCount();

    /**
     * True for a staff test session with a single player: the match keeps running with one player
     * alive instead of ending on "last player standing", so the arena can be tried alone.
     */
    /** A round-based game started round {@code round}: tells other plugins ({@code ArcadeRoundStartEvent}). */
    default void roundStarted(int round) {
    }

    default boolean soloPractice() {
        return false;
    }

    /** The visual QA preview this session runs, or null for normal play. */
    default QaRequest qa() {
        return null;
    }

    /** Sends a debug line to the QA admin. Does nothing outside QA previews. */
    default void qaDebug(Component line) {
    }

    /**
     * Whether {@link #debugLog} writes anything: guard any string building with it, since games call it
     * from per-tick checks.
     */
    default boolean debugLogging() {
        return false;
    }

    /** A measurement line for the console: written when {@code debug: true} or during a QA preview. */
    default void debugLog(String line) {
    }

    /** A game-driven QA preview finished (for example Simon's scripted commands); ends the preview. */
    default void qaComplete() {
    }

    /** Number of players that started the match. */
    int startingCount();

    boolean isAlive(UUID playerId);

    default boolean isAlive(Player player) {
        return isAlive(player.getUniqueId());
    }

    /** Every online participant (alive and spectating). */
    Collection<Player> viewers();

    /** Online participant by id, or {@code null}. */
    Player participant(UUID playerId);

    /**
     * Eliminates a player. Eliminations are applied at the end of the current tick so that
     * simultaneous eliminations are resolved fairly.
     *
     * @param causeKey message key under {@code games.<id>.} describing the elimination
     */
    void eliminate(Player player, String causeKey);

    /** Ends the match with surviving players ranked best first. */
    void finish(List<UUID> survivorsBestFirst);

    /** Latency compensation in ticks for this player, capped by configuration. */
    int compensationTicks(Player player);

    EffectsProfile profile(Player player);

    SessionHud hud();

    SessionFx fx();

    SoundService sounds();

    SessionEntities entities();

    ArenaBlockTracker blocks();

    TaskScheduler tasks();

    Messages messages();

    /** Game message {@code games.<id>.<key>}. */
    Component message(String key, TagResolver... resolvers);

    /** Sends a chat message to every viewer. */
    void broadcast(Component message);

    /** Teleports a participant within the arena (recognised as an arcade teleport). */
    void teleport(Player player, Location destination);

    /** Puts a participant back on their own spawn, with no fall damage or speed carried over. */
    void returnToSpawn(Player player);

    /** Freezes/unfreezes a player's movement (used for controlled phases). */
    void freeze(Player player, boolean frozen);
}
