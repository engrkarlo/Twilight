/* Copyright (c) 2026 siberanka. Twilight License (PolyForm Noncommercial 1.0.0 + terms), see LICENSE. */
package com.siberanka.twilight.integration.mob;

/**
 * The launch of a Riptide trident, as Java's {@code TridentItem#releaseUsing} computes it.
 *
 * <p>A Bedrock client launches itself only with the real {@code minecraft:trident} item. A custom trident reaches
 * Bedrock as a Geyser custom item, so the client never launches; it only plays the spin pose that the Java server's
 * spin attack flag asks for. {@link GeyserCustomRiptide} sends the launch the client skipped, and this class holds
 * its numbers so they can be tested without Geyser's classes.
 *
 * <p>Java pushes the player along the look direction with {@code 3 * (1 + level) / 4} blocks per tick: 1.5, 2.25
 * and 3.0 for Riptide I to III (the {@code trident_spin_attack_strength} of the vanilla enchantment).
 */
public final class RiptideLaunch {
    private RiptideLaunch() {}

    /** Blocks per tick along the look direction for a Riptide level; 0 for a level below 1. */
    public static double strength(int level) {
        return level < 1 ? 0.0 : 0.75 * (1 + level);
    }

    /**
     * The launch velocity {x, y, z} in blocks per tick.
     *
     * @param yaw   Java yaw in degrees (0 faces +Z, 90 faces -X)
     * @param pitch Java pitch in degrees (negative looks up)
     * @param level the Riptide level of the trident
     */
    public static double[] velocity(float yaw, float pitch, int level) {
        double strength = strength(level);
        double yawRadians = Math.toRadians(yaw), pitchRadians = Math.toRadians(pitch);
        double x = -Math.sin(yawRadians) * Math.cos(pitchRadians);
        double y = -Math.sin(pitchRadians);
        double z = Math.cos(yawRadians) * Math.cos(pitchRadians);
        double length = Math.sqrt(x * x + y * y + z * z);
        if (length < 1.0E-7) return new double[]{0.0, 0.0, 0.0};
        double scale = strength / length;
        return new double[]{x * scale, y * scale, z * scale};
    }
}
