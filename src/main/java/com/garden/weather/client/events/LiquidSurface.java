package com.garden.weather.client.events;

/**
 * Vanilla 1.7.10 liquid surface height, computed without the obfuscated
 * {@code BlockLiquid} helpers. Pure arithmetic, safe on any thread.
 */
public final class LiquidSurface {

    /** Metadata at or above this value marks falling liquid, which is a full block. */
    static final int FALLING_META = 8;
    /** Vanilla splits a liquid block into nine height steps. */
    static final double HEIGHT_STEPS = 9.0;
    /** Centre of a block relative to its integer coordinate. */
    public static final double BLOCK_CENTER = 0.5;

    private LiquidSurface() {
    }

    /** World Y of the liquid surface in the block at {@code y} with {@code meta}. */
    public static double surfaceY(int y, int meta) {
        int level = meta >= FALLING_META ? 0 : meta;
        return y + 1.0 - (level + 1) / HEIGHT_STEPS;
    }
}
