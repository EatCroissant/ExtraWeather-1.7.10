package com.garden.weather.client.compat;

import com.garden.weather.config.WeatherSettings;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.player.EntityPlayer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.lang.reflect.Field;
import java.util.Map;

/**
 * Serene Seasons on the client: whether the server season has arrived for the
 * current world. Until it has, the client would show the default season, so
 * weather waits.
 *
 * Sync packets arrive through {@code WeatherHooks.onSeasonSync} (ASM) on the
 * network thread; the state is volatile for the main thread.
 */
@SideOnly(Side.CLIENT)
public final class SereneSeasonsCompat {
    private static final Logger LOG = LogManager.getLogger("ExtraWeather/Seasons");
    private static final String MOD_ID = "sereneseasons";
    private static final String SEASON_HANDLER = "sereneseasons.handler.season.SeasonHandler";
    private static final String CLIENT_TICKS_FIELD = "clientSeasonCycleTicks";
    private static final String MESSAGE_DIMENSION = "dimension";
    private static final String MESSAGE_TICKS = "seasonCycleTicks";
    private static final int NO_DIMENSION = Integer.MIN_VALUE;

    private final boolean loaded;
    private final WeatherSettings settings;
    private volatile WorldClient synchronizedWorld;
    private volatile int synchronizedDimension = NO_DIMENSION;

    public SereneSeasonsCompat(WeatherSettings settings) {
        this.loaded = Loader.isModLoaded(MOD_ID);
        this.settings = settings;
    }

    public boolean isLoaded() {
        return loaded;
    }

    public String seasonName(WorldClient world) {
        return loaded && isWeatherReady(world) ? SeasonApi.name(world) : "";
    }

    // Load the optional API only when the mod is present.
    private static final class SeasonApi {
        static String name(WorldClient world) {
            sereneseasons.api.season.ISeasonState state =
                    sereneseasons.api.season.SeasonHelper.getSeasonState(world);
            return state == null ? "" : state.getSeason().name();
        }
    }

    public boolean isWeatherReady(WorldClient world) {
        return !loaded
                || world != null && synchronizedWorld == world
                        && synchronizedDimension == world.provider.dimensionId;
    }

    /** After Serene Seasons handled its sync packet. */
    public void onSeasonSync(Object message) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.thePlayer;
        WorldClient world = mc.theWorld;
        if (message == null || player == null || world == null) return;

        try {
            int dimension = intField(message, MESSAGE_DIMENSION);
            int seasonTicks = intField(message, MESSAGE_TICKS);
            if (dimension != player.dimension || dimension != world.provider.dimensionId) return;

            // The fork uses Map.replace(), which drops the first packet when
            // its per-dimension entry has not been created by a client tick yet.
            Class<?> handler = Class.forName(SEASON_HANDLER);
            Field statesField = handler.getField(CLIENT_TICKS_FIELD);
            Object states = statesField.get(null);
            if (states instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<Integer, Integer> seasonStates = (Map<Integer, Integer>) states;
                seasonStates.put(dimension, seasonTicks);
            }

            boolean first = synchronizedWorld != world || synchronizedDimension != dimension;
            synchronizedWorld = world;
            synchronizedDimension = dimension;
            if (first || settings.debugLogging()) {
                LOG.info("Serene Seasons synchronized for dimension {} at season tick {}", dimension, seasonTicks);
            }
        } catch (ReflectiveOperationException error) {
            LOG.warn("Failed to read Serene Seasons sync packet: {}", error.getClass().getSimpleName());
        }
    }

    private static int intField(Object instance, String name) throws ReflectiveOperationException {
        return instance.getClass().getField(name).getInt(instance);
    }
}
