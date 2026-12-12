package com.cuffcl.arcade.animation;

import org.bukkit.entity.Display;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Builders for display entity transformations. */
public final class Transforms {

    private Transforms() {
    }

    /** Uniform scale, centred on the entity position. */
    public static Transformation centered(float scale) {
        return new Transformation(new Vector3f(-scale / 2f, -scale / 2f, -scale / 2f), new Quaternionf(),
                new Vector3f(scale, scale, scale), new Quaternionf());
    }

    /** Scale for item displays (items are already centred). */
    public static Transformation item(float scale) {
        return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale, scale, scale), new Quaternionf());
    }

    /** Item display scaled and rotated about the Y axis. */
    public static Transformation item(float scale, float yawRadians) {
        return new Transformation(new Vector3f(), new Quaternionf(new AxisAngle4f(yawRadians, 0, 1, 0)),
                new Vector3f(scale, scale, scale), new Quaternionf());
    }

    /** A box of the given size whose bottom centre sits on the entity position. */
    public static Transformation box(float sx, float sy, float sz) {
        return new Transformation(new Vector3f(-sx / 2f, 0, -sz / 2f), new Quaternionf(), new Vector3f(sx, sy, sz),
                new Quaternionf());
    }

    /** A flat square marker of the given radius slightly above the ground. */
    public static Transformation flat(float radius, float thickness) {
        return new Transformation(new Vector3f(-radius, 0.02f, -radius), new Quaternionf(),
                new Vector3f(radius * 2, thickness, radius * 2), new Quaternionf());
    }

    /**
     * A box extending from the entity position outward along the rotated +X axis, used for
     * rotating bars and ring segments. {@code width} is centred on the arm.
     */
    public static Transformation arm(float yawRadians, float innerRadius, float length, float height, float width,
                                     float baseHeight) {
        Quaternionf rotation = new Quaternionf(new AxisAngle4f(yawRadians, 0, 1, 0));
        Vector3f offset = new Vector3f(innerRadius, baseHeight, -width / 2f);
        rotation.transform(offset);
        return new Transformation(offset, rotation, new Vector3f(length, height, width), new Quaternionf());
    }

    /**
     * Applies a new transformation with client-side interpolation over {@code ticks}. A display already on that
     * target is left alone: the delay is always sent, even unchanged, and a client that receives it without a new
     * transformation restarts its last interpolation, so the display jumps back and slides forward again.
     */
    public static void animate(Display display, Transformation target, int ticks) {
        if (display == null || !display.isValid() || same(target, display.getTransformation())) {
            return;
        }
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(Math.max(0, ticks));
        display.setTransformation(target);
    }

    /** Equal to well below anything a player could see; a value read back need not match to the last bit. */
    private static boolean same(Transformation a, Transformation b) {
        float delta = 1.0E-4f;
        return a.getTranslation().equals(b.getTranslation(), delta)
                && a.getScale().equals(b.getScale(), delta)
                && a.getLeftRotation().equals(b.getLeftRotation(), delta)
                && a.getRightRotation().equals(b.getRightRotation(), delta);
    }
}
