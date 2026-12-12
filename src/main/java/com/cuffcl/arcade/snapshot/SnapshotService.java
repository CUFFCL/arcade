package com.cuffcl.arcade.snapshot;

import com.cuffcl.arcade.integration.IntegrationRegistry;
import com.cuffcl.arcade.util.ServerCompat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scoreboard.Scoreboard;

/**
 * Captures, applies and restores player state. Main thread only.
 *
 * <p>Persistent markers in the player's data container make crash recovery idempotent: the
 * {@code session} marker is written when arena state is applied and the {@code restored} marker
 * when own state is restored. Both are saved atomically with the player's inventory by the
 * server, so a recovery never applies a snapshot twice to a player who already got it back.
 */
public final class SnapshotService {

    private static final Attribute[] MANAGED_ATTRIBUTES = {Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH};

    private final Plugin plugin;
    private final IntegrationRegistry integrations;
    private final Logger logger;
    private final NamespacedKey sessionMarker;
    private final NamespacedKey restoredMarker;
    private final NamespacedKey freezeModifier;
    private final Map<UUID, Scoreboard> liveScoreboards = new HashMap<>();
    /** Server tick each player was last put back in their own world. */
    private final Map<UUID, Integer> returnedAt = new HashMap<>();

    public SnapshotService(Plugin plugin, IntegrationRegistry integrations) {
        this.plugin = plugin;
        this.integrations = integrations;
        this.logger = plugin.getLogger();
        this.sessionMarker = new NamespacedKey(plugin, "session");
        this.restoredMarker = new NamespacedKey(plugin, "restored");
        this.freezeModifier = new NamespacedKey(plugin, "freeze");
    }

    public PlayerSnapshot capture(Player player, String sessionId) {
        PlayerInventory inv = player.getInventory();
        Location loc = player.getLocation();
        liveScoreboards.put(player.getUniqueId(), player.getScoreboard());
        return new PlayerSnapshot(
                player.getUniqueId(),
                player.getName(),
                sessionId,
                System.currentTimeMillis(),
                loc.getWorld().getName(),
                loc.getX(), loc.getY(), loc.getZ(), loc.getYaw(), loc.getPitch(),
                inv.getStorageContents(),
                inv.getArmorContents(),
                inv.getItemInOffHand(),
                inv.getHeldItemSlot(),
                player.getExp(),
                player.getLevel(),
                player.getTotalExperience(),
                player.getHealth(),
                player.getFoodLevel(),
                player.getSaturation(),
                player.getExhaustion(),
                player.getAbsorptionAmount(),
                new ArrayList<>(player.getActivePotionEffects()),
                player.getGameMode(),
                player.getAllowFlight(),
                player.isFlying(),
                player.getWalkSpeed(),
                player.getFlySpeed(),
                player.getFireTicks(),
                player.getFallDistance(),
                player.getRemainingAir(),
                player.getFreezeTicks(),
                player.isGlowing(),
                player.isCollidable(),
                integrations.captureAll(player));
    }

    /** Puts the player into a clean, neutral minigame state. */
    public void applyArenaState(Player player, String sessionId) {
        player.closeInventory();
        PlayerInventory inv = player.getInventory();
        inv.clear();
        inv.setArmorContents(new ItemStack[4]);
        inv.setItemInOffHand(null);
        inv.setHeldItemSlot(0);
        player.setItemOnCursor(null);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        player.setGameMode(GameMode.ADVENTURE);
        player.setAllowFlight(false);
        player.setFlying(false);
        player.setWalkSpeed(0.2f);
        player.setFlySpeed(0.1f);
        player.setExp(0f);
        player.setLevel(0);
        player.setHealth(maxHealth(player));
        player.setFoodLevel(20);
        player.setSaturation(20f);
        player.setExhaustion(0f);
        player.setAbsorptionAmount(0);
        player.setFireTicks(0);
        player.setFallDistance(0f);
        player.setRemainingAir(player.getMaximumAir());
        player.setFreezeTicks(0);
        player.setGlowing(false);
        player.setCollidable(false);
        player.getPersistentDataContainer().set(sessionMarker, PersistentDataType.STRING, sessionId);
        integrations.enterArena(player);
    }

    /**
     * Restores everything except the location. Returns {@code true} when the post-restore
     * verification passed.
     */
    public boolean restoreState(Player player, PlayerSnapshot s) {
        clearArenaModifiers(player);
        player.closeInventory();
        player.setItemOnCursor(null);
        PlayerInventory inv = player.getInventory();
        inv.clear();
        inv.setStorageContents(fit(s.storage(), inv.getStorageContents().length));
        inv.setArmorContents(fit(s.armor(), 4));
        inv.setItemInOffHand(s.offhand());
        inv.setHeldItemSlot(Math.max(0, Math.min(8, s.heldSlot())));
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        for (PotionEffect effect : s.effects()) {
            player.addPotionEffect(effect);
        }
        ServerCompat.releaseCamera(player);
        player.setGameMode(s.gameMode());
        player.setAllowFlight(s.allowFlight() || s.gameMode() == GameMode.CREATIVE || s.gameMode() == GameMode.SPECTATOR);
        player.setFlying(player.getAllowFlight() && s.flying());
        player.setWalkSpeed(clampSpeed(s.walkSpeed(), 0.2f));
        player.setFlySpeed(clampSpeed(s.flySpeed(), 0.1f));
        player.setExp(Math.max(0f, Math.min(0.9999f, s.exp())));
        player.setLevel(Math.max(0, s.level()));
        player.setTotalExperience(Math.max(0, s.totalExperience()));
        double health = Math.max(0.5, Math.min(maxHealth(player), s.health()));
        player.setHealth(health);
        player.setFoodLevel(Math.max(0, Math.min(20, s.food())));
        player.setSaturation(Math.max(0f, s.saturation()));
        player.setExhaustion(Math.max(0f, s.exhaustion()));
        player.setAbsorptionAmount(Math.max(0, s.absorption()));
        player.setFireTicks(s.fireTicks());
        player.setFallDistance(s.fallDistance());
        player.setRemainingAir(Math.max(0, Math.min(player.getMaximumAir(), s.remainingAir())));
        player.setFreezeTicks(Math.max(0, s.freezeTicks()));
        player.setGlowing(s.glowing());
        player.setCollidable(s.collidable());
        Scoreboard board = liveScoreboards.remove(player.getUniqueId());
        player.setScoreboard(board != null ? board : Bukkit.getScoreboardManager().getMainScoreboard());
        boolean integrationsOk = integrations.restoreAll(player, s.integrationData());
        PersistentDataContainer pdc = player.getPersistentDataContainer();
        pdc.remove(sessionMarker);
        pdc.set(restoredMarker, PersistentDataType.STRING, s.sessionId());
        returnedAt.put(player.getUniqueId(), Bukkit.getCurrentTick());
        // the last results line ("Returning in 1s") and title would linger for a moment on the main world
        player.sendActionBar(Component.empty());
        player.clearTitle();
        boolean verified = verify(player, s);
        if (!verified) {
            logger.severe("Restoration verification failed for " + player.getName() + " (session " + s.sessionId()
                    + "); the recovery snapshot is kept on disk for staff review");
        }
        return verified && integrationsOk;
    }

    private static ItemStack[] fit(ItemStack[] items, int size) {
        ItemStack[] out = new ItemStack[size];
        System.arraycopy(items, 0, out, 0, Math.min(size, items.length));
        return out;
    }

    private static float clampSpeed(float value, float def) {
        if (!Float.isFinite(value) || value < -1f || value > 1f) {
            return def;
        }
        return value;
    }

    private boolean verify(Player player, PlayerSnapshot s) {
        int count = 0;
        PlayerInventory inv = player.getInventory();
        for (ItemStack item : inv.getStorageContents()) {
            if (!PlayerSnapshot.isEmpty(item)) {
                count++;
            }
        }
        for (ItemStack item : inv.getArmorContents()) {
            if (!PlayerSnapshot.isEmpty(item)) {
                count++;
            }
        }
        if (!PlayerSnapshot.isEmpty(inv.getItemInOffHand())) {
            count++;
        }
        return count == s.itemStackCount() && player.getGameMode() == s.gameMode();
    }

    /** Destination for returning the player, falling back to the main world spawn. */
    public Location returnLocation(PlayerSnapshot s) {
        World world = Bukkit.getWorld(s.worldName());
        if (world == null) {
            logger.warning("World '" + s.worldName() + "' for " + s.playerName()
                    + " is not loaded; returning them to the main world spawn instead");
            return Bukkit.getWorlds().get(0).getSpawnLocation();
        }
        return new Location(world, s.x(), s.y(), s.z(), s.yaw(), s.pitch());
    }

    public void freeze(Player player) {
        for (Attribute attribute : MANAGED_ATTRIBUTES) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance != null && instance.getModifier(freezeModifier) == null) {
                instance.addTransientModifier(new AttributeModifier(freezeModifier, -1.0,
                        AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            }
        }
    }

    public void unfreeze(Player player) {
        for (Attribute attribute : MANAGED_ATTRIBUTES) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance != null && instance.getModifier(freezeModifier) != null) {
                instance.removeModifier(freezeModifier);
            }
        }
    }

    public boolean isFrozen(Player player) {
        AttributeInstance instance = player.getAttribute(Attribute.MOVEMENT_SPEED);
        return instance != null && instance.getModifier(freezeModifier) != null;
    }

    /** Removes every attribute modifier owned by this plugin from the managed attributes. */
    public void clearArenaModifiers(Player player) {
        String namespace = plugin.getName().toLowerCase(Locale.ROOT);
        for (Attribute attribute : MANAGED_ATTRIBUTES) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance == null) {
                continue;
            }
            List<AttributeModifier> ours = new ArrayList<>();
            for (AttributeModifier modifier : instance.getModifiers()) {
                if (modifier.getKey().getNamespace().equals(namespace)) {
                    ours.add(modifier);
                }
            }
            ours.forEach(instance::removeModifier);
        }
    }

    public Optional<String> activeSessionMarker(Player player) {
        return Optional.ofNullable(player.getPersistentDataContainer().get(sessionMarker, PersistentDataType.STRING));
    }

    public Optional<String> restoredMarker(Player player) {
        return Optional.ofNullable(player.getPersistentDataContainer().get(restoredMarker, PersistentDataType.STRING));
    }

    /** Whether this player came back from a match within the last {@code ticks} server ticks. */
    public boolean justReturned(UUID playerId, int ticks) {
        Integer at = returnedAt.get(playerId);
        if (at == null) {
            return false;
        }
        if (Bukkit.getCurrentTick() - at > ticks) {
            returnedAt.remove(playerId);
            return false;
        }
        return true;
    }

    public void forgetScoreboard(UUID playerId) {
        liveScoreboards.remove(playerId);
    }

    private static double maxHealth(Player player) {
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        return max == null ? 20.0 : Math.max(1.0, max.getValue());
    }
}
