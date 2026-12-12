package com.garden.weather.client.events;

import com.garden.weather.client.render.stage.WorldRenderStages;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Entry points called by ASM-patched vanilla and Serene Seasons code
 * (see {@code ExtraWeatherClassTransformer}). Bytecode can only call
 * static methods, so this class is the one static seam: it holds the
 * installed {@link VanillaWeatherControl} and forwards to it. Method names
 * and descriptors must not change without the transformer.
 *
 * Until {@link #install} runs the hooks leave vanilla behaviour untouched.
 */
@SideOnly(Side.CLIENT)
public final class WeatherHooks {

    private static volatile VanillaWeatherControl control;
    private static volatile WorldRenderStages stages;

    /** Called once by the composition root. */
    public static void install(VanillaWeatherControl installed, WorldRenderStages renderStages) {
        control = installed;
        stages = renderStages;
    }

    /** In EntityRenderer.renderWorld, right before the translucent terrain pass. */
    public static void onBeforeTranslucent(float partialTicks) {
        WorldRenderStages current = stages;
        if (current != null) current.fireBeforeTranslucent(partialTicks);
    }

    /** Start of EntityRenderer.renderRainSnow; true skips vanilla rain rendering and sounds. */
    public static boolean onRenderRain() {
        VanillaWeatherControl current = control;
        return current != null && current.suppressRainRendering();
    }

    /** Start of EntityRenderer.addRainParticles; true skips the vanilla impact particles. */
    public static boolean onAddRainParticles() {
        VanillaWeatherControl current = control;
        return current != null && current.suppressRainImpacts();
    }

    /** After Serene Seasons handled its season sync packet. */
    public static void onSeasonSync(Object message) {
        VanillaWeatherControl current = control;
        if (current != null) current.onSeasonSync(message);
    }

    private WeatherHooks() {}
}
