package com.cuffcl.arcade.listener;

import com.cuffcl.arcade.ArcadeCore;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;

/**
 * Safety net against orphaned visuals: arcade display entities are non-persistent, but if one is
 * ever loaded from disk without an owning session it is removed immediately.
 */
public final class EntityGuardListener implements Listener {

    private final ArcadeCore core;

    public EntityGuardListener(ArcadeCore core) {
        this.core = core;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (!(entity instanceof Display)) {
                continue;
            }
            String session = entity.getPersistentDataContainer().get(core.entityTag(), PersistentDataType.STRING);
            if (session != null && core.sessions().find(session).isEmpty()) {
                entity.remove();
                core.debug().log("Removed orphaned arcade display entity from session " + session);
            }
        }
    }
}
