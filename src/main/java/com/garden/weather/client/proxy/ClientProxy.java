package com.garden.weather.client.proxy;

import com.garden.weather.client.camera.*;
import com.garden.weather.client.command.*;
import com.garden.weather.client.debug.*;
import com.garden.weather.client.effects.*;
import com.garden.weather.client.events.*;
import com.garden.weather.client.gui.*;
import com.garden.weather.client.proxy.*;
import com.garden.weather.client.render.*;
import com.garden.weather.client.wind.*;

import com.garden.weather.CommonProxy;
import cpw.mods.fml.common.FMLCommonHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.Minecraft;
import cpw.mods.fml.common.registry.GameRegistry;

public class ClientProxy extends CommonProxy {
    @Override
    public void init() {
        GameRegistry.registerItem(new WindMapItem(), "wind_map");
        ParticleTraceDatabase.open(new java.io.File(Minecraft.getMinecraft().mcDataDir, "particlerain"));
        DynamicAtlas.init();
        // TickEvent/FMLNetworkEvent в 1.7.10 живут на FML-шине, не на MinecraftForge.EVENT_BUS
        ClientEvents clientEvents = new ClientEvents();
        FMLCommonHandler.instance().bus().register(clientEvents);
        MinecraftForge.EVENT_BUS.register(clientEvents);
        MinecraftForge.EVENT_BUS.register(new WeatherTextures());
        MinecraftForge.EVENT_BUS.register(new ParticleManager());
        new ParticleRainCommand().register();
    }
}
