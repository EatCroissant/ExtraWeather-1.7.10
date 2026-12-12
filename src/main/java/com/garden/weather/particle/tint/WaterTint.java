package com.garden.weather.particle.tint;

import com.garden.weather.client.world.WorldView;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.Particle;
import com.garden.weather.particle.render.Rgb;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.world.biome.BiomeGenBase;

/**
 * Colour of the "water" group (rain, wall streaks, ripples, splashes): the
 * biome water colour mixed towards the biome sky colour by {@code tintMix}.
 * 1.7.10 has no biome fog colour, so the sky stands in for it.
 */
@SideOnly(Side.CLIENT)
public final class WaterTint {

    /** Water base colour of 1.8+; in 1.7.10 the biome only supplies a multiplier. */
    private static final int WATER_BASE = 0x3F76E4;
    private static final int WHITE = 0xFFFFFF;
    /** Sky colour is taken at this temperature argument. */
    private static final float SKY_TEMPERATURE = 0.0f;
    /** Constant colour with biomeTint off (the StreakParticle default of 1.20). */
    private static final float UNTINTED_RED = 0.2f, UNTINTED_GREEN = 0.3f, UNTINTED_BLUE = 1.0f;
    private static final float PERCENT = 100.0f;

    private final WorldView view;
    private final WeatherSettings settings;

    public WaterTint(WorldView view, WeatherSettings settings) {
        this.view = view;
        this.settings = settings;
    }

    /** Colours the particle with the water tint of its column. */
    public void apply(Particle particle, double x, double z) {
        if (!settings.biomeTint()) {
            particle.setColor(UNTINTED_RED, UNTINTED_GREEN, UNTINTED_BLUE);
            return;
        }
        BiomeGenBase biome = view.biome((int) Math.floor(x), (int) Math.floor(z));
        int water = biome == null ? WHITE : biome.getWaterColorMultiplier();
        int sky = biome == null ? WHITE : biome.getSkyColorByTemp(SKY_TEMPERATURE);
        float mix = settings.tintMix() / PERCENT;
        particle.setColor(
                lerp(Rgb.red(WATER_BASE) * Rgb.red(water), Rgb.red(sky), mix),
                lerp(Rgb.green(WATER_BASE) * Rgb.green(water), Rgb.green(sky), mix),
                lerp(Rgb.blue(WATER_BASE) * Rgb.blue(water), Rgb.blue(sky), mix));
    }

    private static float lerp(float from, float to, float t) {
        return from + (to - from) * t;
    }
}
