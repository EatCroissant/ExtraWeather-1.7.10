package com.garden.weather.client.world;

import com.garden.weather.client.world.climate.PrecipitationType;

import net.minecraft.world.biome.BiomeGenBase;

/**
 * Read-only weather view of the world around the camera. Lookups are array
 * reads: implementations never touch chunks, so callers may query freely.
 * Columns that are not known yet answer as "no weather".
 */
public interface WorldView {

    /** Returned by {@link #surface} for unknown columns. */
    int UNKNOWN_SURFACE = -1;

    boolean isKnown(int x, int z);

    PrecipitationType precipitation(int x, int z);

    /** Lowest Y where precipitation is not blocked, or {@link #UNKNOWN_SURFACE}. */
    int surface(int x, int z);

    /** Biome of the column, or {@code null} when unknown. */
    BiomeGenBase biome(int x, int z);

    /** Returned by {@link #surfaceColor} for unknown or empty columns. */
    int NO_COLOR = -1;

    /** Map color (0xRRGGBB) of the block under {@link #surface}, or {@link #NO_COLOR}. */
    int surfaceColor(int x, int z);

    /** The block under {@link #surface} is a liquid. */
    boolean isLiquidSurface(int x, int z);
}
