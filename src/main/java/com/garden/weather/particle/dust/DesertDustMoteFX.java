package com.garden.weather.particle.dust;

import com.garden.weather.particle.ParticleEnvironment;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Small desert dust mote with a fixed size that ignores stale Sand.moteSize values. */
@SideOnly(Side.CLIENT)
public final class DesertDustMoteFX extends DustMoteFX {

    /** Quads are +/- scale, so this is a 0.20-0.40 block mote. */
    private static final float SIZE_BASE = 0.10f;
    private static final float SIZE_SPREAD = 0.10f;

    public DesertDustMoteFX(ParticleEnvironment env, double x, double y, double z) {
        super(env, x, y, z);
        this.scale = SIZE_BASE + env.random().nextFloat() * SIZE_SPREAD;
    }

    @Override
    protected boolean fadesUnderRoof() {
        return true;
    }
}
