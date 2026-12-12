package com.cuffcl.arcade.arena;

import com.cuffcl.arcade.util.Vec3;
import java.util.Locale;
import org.bukkit.Location;
import org.bukkit.World;

/** Immutable arena position with orientation. */
public record ArenaPoint(double x, double y, double z, float yaw, float pitch) {

    public static ArenaPoint of(Location location) {
        return new ArenaPoint(round(location.getX()), round(location.getY()), round(location.getZ()),
                (float) round(location.getYaw()), (float) round(location.getPitch()));
    }

    /** Snaps to the centre of the block the location is in, keeping orientation. */
    public static ArenaPoint centered(Location location) {
        return new ArenaPoint(location.getBlockX() + 0.5, location.getY(), location.getBlockZ() + 0.5,
                Math.round(location.getYaw() / 45f) * 45f, 0f);
    }

    public Location toLocation(World world) {
        return new Location(world, x, y, z, yaw, pitch);
    }

    public Vec3 vec() {
        return new Vec3(x, y, z);
    }

    public ArenaPoint translate(double dx, double dy, double dz) {
        return new ArenaPoint(x + dx, y + dy, z + dz, yaw, pitch);
    }

    public String serialize() {
        return String.format(Locale.ROOT, "%.3f,%.3f,%.3f,%.1f,%.1f", x, y, z, yaw, pitch);
    }

    public static ArenaPoint parse(String raw) {
        String[] parts = raw.split(",");
        if (parts.length != 3 && parts.length != 5) {
            throw new IllegalArgumentException("Expected x,y,z[,yaw,pitch] but got '" + raw + "'");
        }
        double x = Double.parseDouble(parts[0].trim());
        double y = Double.parseDouble(parts[1].trim());
        double z = Double.parseDouble(parts[2].trim());
        float yaw = parts.length == 5 ? Float.parseFloat(parts[3].trim()) : 0f;
        float pitch = parts.length == 5 ? Float.parseFloat(parts[4].trim()) : 0f;
        return new ArenaPoint(x, y, z, yaw, pitch);
    }

    public String describe() {
        return String.format(Locale.ROOT, "%.1f, %.1f, %.1f", x, y, z);
    }

    private static double round(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
