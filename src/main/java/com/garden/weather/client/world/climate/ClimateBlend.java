package com.garden.weather.client.world.climate;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.util.MathHelper;

import java.util.Random;

/**
 * Soft climate borders. Biomes change from one block to the next, so a spawn
 * that reads the climate of its own column draws a hard line between rain and
 * snow or sand. Reading it at a random point of a disc around the column
 * instead mixes both sides: the share of each climate falls off over
 * {@code 2 * RADIUS} blocks across the border, and nothing changes far from it.
 *
 * Call {@link #next()} once per sample, then read the shifted column with
 * {@link #x}/{@link #z}; the same offset can be reused for checks along the
 * sample's path so it keeps the climate it was given.
 */
@SideOnly(Side.CLIENT)
public final class ClimateBlend {

    /** Half the width of the mixed band at a border, blocks. */
    public static final double RADIUS = 10.0;
    private static final double FULL_TURN = Math.PI * 2.0;

    private final Random random;
    private double offsetX, offsetZ;

    public ClimateBlend(Random random) {
        this.random = random;
    }

    /** Picks a new offset, uniform in the disc. */
    public void next() {
        double distance = RADIUS * Math.sqrt(random.nextDouble());
        double angle = random.nextDouble() * FULL_TURN;
        offsetX = Math.cos(angle) * distance;
        offsetZ = Math.sin(angle) * distance;
    }

    public int x(double x) {
        return MathHelper.floor_double(x + offsetX);
    }

    public int z(double z) {
        return MathHelper.floor_double(z + offsetZ);
    }
}
