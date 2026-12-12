package com.cuffcl.arcade.game;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.arena.ArenaRequirements;
import com.cuffcl.arcade.config.ConfigReader;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import org.bukkit.Material;

/**
 * Immutable description of a minigame. Registering a definition with the {@link GameRegistry}
 * is all another plugin needs to do to add a new game.
 *
 * @param id                    stable lowercase id, e.g. {@code hot_potato}
 * @param displayName           default display name (messages.yml may override)
 * @param accentColor           hex colour used in UI, e.g. {@code #ff9f1c}
 * @param icon                  menu icon
 * @param tagline               one line description
 * @param howToPlay             short tutorial lines shown during countdown and in menus
 * @param typicalSeconds        expected match duration
 * @param defaultMinPlayers     default minimum players
 * @param defaultMaxPlayers     default maximum players
 * @param defaultOvertimeSeconds default time after which overtime starts
 * @param defaultWeight         default scheduler weight
 * @param requirements          arena data needed by the game
 * @param tuningParser          parses the game's {@code tuning} section of games.yml
 * @param factory               creates a fresh game instance for a session
 * @param arenaCapacity         the most players an arena can hold for this game, from its layout
 *                              ({@link Integer#MAX_VALUE} when the layout sets no limit)
 */
public record GameDefinition(
        String id,
        String displayName,
        String accentColor,
        Material icon,
        String tagline,
        List<String> howToPlay,
        int typicalSeconds,
        int defaultMinPlayers,
        int defaultMaxPlayers,
        int defaultOvertimeSeconds,
        double defaultWeight,
        ArenaRequirements requirements,
        Function<ConfigReader, Object> tuningParser,
        Function<GameContext, ArcadeGame> factory,
        ToIntFunction<Arena> arenaCapacity) {

    /** A definition whose arenas hold as many players as their configuration allows. */
    public GameDefinition(String id, String displayName, String accentColor, Material icon, String tagline,
                          List<String> howToPlay, int typicalSeconds, int defaultMinPlayers, int defaultMaxPlayers,
                          int defaultOvertimeSeconds, double defaultWeight, ArenaRequirements requirements,
                          Function<ConfigReader, Object> tuningParser, Function<GameContext, ArcadeGame> factory) {
        this(id, displayName, accentColor, icon, tagline, howToPlay, typicalSeconds, defaultMinPlayers, defaultMaxPlayers,
                defaultOvertimeSeconds, defaultWeight, requirements, tuningParser, factory, arena -> Integer.MAX_VALUE);
    }

    public GameDefinition {
        Objects.requireNonNull(id, "id");
        if (!id.matches("[a-z0-9_]{2,32}")) {
            throw new IllegalArgumentException("Game id must be 2-32 chars of a-z, 0-9 or _: " + id);
        }
        howToPlay = List.copyOf(howToPlay);
        Objects.requireNonNull(requirements, "requirements");
        Objects.requireNonNull(tuningParser, "tuningParser");
        Objects.requireNonNull(factory, "factory");
        Objects.requireNonNull(arenaCapacity, "arenaCapacity");
        if (defaultMinPlayers < 1 || defaultMaxPlayers < defaultMinPlayers) {
            throw new IllegalArgumentException("Invalid player limits for " + id);
        }
    }

    public static Builder builder(String id) {
        return new Builder(id);
    }

    /** Fluent builder keeping game registration readable. */
    public static final class Builder {
        private final String id;
        private String displayName;
        private String accentColor = "#ffffff";
        private Material icon = Material.PAPER;
        private String tagline = "";
        private List<String> howToPlay = List.of();
        private int typicalSeconds = 180;
        private int minPlayers = 2;
        private int maxPlayers = 50;
        private int overtimeSeconds = 180;
        private double weight = 10;
        private ArenaRequirements requirements = ArenaRequirements.builder().build();
        private Function<ConfigReader, Object> tuningParser = r -> null;
        private Function<GameContext, ArcadeGame> factory;
        private ToIntFunction<Arena> arenaCapacity = arena -> Integer.MAX_VALUE;

        private Builder(String id) {
            this.id = id;
            this.displayName = id;
        }

        public Builder name(String name) {
            this.displayName = name;
            return this;
        }

        public Builder color(String hex) {
            this.accentColor = hex;
            return this;
        }

        public Builder icon(Material material) {
            this.icon = material;
            return this;
        }

        public Builder tagline(String text) {
            this.tagline = text;
            return this;
        }

        public Builder howToPlay(String... lines) {
            this.howToPlay = List.of(lines);
            return this;
        }

        public Builder typicalSeconds(int seconds) {
            this.typicalSeconds = seconds;
            return this;
        }

        public Builder players(int min, int max) {
            this.minPlayers = min;
            this.maxPlayers = max;
            return this;
        }

        public Builder overtimeAfter(int seconds) {
            this.overtimeSeconds = seconds;
            return this;
        }

        public Builder weight(double weight) {
            this.weight = weight;
            return this;
        }

        public Builder arena(ArenaRequirements requirements) {
            this.requirements = requirements;
            return this;
        }

        public Builder tuning(Function<ConfigReader, Object> parser) {
            this.tuningParser = parser;
            return this;
        }

        public Builder factory(Function<GameContext, ArcadeGame> factory) {
            this.factory = factory;
            return this;
        }

        /** Limits how many players an arena holds from its layout, e.g. how many stand on its platform. */
        public Builder arenaCapacity(ToIntFunction<Arena> capacity) {
            this.arenaCapacity = capacity;
            return this;
        }

        public GameDefinition build() {
            return new GameDefinition(id, displayName, accentColor, icon, tagline, howToPlay, typicalSeconds,
                    minPlayers, maxPlayers, overtimeSeconds, weight, requirements, tuningParser, factory, arenaCapacity);
        }
    }
}
