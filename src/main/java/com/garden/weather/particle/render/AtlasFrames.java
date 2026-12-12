package com.garden.weather.particle.render;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Names and counts of the weather atlas frames: the atlas builder writes
 * them, {@link WeatherSprites} reads them. One place, so the two cannot
 * disagree on "rain7" or "snow15".
 */
@SideOnly(Side.CLIENT)
public final class AtlasFrames {

    public static final String DUST = "dust";
    public static final String FOG = "fog";
    public static final String GROUND_FOG = "ground_fog";
    /** Original streak texture; also the rain fallback. */
    public static final String STREAK = "streak";
    /** Dithered streak variants: STREAK + index. */
    public static final int STREAK_VARIANTS = 8;
    /** Full-width rain line; RAIN + index are its grainy variants. */
    public static final String RAIN = "rain";
    public static final int RAIN_VARIANTS = 8;
    public static final String SNOW = "snow";
    public static final int SNOW_FLAKES = 16;
    public static final String RIPPLE = "ripple";
    public static final int RIPPLE_FRAMES = 8;
    public static final String DROP = "drop";
    public static final int DROP_VARIANTS = 4;

    public static String numbered(String prefix, int index) {
        return prefix + index;
    }

    private AtlasFrames() {}
}
