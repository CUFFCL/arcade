package com.cuffcl.arcade.game.games.voidgaze;

import com.cuffcl.arcade.util.Vec3;
import java.util.logging.Logger;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * Line of sight through blocks. Uses the server's ray tracer; if the server implementation does
 * not provide one, falls back to a voxel traversal over occluding blocks.
 */
public final class BlockSight implements GazeMath.LineOfSight {

    private static boolean nativeAvailable = true;

    private final World world;
    private final double maxRange;

    public BlockSight(World world, double maxRange) {
        this.world = world;
        this.maxRange = maxRange;
    }

    @Override
    public boolean clear(Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        double distance = delta.length();
        if (distance < 0.5) {
            return true;
        }
        if (distance > maxRange) {
            return false;
        }
        if (nativeAvailable) {
            try {
                RayTraceResult hit = world.rayTraceBlocks(new Location(world, from.x(), from.y(), from.z()),
                        new Vector(delta.x(), delta.y(), delta.z()).normalize(), distance - 0.3, FluidCollisionMode.NEVER, true);
                return hit == null;
            } catch (RuntimeException ex) {
                nativeAvailable = false;
                Logger.getLogger("Arcade").info("Block ray tracing unavailable (" + ex.getClass().getSimpleName()
                        + "); using voxel line of sight");
            }
        }
        return voxelClear(from, to);
    }

    /** Amanatides and Woo voxel traversal; any occluding block between the points blocks sight. */
    boolean voxelClear(Vec3 from, Vec3 to) {
        int x = (int) Math.floor(from.x());
        int y = (int) Math.floor(from.y());
        int z = (int) Math.floor(from.z());
        int endX = (int) Math.floor(to.x());
        int endY = (int) Math.floor(to.y());
        int endZ = (int) Math.floor(to.z());
        Vec3 d = to.subtract(from);
        int stepX = (int) Math.signum(d.x());
        int stepY = (int) Math.signum(d.y());
        int stepZ = (int) Math.signum(d.z());
        double tMaxX = boundary(from.x(), d.x());
        double tMaxY = boundary(from.y(), d.y());
        double tMaxZ = boundary(from.z(), d.z());
        double tDeltaX = d.x() == 0 ? Double.MAX_VALUE : Math.abs(1 / d.x());
        double tDeltaY = d.y() == 0 ? Double.MAX_VALUE : Math.abs(1 / d.y());
        double tDeltaZ = d.z() == 0 ? Double.MAX_VALUE : Math.abs(1 / d.z());
        int guard = 0;
        while ((x != endX || y != endY || z != endZ) && guard++ < 512) {
            if (tMaxX < tMaxY && tMaxX < tMaxZ) {
                x += stepX;
                tMaxX += tDeltaX;
            } else if (tMaxY < tMaxZ) {
                y += stepY;
                tMaxY += tDeltaY;
            } else {
                z += stepZ;
                tMaxZ += tDeltaZ;
            }
            if ((x != endX || y != endY || z != endZ) && world.getBlockAt(x, y, z).getType().isOccluding()) {
                return false;
            }
        }
        return true;
    }

    private static double boundary(double origin, double direction) {
        if (direction == 0) {
            return Double.MAX_VALUE;
        }
        double cell = Math.floor(origin);
        double next = direction > 0 ? cell + 1 - origin : origin - cell;
        return next / Math.abs(direction);
    }
}
