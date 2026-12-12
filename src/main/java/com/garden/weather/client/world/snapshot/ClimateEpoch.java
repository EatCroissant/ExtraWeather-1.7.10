package com.garden.weather.client.world.snapshot;

import com.garden.weather.client.compat.SereneSeasonsCompat;

import net.minecraft.world.World;

/**
 * Version of the climate. Without seasons it never changes; with Serene
 * Seasons temperatures drift, so the dynamic layer is refreshed every
 * {@link #SEASON_REFRESH_TICKS} world ticks.
 */
final class ClimateEpoch {

    private static final long STATIC_EPOCH = 0L;
    private static final long SEASON_REFRESH_TICKS = 200L;

    private final SereneSeasonsCompat seasons;

    ClimateEpoch(SereneSeasonsCompat seasons) {
        this.seasons = seasons;
    }

    long current(World world) {
        if (!seasons.isLoaded()) return STATIC_EPOCH;
        return 1L + world.getTotalWorldTime() / SEASON_REFRESH_TICKS;
    }
}
