package com.garden.weather.particle.render;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Where named frames come from; the weather atlas in the game, a fake in tests. */
@SideOnly(Side.CLIENT)
public interface SpriteSource {

    /** uv {@code [minU, minV, maxU, maxV]} of a frame, null when unknown. */
    float[] frame(String name);
}
