package com.garden.weather.client.render;

import com.garden.weather.config.WeatherSettings;
import com.garden.weather.core.hooks.GlassAppearance;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;

/**
 * Publishes the [glass] settings to the chunk builders and rebuilds the
 * loaded chunk meshes when the look changed. Main thread.
 */
@SideOnly(Side.CLIENT)
public final class GlassAppearanceSync implements Runnable {

    private final WeatherSettings.Glass glass;

    public GlassAppearanceSync(WeatherSettings settings) {
        this.glass = settings.glass();
    }

    @Override
    public void run() {
        boolean changed = GlassAppearance.publish(glass.opacity(), glass.ornament());
        Minecraft mc = Minecraft.getMinecraft();
        if (changed && mc.theWorld != null && mc.renderGlobal != null) {
            mc.renderGlobal.loadRenderers();
        }
    }
}
