package com.garden.weather.client.compat;

import cpw.mods.fml.common.Loader;
import java.lang.reflect.Field;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.player.EntityPlayer;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class SereneSeasonsCompat {
    private static final String MOD_ID = "sereneseasons";
    private static volatile WorldClient synchronizedWorld;
    private static volatile int synchronizedDimension = Integer.MIN_VALUE;

    public static boolean isWeatherReady(WorldClient world) {
        return !Loader.isModLoaded(MOD_ID)
                || world != null && synchronizedWorld == world
                        && synchronizedDimension == world.provider.dimensionId;
    }

    /** Called by the optional ASM hook after Serene Seasons handles its sync packet. */
    public static void onSeasonSync(Object message) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.thePlayer;
        WorldClient world = mc.theWorld;
        if (message == null || player == null || world == null) return;

        try {
            int dimension = intField(message, "dimension");
            int seasonTicks = intField(message, "seasonCycleTicks");
            if (dimension != player.dimension || dimension != world.provider.dimensionId) return;

            // The fork uses Map.replace(), which drops the first packet when
            // its per-dimension entry has not been created by a client tick yet.
            Class<?> handler = Class.forName("sereneseasons.handler.season.SeasonHandler");
            Field statesField = handler.getField("clientSeasonCycleTicks");
            Object states = statesField.get(null);
            if (states instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<Integer, Integer> seasonStates = (Map<Integer, Integer>) states;
                seasonStates.put(dimension, seasonTicks);
            }

            synchronizedWorld = world;
            synchronizedDimension = dimension;
            System.out.println("[ExtraWeather] Serene Seasons synchronized for dimension "
                    + dimension + " at season tick " + seasonTicks);
        } catch (ReflectiveOperationException error) {
            System.err.println("[ExtraWeather] Failed to read Serene Seasons sync packet: "
                    + error.getClass().getSimpleName());
        }
    }

    public static void reset() {
        synchronizedWorld = null;
        synchronizedDimension = Integer.MIN_VALUE;
    }

    private static int intField(Object instance, String name)
            throws ReflectiveOperationException {
        return instance.getClass().getField(name).getInt(instance);
    }

    private SereneSeasonsCompat() {}
}
