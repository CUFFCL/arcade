package com.cuffcl.arcade.snapshot;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Converts snapshots to and from a self describing YAML document. Items are stored with Paper's
 * versioned NBT serialisation so they survive server upgrades.
 */
public final class SnapshotCodec {

    public static final int FORMAT_VERSION = 1;

    private SnapshotCodec() {
    }

    public static String encode(PlayerSnapshot s) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("format", FORMAT_VERSION);
        yaml.set("player.uuid", s.playerId().toString());
        yaml.set("player.name", s.playerName());
        yaml.set("session", s.sessionId());
        yaml.set("captured-at", s.capturedAtMillis());
        yaml.set("location.world", s.worldName());
        yaml.set("location.x", s.x());
        yaml.set("location.y", s.y());
        yaml.set("location.z", s.z());
        yaml.set("location.yaw", (double) s.yaw());
        yaml.set("location.pitch", (double) s.pitch());
        yaml.set("inventory.storage", encodeItems(s.storage()));
        yaml.set("inventory.armor", encodeItems(s.armor()));
        yaml.set("inventory.offhand", encodeItems(new ItemStack[] {s.offhand()}));
        yaml.set("inventory.held-slot", s.heldSlot());
        yaml.set("xp.exp", (double) s.exp());
        yaml.set("xp.level", s.level());
        yaml.set("xp.total", s.totalExperience());
        yaml.set("vitals.health", s.health());
        yaml.set("vitals.food", s.food());
        yaml.set("vitals.saturation", (double) s.saturation());
        yaml.set("vitals.exhaustion", (double) s.exhaustion());
        yaml.set("vitals.absorption", s.absorption());
        yaml.set("vitals.fire-ticks", s.fireTicks());
        yaml.set("vitals.fall-distance", (double) s.fallDistance());
        yaml.set("vitals.remaining-air", s.remainingAir());
        yaml.set("vitals.freeze-ticks", s.freezeTicks());
        List<Map<String, Object>> effects = new ArrayList<>();
        for (PotionEffect e : s.effects()) {
            Map<String, Object> m = new HashMap<>();
            m.put("type", e.getType().getKey().toString());
            m.put("duration", e.getDuration());
            m.put("amplifier", e.getAmplifier());
            m.put("ambient", e.isAmbient());
            m.put("particles", e.hasParticles());
            m.put("icon", e.hasIcon());
            effects.add(m);
        }
        yaml.set("effects", effects);
        yaml.set("state.gamemode", s.gameMode().name());
        yaml.set("state.allow-flight", s.allowFlight());
        yaml.set("state.flying", s.flying());
        yaml.set("state.walk-speed", (double) s.walkSpeed());
        yaml.set("state.fly-speed", (double) s.flySpeed());
        yaml.set("state.glowing", s.glowing());
        yaml.set("state.collidable", s.collidable());
        s.integrationData().forEach((integration, data) ->
                data.forEach((k, v) -> yaml.set("integrations." + integration + "." + k, v)));
        return yaml.saveToString();
    }

    public static PlayerSnapshot decode(String text) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
        } catch (InvalidConfigurationException ex) {
            throw new IllegalArgumentException("Corrupt snapshot document", ex);
        }
        int format = yaml.getInt("format", -1);
        if (format != FORMAT_VERSION) {
            throw new IllegalArgumentException("Unsupported snapshot format " + format);
        }
        List<PotionEffect> effects = new ArrayList<>();
        for (Map<?, ?> m : yaml.getMapList("effects")) {
            NamespacedKey key = NamespacedKey.fromString(String.valueOf(m.get("type")));
            PotionEffectType type = key == null ? null : Registry.EFFECT.get(key);
            if (type == null) {
                continue;
            }
            effects.add(new PotionEffect(type, toInt(m.get("duration")), toInt(m.get("amplifier")),
                    Boolean.TRUE.equals(m.get("ambient")), !Boolean.FALSE.equals(m.get("particles")),
                    !Boolean.FALSE.equals(m.get("icon"))));
        }
        Map<String, Map<String, String>> integrations = new HashMap<>();
        ConfigurationSection integrationSection = yaml.getConfigurationSection("integrations");
        if (integrationSection != null) {
            for (String integration : integrationSection.getKeys(false)) {
                ConfigurationSection data = integrationSection.getConfigurationSection(integration);
                Map<String, String> values = new HashMap<>();
                if (data != null) {
                    for (String k : data.getKeys(false)) {
                        values.put(k, data.getString(k, ""));
                    }
                }
                integrations.put(integration, values);
            }
        }
        ItemStack[] offhand = decodeItems(yaml.getString("inventory.offhand", ""));
        return new PlayerSnapshot(
                UUID.fromString(yaml.getString("player.uuid", "")),
                yaml.getString("player.name", "unknown"),
                yaml.getString("session", ""),
                yaml.getLong("captured-at"),
                yaml.getString("location.world", "world"),
                yaml.getDouble("location.x"),
                yaml.getDouble("location.y"),
                yaml.getDouble("location.z"),
                (float) yaml.getDouble("location.yaw"),
                (float) yaml.getDouble("location.pitch"),
                decodeItems(yaml.getString("inventory.storage", "")),
                decodeItems(yaml.getString("inventory.armor", "")),
                offhand.length > 0 ? offhand[0] : null,
                yaml.getInt("inventory.held-slot"),
                (float) yaml.getDouble("xp.exp"),
                yaml.getInt("xp.level"),
                yaml.getInt("xp.total"),
                yaml.getDouble("vitals.health", 20),
                yaml.getInt("vitals.food", 20),
                (float) yaml.getDouble("vitals.saturation", 5),
                (float) yaml.getDouble("vitals.exhaustion"),
                yaml.getDouble("vitals.absorption"),
                effects,
                parseGameMode(yaml.getString("state.gamemode", "SURVIVAL")),
                yaml.getBoolean("state.allow-flight"),
                yaml.getBoolean("state.flying"),
                (float) yaml.getDouble("state.walk-speed", 0.2),
                (float) yaml.getDouble("state.fly-speed", 0.1),
                yaml.getInt("vitals.fire-ticks"),
                (float) yaml.getDouble("vitals.fall-distance"),
                yaml.getInt("vitals.remaining-air", 300),
                yaml.getInt("vitals.freeze-ticks"),
                yaml.getBoolean("state.glowing"),
                yaml.getBoolean("state.collidable", true),
                integrations);
    }

    private static GameMode parseGameMode(String raw) {
        try {
            return GameMode.valueOf(raw.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return GameMode.SURVIVAL;
        }
    }

    private static int toInt(Object o) {
        return o instanceof Number n ? n.intValue() : 0;
    }

    /** Encodes an item array as Base64; empty slots are preserved positionally. */
    public static String encodeItems(ItemStack[] items) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(items.length);
            for (ItemStack item : items) {
                if (PlayerSnapshot.isEmpty(item)) {
                    out.writeInt(0);
                } else {
                    byte[] data = item.serializeAsBytes();
                    out.writeInt(data.length);
                    out.write(data);
                }
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    public static ItemStack[] decodeItems(String base64) {
        if (base64 == null || base64.isEmpty()) {
            return new ItemStack[0];
        }
        byte[] raw = Base64.getDecoder().decode(base64);
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw))) {
            int length = in.readInt();
            if (length < 0 || length > 256) {
                throw new IllegalArgumentException("Implausible item array length " + length);
            }
            ItemStack[] items = new ItemStack[length];
            for (int i = 0; i < length; i++) {
                int size = in.readInt();
                if (size < 0 || size > raw.length) {
                    throw new IllegalArgumentException("Corrupt item entry size " + size);
                }
                if (size > 0) {
                    byte[] data = in.readNBytes(size);
                    items[i] = ItemStack.deserializeBytes(data);
                }
            }
            return items;
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
