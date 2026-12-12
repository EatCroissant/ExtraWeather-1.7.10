package com.garden.weather.particle;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Budget group of a particle; each kind has its own limit. */
@SideOnly(Side.CLIENT)
public enum ParticleKind {
    OTHER(false, false),
    RAIN(false, true),
    SNOW(false, true),
    SAND(true, false),
    FOG(true, false);

    private final boolean dense;
    private final boolean traced;

    ParticleKind(boolean dense, boolean traced) {
        this.dense = dense;
        this.traced = traced;
    }

    /** Large translucent sprites that pile up into a wall; thinned by the density culler. */
    public boolean isDense() {
        return dense;
    }

    /** Paths of this kind go to the trace database when it is enabled. */
    public boolean isTraced() {
        return traced;
    }
}
