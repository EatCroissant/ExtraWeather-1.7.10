package com.garden.weather;

import com.garden.weather.api.wind.WindApi;
import com.garden.weather.config.ModConfig;
import com.garden.weather.network.WeatherNetwork;
import com.garden.weather.server.wind.ServerWind;
import com.garden.weather.server.wind.WindCommand;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;

@Mod(modid = ExtraWeather.MODID, name = "ExtraWeather",
        version = "0.0.4",
        dependencies = "required-after:modoptions;after:sereneseasons;after:dsurround",
        acceptedMinecraftVersions = "[1.7.10]")
public class ExtraWeather {
    /** Keep the legacy id so existing worlds and resource lookups remain compatible. */
    public static final String MODID = "particlerain";

    /** Injected by FML; the annotation requires a static field. */
    @SidedProxy(clientSide = "com.garden.weather.client.proxy.ClientProxy",
            serverSide = "com.garden.weather.CommonProxy")
    public static CommonProxy proxy;

    private ModConfig config;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        config = new ModConfig(event.getSuggestedConfigurationFile());
        config.load();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        WeatherNetwork network = new WeatherNetwork();
        // Server wind exists on the dedicated and the integrated server alike.
        ServerWind serverWind = new ServerWind(network);
        serverWind.register();
        WindApi.bindServer(serverWind);
        proxy.init(config, network);
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new WindCommand());
    }
}
