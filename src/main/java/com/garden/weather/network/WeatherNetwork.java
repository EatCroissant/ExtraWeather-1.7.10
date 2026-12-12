package com.garden.weather.network;

import com.garden.weather.ExtraWeather;
import com.garden.weather.wind.WindState;
import com.garden.weather.wind.WindStateReceiver;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.entity.player.EntityPlayerMP;

/** The mod's network channel. Created once on both sides during init. */
public final class WeatherNetwork {

    /** Message discriminators; never reuse or renumber a released one. */
    private static final int WIND_STATE = 0;

    private final SimpleNetworkWrapper channel = NetworkRegistry.INSTANCE.newSimpleChannel(ExtraWeather.MODID);
    private final WindStateHandler windHandler = new WindStateHandler();

    public WeatherNetwork() {
        channel.registerMessage(windHandler, WindStateMessage.class, WIND_STATE, Side.CLIENT);
    }

    /** Client: where synced wind states go. */
    public void setWindReceiver(WindStateReceiver receiver) {
        windHandler.setReceiver(receiver);
    }

    public void sendWind(EntityPlayerMP player, int dimension, WindState state) {
        channel.sendTo(new WindStateMessage(dimension, state), player);
    }

    public void sendWindToDimension(int dimension, WindState state) {
        channel.sendToDimension(new WindStateMessage(dimension, state), dimension);
    }
}
