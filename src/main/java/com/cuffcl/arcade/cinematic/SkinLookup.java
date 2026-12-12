package com.cuffcl.arcade.cinematic;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Skins for intro actors played by real players. A player's own profile carries their skin on an
 * online-mode server or behind a proxy that forwards it. On an offline-mode server it carries none,
 * and the server's own lookup only finds the offline UUID (which has no skin), so the skin is asked of
 * Mojang directly, by name: once per player and server run, in the background, when they join.
 * Nothing here ever blocks a tick: an actor whose player's skin has not arrived plays with the plain look.
 */
public final class SkinLookup {

    private static final Map<String, PlayerProfile> FETCHED = new ConcurrentHashMap<>();
    private static final Set<String> TRIED = ConcurrentHashMap.newKeySet();
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private SkinLookup() {
    }

    static boolean hasSkin(PlayerProfile profile) {
        return profile != null && profile.getProperties().stream().anyMatch(p -> "textures".equals(p.getName()));
    }

    /** Starts the background lookup for {@code player} if their profile has no skin and none was tried yet. */
    public static void prefetch(Plugin plugin, Player player) {
        String name = player.getName();
        try {
            if (hasSkin(player.getPlayerProfile()) || !TRIED.add(name.toLowerCase(Locale.ROOT))) {
                return;
            }
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                PlayerProfile profile = fetch(name);
                if (profile != null) {
                    FETCHED.put(name.toLowerCase(Locale.ROOT), profile);
                }
            });
        } catch (RuntimeException | LinkageError ex) {
            // a server without player profiles (test server): nothing to fetch
        }
    }

    /**
     * The account called {@code name} with its skin, from Mojang (name to UUID, then the signed
     * textures), or null if there is no such account or Mojang cannot be reached. Blocking: call off
     * the main thread.
     */
    public static PlayerProfile fetch(String name) {
        try {
            HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
            JsonObject account = get(http, "https://api.mojang.com/users/profiles/minecraft/"
                    + URLEncoder.encode(name, StandardCharsets.UTF_8));
            if (account == null || !account.has("id")) {
                return null;
            }
            String id = account.get("id").getAsString();
            JsonObject session = get(http, "https://sessionserver.mojang.com/session/minecraft/profile/" + id + "?unsigned=false");
            if (session == null || !session.has("properties")) {
                return null;
            }
            PlayerProfile profile = Bukkit.createProfile(dashed(id), account.get("name").getAsString());
            for (JsonElement element : session.getAsJsonArray("properties")) {
                JsonObject p = element.getAsJsonObject();
                profile.setProperty(new ProfileProperty(p.get("name").getAsString(), p.get("value").getAsString(),
                        p.has("signature") ? p.get("signature").getAsString() : null));
            }
            return hasSkin(profile) ? profile : null;
        } catch (IOException | RuntimeException ex) {
            return null;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private static JsonObject get(HttpClient http, String url) throws IOException, InterruptedException {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200 || response.body().isBlank()) {
            return null;
        }
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    private static UUID dashed(String id) {
        return UUID.fromString(id.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));
    }

    /** The profile to dress an actor as {@code player}: their own if it has a skin, else the fetched one, else null. */
    static PlayerProfile skinOf(Player player) {
        PlayerProfile own = player.getPlayerProfile();
        if (hasSkin(own)) {
            return own;
        }
        return FETCHED.get(player.getName().toLowerCase(Locale.ROOT));
    }
}
