package com.cuffcl.arcade.game;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Registry of all known minigames. Main thread only. */
public final class GameRegistry {

    private final Map<String, GameDefinition> games = new LinkedHashMap<>();

    public void register(GameDefinition definition) {
        if (games.containsKey(definition.id())) {
            throw new IllegalArgumentException("A game with id '" + definition.id() + "' is already registered");
        }
        games.put(definition.id(), definition);
    }

    public boolean unregister(String id) {
        return games.remove(normalize(id)) != null;
    }

    public Optional<GameDefinition> find(String id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(games.get(normalize(id)));
    }

    public Collection<GameDefinition> all() {
        return Collections.unmodifiableCollection(games.values());
    }

    public int size() {
        return games.size();
    }

    /** The registry's form of an id: lower case, underscores, and the current id of a renamed game. */
    public static String normalize(String id) {
        return LegacyGames.current(id.toLowerCase(Locale.ROOT).replace('-', '_').trim());
    }
}
