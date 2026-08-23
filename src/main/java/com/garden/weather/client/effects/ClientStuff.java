package com.garden.weather.client.effects;

import com.garden.weather.client.camera.*;
import com.garden.weather.client.command.*;
import com.garden.weather.client.debug.*;
import com.garden.weather.client.effects.*;
import com.garden.weather.client.events.*;
import com.garden.weather.client.gui.*;
import com.garden.weather.client.proxy.*;
import com.garden.weather.client.render.*;
import com.garden.weather.client.wind.*;

import com.garden.weather.ModConfig;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class ClientStuff {
    /** Лерп между цветом воды биома и цветом неба биома (аналог 1.20 applyWaterTint;
     *  собственного цвета тумана у биома в 1.7.10 нет). */
    public static void applyWaterTint(net.minecraft.client.particle.EntityFX fx, World world, double x, double z) {
        float[] tint = rainTint(world, x, z);
        if (fx instanceof com.garden.weather.particle.WeatherParticle) {
            ((com.garden.weather.particle.WeatherParticle) fx).setRGB(tint[0], tint[1], tint[2]);
        }
    }

    public static int getWaterTintARGB(World world, double x, double z) {
        float[] tint = rainTint(world, x, z);
        int r = (int) (tint[0] * 255);
        int g = (int) (tint[1] * 255);
        int b = (int) (tint[2] * 255);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Цвет «водяной» группы (дождь, потёк, рябь, всплеск): цвет воды биома с лерпом
     *  к небу; при выключенном biomeTint — константный фолбэк StreakParticle 1.20. */
    private static float[] rainTint(World world, double x, double z) {
        if (!ModConfig.biomeTint) return new float[] {0.2f, 0.3f, 1.0f};
        return waterTint(world, x, z);
    }

    /** База цвета воды как в 1.8+ (0x3F76E4): в 1.7.10 биом даёт только множитель,
     *  у большинства биомов белый — без базы капли получаются белыми. */
    private static final int WATER_BASE = 0x3F76E4;

    private static float[] waterTint(World world, double x, double z) {
        BiomeGenBase biome = world.getBiomeGenForCoords((int) x, (int) z);
        int water = biome.getWaterColorMultiplier();
        int sky = biome.getSkyColorByTemp(0.0f);
        float mix = ModConfig.tintMix / 100.0f;
        float[] out = new float[3];
        out[0] = lerp(channel(WATER_BASE, 16, water), channel(sky, 16, 0xFFFFFF), mix);
        out[1] = lerp(channel(WATER_BASE, 8, water), channel(sky, 8, 0xFFFFFF), mix);
        out[2] = lerp(channel(WATER_BASE, 0, water), channel(sky, 0, 0xFFFFFF), mix);
        return out;
    }

    /** Компонента цвета с применением множителя биома. */
    private static float channel(int rgb, int shift, int multiplier) {
        float base = ((rgb >>> shift) & 0xFF) / 255.0f;
        float mul = ((multiplier >>> shift) & 0xFF) / 255.0f;
        return base * mul;
    }

    private static float lerp(float a, float b, float mix) {
        return a + (b - a) * mix;
    }

    /** Ветер ослабевает ближе к земле: clamp((y-64)/40, 0.01, 1). */
    public static float yLevelWindAdjustment(double y) {
        return MathHelper.clamp_float((float) ((y - 64.0) / 40.0), 0.01f, 1.0f);
    }

    private ClientStuff() {}
}
