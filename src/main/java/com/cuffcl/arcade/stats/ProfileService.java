package com.cuffcl.arcade.stats;

import com.cuffcl.arcade.cinematic.CinematicPreference;
import com.cuffcl.arcade.fx.EffectsProfile;
import com.cuffcl.arcade.storage.ProfileData;
import com.cuffcl.arcade.storage.StorageService;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Logger;
import org.bukkit.entity.Player;

/**
 * Caches profiles of online players on the main thread and persists them asynchronously.
 * Profiles of offline players are updated entirely on the storage thread.
 */
public final class ProfileService {

    private final StorageService storage;
    private final Executor main;
    private final Logger logger;
    private final Supplier<CinematicPreference> defaultCinematics;
    private final Supplier<EffectsProfile> defaultEffects;
    private final Map<UUID, ProfileData> online = new HashMap<>();
    private final Set<UUID> dirty = new HashSet<>();
    private final Map<UUID, ProfileData> placeholders = new HashMap<>();

    public ProfileService(StorageService storage, Executor main, Logger logger,
                          Supplier<CinematicPreference> defaultCinematics, Supplier<EffectsProfile> defaultEffects) {
        this.storage = storage;
        this.main = main;
        this.logger = logger;
        this.defaultCinematics = defaultCinematics;
        this.defaultEffects = defaultEffects;
    }

    /** Loads a profile for a joining player. */
    public CompletableFuture<ProfileData> load(Player player) {
        UUID id = player.getUniqueId();
        String name = player.getName();
        CinematicPreference cin = defaultCinematics.get();
        EffectsProfile fx = defaultEffects.get();
        return storage.submit("load profile " + name, b -> b.loadProfile(id, name, cin, fx))
                .thenApplyAsync(data -> {
                    ProfileData placeholder = placeholders.remove(id);
                    if (placeholder != null) {
                        mergeTransient(placeholder, data);
                    }
                    online.put(id, data);
                    return data;
                }, main);
    }

    /** Settings changed before the profile finished loading are carried over. */
    private static void mergeTransient(ProfileData from, ProfileData into) {
        into.cinematicsSeen.addAll(from.cinematicsSeen);
    }

    /**
     * Profile of an online player. Returns a temporary default profile until loading finished, so
     * callers never have to deal with {@code null}.
     */
    public ProfileData get(Player player) {
        ProfileData data = online.get(player.getUniqueId());
        if (data != null) {
            return data;
        }
        return placeholders.computeIfAbsent(player.getUniqueId(),
                id -> new ProfileData(id, player.getName(), defaultCinematics.get(), defaultEffects.get()));
    }

    public ProfileData getIfLoaded(UUID id) {
        return online.get(id);
    }

    public EffectsProfile effects(Player player) {
        return get(player).effects;
    }

    public boolean soundsEnabled(Player player) {
        return get(player).sounds;
    }

    public void markDirty(UUID id) {
        if (online.containsKey(id)) {
            dirty.add(id);
        }
    }

    /** Applies a change to an online or offline player's profile and persists it. */
    public CompletableFuture<Void> update(UUID id, String name, Consumer<ProfileData> change) {
        ProfileData data = online.get(id);
        if (data != null) {
            change.accept(data);
            dirty.add(id);
            return CompletableFuture.completedFuture(null);
        }
        CinematicPreference cin = defaultCinematics.get();
        EffectsProfile fx = defaultEffects.get();
        return storage.submit("update offline profile " + id, b -> {
            ProfileData loaded = b.loadProfile(id, name, cin, fx);
            change.accept(loaded);
            b.saveProfile(loaded);
            return null;
        });
    }

    public CompletableFuture<Void> save(UUID id) {
        ProfileData data = online.get(id);
        if (data == null) {
            return CompletableFuture.completedFuture(null);
        }
        dirty.remove(id);
        ProfileData copy = data.copy();
        return storage.<Void>submit("save profile " + copy.name, b -> {
            b.saveProfile(copy);
            return null;
        }).exceptionally(ex -> {
            main.execute(() -> dirty.add(id));
            return null;
        });
    }

    /** Saves and forgets a quitting player's profile. */
    public void unload(UUID id) {
        placeholders.remove(id);
        if (online.containsKey(id)) {
            save(id);
            online.remove(id);
            dirty.remove(id);
        }
    }

    /** Periodic save of changed profiles. */
    public void saveDirty() {
        for (UUID id : Set.copyOf(dirty)) {
            save(id);
        }
    }

    public void saveAllNow() {
        for (UUID id : Set.copyOf(online.keySet())) {
            save(id);
        }
        logger.fine("Queued " + online.size() + " profile saves");
    }

    public Collection<ProfileData> loaded() {
        return Collections.unmodifiableCollection(online.values());
    }
}
