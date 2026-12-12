package com.garden.weather.particle.render;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Channels of a packed 0xRRGGBB colour as floats in [0, 1]. */
@SideOnly(Side.CLIENT)
public final class Rgb {

    private static final int RED_SHIFT = 16;
    private static final int GREEN_SHIFT = 8;
    private static final int BLUE_SHIFT = 0;
    private static final int CHANNEL_MASK = 0xFF;
    private static final float CHANNEL_MAX = 255.0f;

    public static float red(int rgb) {
        return channel(rgb, RED_SHIFT);
    }

    public static float green(int rgb) {
        return channel(rgb, GREEN_SHIFT);
    }

    public static float blue(int rgb) {
        return channel(rgb, BLUE_SHIFT);
    }

    private static float channel(int rgb, int shift) {
        return ((rgb >>> shift) & CHANNEL_MASK) / CHANNEL_MAX;
    }

    private Rgb() {}
}
