package com.cuffcl.arcade.session;

import com.cuffcl.arcade.util.ServerCompat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;

/**
 * Owns every display entity a session spawns. Entities are non-persistent (never saved to disk),
 * hidden by default and shown only to the session's viewers, tagged with the session id and
 * removed when the session closes. A hard cap keeps entity counts bounded.
 */
public final class SessionEntities {

    private final Plugin plugin;
    private final String sessionId;
    private final NamespacedKey tagKey;
    private final int maxEntities;
    private final Supplier<Collection<Player>> viewers;
    private final List<Entity> entities = new ArrayList<>();
    private int peak;
    private long denied;

    public SessionEntities(Plugin plugin, String sessionId, NamespacedKey tagKey, int maxEntities,
                           Supplier<Collection<Player>> viewers) {
        this.plugin = plugin;
        this.sessionId = sessionId;
        this.tagKey = tagKey;
        this.maxEntities = maxEntities;
        this.viewers = viewers;
    }

    /**
     * Spawns a display entity, or returns {@code null} when the session's entity budget is used
     * up. Callers must treat visuals as optional; gameplay never depends on an entity existing.
     */
    public <T extends Display> T spawn(Location at, Class<T> type, Consumer<T> setup) {
        return spawnEntity(at, type, setup);
    }

    /**
     * Spawns any non-persistent, session-tagged entity under the same budget and visibility rules
     * (used for cinematic actors such as mannequins). Returns {@code null} when over budget or when
     * the server cannot spawn the type.
     */
    public <T extends Entity> T spawnEntity(Location at, Class<T> type, Consumer<T> setup) {
        prune();
        if (entities.size() >= maxEntities || at.getWorld() == null) {
            denied++;
            return null;
        }
        T entity;
        try {
            entity = at.getWorld().spawn(at, type, e -> {
                e.setPersistent(false);
                ServerCompat.hideByDefault(e);
                e.getPersistentDataContainer().set(tagKey, PersistentDataType.STRING, sessionId);
                setup.accept(e);
            });
        } catch (RuntimeException unsupported) {
            denied++;
            return null;
        }
        for (Player viewer : viewers.get()) {
            viewer.showEntity(plugin, entity);
        }
        entities.add(entity);
        peak = Math.max(peak, entities.size());
        return entity;
    }

    public BlockDisplay block(Location at, BlockData data, Transformation transformation, Consumer<BlockDisplay> extra) {
        return spawn(at, BlockDisplay.class, d -> {
            d.setBlock(data);
            if (transformation != null) {
                d.setTransformation(transformation);
            }
            if (extra != null) {
                extra.accept(d);
            }
        });
    }

    public ItemDisplay item(Location at, ItemStack item, Transformation transformation, Consumer<ItemDisplay> extra) {
        return spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(item);
            if (transformation != null) {
                d.setTransformation(transformation);
            }
            if (extra != null) {
                extra.accept(d);
            }
        });
    }

    public TextDisplay text(Location at, Component text, Consumer<TextDisplay> extra) {
        return spawn(at, TextDisplay.class, d -> {
            d.text(text);
            ServerCompat.billboard(d, Display.Billboard.CENTER);
            d.setDefaultBackground(false);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.setShadowed(true);
            if (extra != null) {
                extra.accept(d);
            }
        });
    }

    public void remove(Entity entity) {
        if (entity == null) {
            return;
        }
        entities.remove(entity);
        if (entity.isValid()) {
            entity.remove();
        }
    }

    public void removeAll() {
        for (Entity entity : entities) {
            if (entity.isValid()) {
                entity.remove();
            }
        }
        entities.clear();
    }

    private void prune() {
        Iterator<Entity> it = entities.iterator();
        while (it.hasNext()) {
            if (!it.next().isValid()) {
                it.remove();
            }
        }
    }

    public int count() {
        return entities.size();
    }

    public int peak() {
        return peak;
    }

    public long denied() {
        return denied;
    }

    public int capacity() {
        return maxEntities;
    }
}
