package com.garden.weather.particle;

import com.garden.weather.config.WeatherSettings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** How far from the camera particles live, derived from the configured radius. */
@SideOnly(Side.CLIENT)
public final class ParticleReach {

    /**
     * Sand is advected sideways; the normal radius would delete the leeward
     * half of a storm as soon as it crosses the camera. It lives in this
     * many radii, but never closer than {@link #MIN_SAND_TRANSPORT} blocks.
     */
    private static final double SAND_TRANSPORT_RADII = 4.0;
    private static final double MIN_SAND_TRANSPORT = 96.0;
    /** Distant desert haze layers live this far, deliberately outside the emitter. */
    private static final double DISTANT_HAZE_RADII = 8.0;
    private static final double MIN_DISTANT_HAZE = 160.0;
    /** Airborne sand veil, measured in 3D. */
    private static final double VEIL_RADII = 2.5;
    private static final double MIN_VEIL = 64.0;

    private final WeatherSettings settings;

    public ParticleReach(WeatherSettings settings) {
        this.settings = settings;
    }

    /** Radius of the rain, snow and fog emitter. */
    public double emitter() {
        return settings.particleRadius();
    }

    public double sandTransport() {
        return Math.max(MIN_SAND_TRANSPORT, settings.particleRadius() * SAND_TRANSPORT_RADII);
    }

    public double distantHaze() {
        return Math.max(MIN_DISTANT_HAZE, settings.particleRadius() * DISTANT_HAZE_RADII);
    }

    public double veil() {
        return Math.max(MIN_VEIL, settings.particleRadius() * VEIL_RADII);
    }

    /**
     * Distance at which emitters sample the world: the sand feeder corridor
     * starts up-wind within the sand transport range.
     */
    public int worldReadBlocks() {
        return (int) Math.ceil(sandTransport());
    }
}
