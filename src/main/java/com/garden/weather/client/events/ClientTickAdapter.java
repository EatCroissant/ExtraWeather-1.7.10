package com.garden.weather.client.events;

import com.garden.weather.client.weather.WeatherClient;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;

/** FML bus adapter: forwards client ticks and connections to {@link WeatherClient}. */
@SideOnly(Side.CLIENT)
public final class ClientTickAdapter {

    private final WeatherClient weather;

    public ClientTickAdapter(WeatherClient weather) {
        this.weather = weather;
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            weather.tick(Minecraft.getMinecraft());
        }
    }

    /** Fired on the Netty thread: only flags the reset, the tick performs it. */
    @SubscribeEvent
    public void onConnected(FMLNetworkEvent.ClientConnectedToServerEvent event) {
        weather.requestReset();
    }
}
