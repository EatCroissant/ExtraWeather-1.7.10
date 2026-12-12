package com.garden.weather.client.events;

import com.garden.weather.client.compat.SereneSeasonsCompat;
import com.garden.weather.config.WeatherSettings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Decides what the vanilla weather renderer may still do, for
 * {@link WeatherHooks}. In 1.7.10 vanilla rain rendering and its sound live
 * in one method: with {@code renderVanillaWeather} on, vanilla keeps both.
 * Before the server season arrives nothing is drawn, vanilla included.
 */
@SideOnly(Side.CLIENT)
public final class VanillaWeatherControl {

    private static final Logger LOG = LogManager.getLogger("ExtraWeather/Hooks");

    private final WeatherSettings settings;
    private final SereneSeasonsCompat seasons;
    private boolean loggedOnce;

    public VanillaWeatherControl(WeatherSettings settings, SereneSeasonsCompat seasons) {
        this.settings = settings;
        this.seasons = seasons;
    }

    boolean suppressRainRendering() {
        if (!loggedOnce) {
            loggedOnce = true;
            LOG.info("onRenderRain hook is live (renderVanillaWeather={})", settings.renderVanillaWeather());
        }
        if (!seasonReady()) return true;
        // Sounds are ticked by the RainSounds subsystem: this hook runs every
        // frame, which made the probe cost and the sound rate scale with FPS.
        return !settings.renderVanillaWeather();
    }

    boolean suppressRainImpacts() {
        return !seasonReady() || !settings.tickVanillaWeather();
    }

    void onSeasonSync(Object message) {
        seasons.onSeasonSync(message);
    }

    private boolean seasonReady() {
        return seasons.isWeatherReady(Minecraft.getMinecraft().theWorld);
    }
}
