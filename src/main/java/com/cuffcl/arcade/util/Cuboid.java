package com.cuffcl.arcade.util;

import java.util.Map;

/**
 * Immutable inclusive block region. Coordinates are block coordinates; a position is
 * inside when its block coordinates are within the inclusive bounds.
 */
public record Cuboid(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

    public Cuboid {
        if (minX > maxX || minY > maxY || minZ > maxZ) {
            throw new IllegalArgumentException("Cuboid min must not exceed max: " + minX + "," + minY + "," + minZ
                    + " -> " + maxX + "," + maxY + "," + maxZ);
        }
    }

    public static Cuboid of(int x1, int y1, int z1, int x2, int y2, int z2) {
        return new Cuboid(Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
                Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2));
    }

    public boolean contains(int x, int y, int z) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    public boolean contains(double x, double y, double z) {
        return contains(floor(x), floor(y), floor(z));
    }

    public boolean contains(Vec3 v) {
        return contains(v.x(), v.y(), v.z());
    }

    public boolean containsColumn(double x, double z) {
        int bx = floor(x);
        int bz = floor(z);
        return bx >= minX && bx <= maxX && bz >= minZ && bz <= maxZ;
    }

    /** True if the position is standing on (or slightly above) this region's top surface. */
    public boolean isStandingOn(double x, double y, double z, double tolerance) {
        return containsColumn(x, z) && y >= maxY + 1 - tolerance && y <= maxY + 1 + tolerance;
    }

    public boolean containsCuboid(Cuboid other) {
        return contains(other.minX, other.minY, other.minZ) && contains(other.maxX, other.maxY, other.maxZ);
    }

    public int sizeX() {
        return maxX - minX + 1;
    }

    public int sizeY() {
        return maxY - minY + 1;
    }

    public int sizeZ() {
        return maxZ - minZ + 1;
    }

    public long volume() {
        return (long) sizeX() * sizeY() * sizeZ();
    }

    public Vec3 center() {
        return new Vec3((minX + maxX + 1) / 2.0, (minY + maxY + 1) / 2.0, (minZ + maxZ + 1) / 2.0);
    }

    public Cuboid expand(int amount) {
        return new Cuboid(minX - amount, minY - amount, minZ - amount, maxX + amount, maxY + amount, maxZ + amount);
    }

    public Cuboid translate(int dx, int dy, int dz) {
        return new Cuboid(minX + dx, minY + dy, minZ + dz, maxX + dx, maxY + dy, maxZ + dz);
    }

    /** Smallest horizontal distance from the given column to the region edge, 0 when outside. */
    public double horizontalInset(double x, double z) {
        if (!containsColumn(x, z)) {
            return 0;
        }
        double dx = Math.min(x - minX, maxX + 1 - x);
        double dz = Math.min(z - minZ, maxZ + 1 - z);
        return Math.min(dx, dz);
    }

    public Map<String, Object> serialize() {
        return Map.of("min", minX + "," + minY + "," + minZ, "max", maxX + "," + maxY + "," + maxZ);
    }

    public String describe() {
        return "(" + minX + ", " + minY + ", " + minZ + ") -> (" + maxX + ", " + maxY + ", " + maxZ + ")";
    }

    public static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }
}
