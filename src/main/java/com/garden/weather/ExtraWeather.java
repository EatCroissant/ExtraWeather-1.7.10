package com.garden.weather;

import com.garden.weather.client.proxy.ClientProxy;
import com.garden.weather.client.render.DynamicAtlas;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

@Mod(modid = ExtraWeather.MODID, name = "ExtraWeather",
        version = "0.0.4",
        dependencies = "required-after:modoptions;after:sereneseasons",
        acceptedMinecraftVersions = "[1.7.10]")
public class ExtraWeather {
    /** Keep the legacy id so existing worlds and resource lookups remain compatible. */
    public static final String MODID = "particlerain";

    public static int particleCount;
    public static int rainCount;
    public static int snowCount;
    public static int sandCount;
    public static int fogCount;

    public static boolean canSpawnRain() { return rainCount < ModConfig.maxParticleAmount; }
    public static boolean canSpawnSnow() { return snowCount < ModConfig.maxParticleAmount; }
    public static boolean canSpawnSand() { return sandCount < ModConfig.maxParticleAmount; }
    public static boolean canSpawnFog() { return fogCount < ModConfig.maxParticleAmount; }

    @SidedProxy(clientSide = "com.garden.weather.client.proxy.ClientProxy",
            serverSide = "com.garden.weather.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        ModConfig.load(event.getSuggestedConfigurationFile());
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        proxy.init();
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
    }
}
