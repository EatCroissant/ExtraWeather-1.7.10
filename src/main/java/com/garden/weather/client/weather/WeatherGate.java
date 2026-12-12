package com.garden.weather.client.weather;

import com.garden.weather.client.compat.SereneSeasonsCompat;
import com.garden.weather.client.world.WorldReadiness;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;

/**
 * Whether weather may run this tick: the world has finished loading
 * ({@link WorldReadiness}) and, with Serene Seasons, the server season has
 * arrived — before that the client would show the default season.
 */
@SideOnly(Side.CLIENT)
public final class WeatherGate {

    private final WorldReadiness readiness;
    private final SereneSeasonsCompat seasons;

    public WeatherGate(WorldReadiness readiness, SereneSeasonsCompat seasons) {
        this.readiness = readiness;
        this.seasons = seasons;
    }

    public boolean update(Minecraft mc) {
        return readiness.tick(mc) && seasons.isWeatherReady(mc.theWorld);
    }

    public void reset() {
        // Season sync is keyed by the WorldClient instance, a new connection
        // creates a new one: resetting it here could drop a sync that
        // already arrived for the new world.
        readiness.reset();
    }
}
