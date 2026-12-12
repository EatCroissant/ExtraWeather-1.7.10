package com.garden.weather.particle.fog;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.world.World;

/** Opacity factor of sand haze: thick in storms, thinner in bright daylight. */
@SideOnly(Side.CLIENT)
public final class HazeDensity {

    private static final float STORM = 1.0f;
    private static final float BRIGHT_DAY = 0.55f;
    private static final float DIM = 0.80f;
    /** Sun brightness above which the day counts as bright. */
    private static final float BRIGHT_SUN = 0.55f;
    private static final float CURRENT_FRAME = 1.0f;

    public static float of(World world) {
        if (world.isThundering()) return STORM;
        return world.getSunBrightness(CURRENT_FRAME) > BRIGHT_SUN ? BRIGHT_DAY : DIM;
    }

    private HazeDensity() {}
}
