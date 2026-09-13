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
import com.garden.modoptions.BooleanOption;
import com.garden.modoptions.IntegerOption;
import com.garden.modoptions.DoubleOption;
import com.garden.modoptions.OptionRegistry;
import com.garden.modoptions.OptionScope;
import com.garden.modoptions.ModOptionsStyle;

import com.garden.weather.CommonProxy;
import com.garden.weather.ModConfig;
import cpw.mods.fml.common.FMLCommonHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.Minecraft;

public class ClientProxy extends CommonProxy {
    @Override
    public void init() {
        // WindMapItem is optional and its legacy Item API is incompatible with
        // the runtime mappings used by some 1.7.10 launchers.
        ParticleTraceDatabase.open(new java.io.File(Minecraft.getMinecraft().mcDataDir, "particlerain"));
        DynamicAtlas.init();
        registerOptions();
        // TickEvent/FMLNetworkEvent в 1.7.10 живут на FML-шине, не на MinecraftForge.EVENT_BUS
        ClientEvents clientEvents = new ClientEvents();
        FMLCommonHandler.instance().bus().register(clientEvents);
        MinecraftForge.EVENT_BUS.register(clientEvents);
        MinecraftForge.EVENT_BUS.register(new WeatherTextures());
        MinecraftForge.EVENT_BUS.register(new ParticleManager());
        new ParticleRainCommand().register();
    }

    private void registerOptions() {
        final BooleanOption[] grain = new BooleanOption[1];
        grain[0] = new BooleanOption("rain.grainTransparency",
                "modoptions.rain.grainTransparency", ModConfig.Rain.grainTransparency,
                OptionScope.CLIENT, new Runnable() {
                    @Override
                    public void run() {
                        ModConfig.Rain.grainTransparency = grain[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", grain[0]);

        final IntegerOption[] rainDensity = new IntegerOption[1];
        rainDensity[0] = new IntegerOption("rain.density", "modoptions.rain.density",
                ModConfig.Rain.density, 0, 100, 5, OptionScope.CLIENT,
                new Runnable() {
                    @Override
                    public void run() {
                        ModConfig.Rain.density = rainDensity[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", rainDensity[0]);

        final IntegerOption[] rainOpacity = new IntegerOption[1];
        rainOpacity[0] = new IntegerOption("rain.opacity", "modoptions.rain.opacity",
                ModConfig.Rain.opacity, 0, 100, 5, OptionScope.CLIENT,
                new Runnable() {
                    @Override
                    public void run() {
                        ModConfig.Rain.opacity = rainOpacity[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", rainOpacity[0]);

        final IntegerOption[] fogDensity = new IntegerOption[1];
        fogDensity[0] = new IntegerOption("groundfog.density", "modoptions.groundfog.density",
                ModConfig.GroundFog.density, 0, 200, 5, OptionScope.CLIENT,
                new Runnable() {
                    @Override
                    public void run() {
                        ModConfig.GroundFog.density = fogDensity[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", fogDensity[0]);

        final IntegerOption[] airFogDensity = new IntegerOption[1];
        airFogDensity[0] = new IntegerOption("fog.density", "modoptions.fog.density",
                ModConfig.Fog.density, 0, 100, 5, OptionScope.CLIENT,
                new Runnable() {
                    @Override
                    public void run() {
                        ModConfig.Fog.density = airFogDensity[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", airFogDensity[0]);

        final DoubleOption[] fogSize = new DoubleOption[1];
        fogSize[0] = new DoubleOption("groundfog.size", "modoptions.groundfog.size",
                ModConfig.GroundFog.size, 1.0, 16.0, 0.5, OptionScope.CLIENT,
                new Runnable() {
                    @Override
                    public void run() {
                        ModConfig.GroundFog.size = fogSize[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", fogSize[0]);

        final IntegerOption[] radius = new IntegerOption[1];
        radius[0] = new IntegerOption("general.particleRadius",
                "modoptions.general.particleRadius", ModConfig.particleRadius,
                8, 128, 2, OptionScope.CLIENT, new Runnable() {
                    @Override public void run() {
                        ModConfig.particleRadius = radius[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", radius[0]);

        final IntegerOption[] maxParticles = new IntegerOption[1];
        maxParticles[0] = new IntegerOption("general.maxParticleAmount",
                "modoptions.general.maxParticleAmount", ModConfig.maxParticleAmount,
                100, 5000, 100, OptionScope.CLIENT, new Runnable() {
                    @Override public void run() {
                        ModConfig.maxParticleAmount = maxParticles[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", maxParticles[0]);

        final BooleanOption[] biomeTint = new BooleanOption[1];
        biomeTint[0] = new BooleanOption("general.biomeTint",
                "modoptions.general.biomeTint", ModConfig.biomeTint,
                OptionScope.CLIENT, new Runnable() {
                    @Override public void run() {
                        ModConfig.biomeTint = biomeTint[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", biomeTint[0]);

        final IntegerOption[] tintMix = new IntegerOption[1];
        tintMix[0] = new IntegerOption("general.tintMix",
                "modoptions.general.tintMix", ModConfig.tintMix,
                0, 100, 5, OptionScope.CLIENT, new Runnable() {
                    @Override public void run() {
                        ModConfig.tintMix = tintMix[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", tintMix[0]);

        final DoubleOption[] rainGravity = new DoubleOption[1];
        rainGravity[0] = new DoubleOption("rain.gravity",
                "modoptions.rain.gravity", ModConfig.Rain.gravity,
                0.1, 3.0, 0.1, OptionScope.CLIENT, new Runnable() {
                    @Override public void run() {
                        ModConfig.Rain.gravity = rainGravity[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", rainGravity[0]);

        final IntegerOption[] splashDensity = new IntegerOption[1];
        splashDensity[0] = new IntegerOption("rain.splashDensity",
                "modoptions.rain.splashDensity", ModConfig.Rain.splashDensity,
                0, 10, 1, OptionScope.CLIENT, new Runnable() {
                    @Override public void run() {
                        ModConfig.Rain.splashDensity = splashDensity[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", splashDensity[0]);

        final DoubleOption[] rainSize = new DoubleOption[1];
        rainSize[0] = new DoubleOption("rain.size", "modoptions.rain.size",
                ModConfig.Rain.size, 0.5, 4.0, 0.1, OptionScope.CLIENT,
                new Runnable() {
                    @Override public void run() {
                        ModConfig.Rain.size = rainSize[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", rainSize[0]);

        final IntegerOption[] snowDensity = new IntegerOption[1];
        snowDensity[0] = new IntegerOption("snow.density",
                "modoptions.snow.density", ModConfig.Snow.density,
                0, 100, 5, OptionScope.CLIENT, new Runnable() {
                    @Override public void run() {
                        ModConfig.Snow.density = snowDensity[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", snowDensity[0]);

        final IntegerOption[] snowOpacity = new IntegerOption[1];
        snowOpacity[0] = new IntegerOption("snow.opacity",
                "modoptions.snow.opacity", ModConfig.Snow.opacity,
                0, 100, 5, OptionScope.CLIENT, new Runnable() {
                    @Override public void run() {
                        ModConfig.Snow.opacity = snowOpacity[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", snowOpacity[0]);

        final DoubleOption[] snowSize = new DoubleOption[1];
        snowSize[0] = new DoubleOption("snow.size", "modoptions.snow.size",
                ModConfig.Snow.size, 0.1, 2.0, 0.1, OptionScope.CLIENT,
                new Runnable() {
                    @Override public void run() {
                        ModConfig.Snow.size = snowSize[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", snowSize[0]);

        final IntegerOption[] sandDensity = new IntegerOption[1];
        sandDensity[0] = new IntegerOption("sand.density",
                "modoptions.sand.density", ModConfig.Sand.density,
                0, 100, 5, OptionScope.CLIENT, new Runnable() {
                    @Override public void run() {
                        ModConfig.Sand.density = sandDensity[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", sandDensity[0]);

        final DoubleOption[] sandWind = new DoubleOption[1];
        sandWind[0] = new DoubleOption("sand.windMultiplier",
                "modoptions.sand.windMultiplier", ModConfig.Sand.windMultiplier,
                0.0, 3.0, 0.1, OptionScope.CLIENT, new Runnable() {
                    @Override public void run() {
                        ModConfig.Sand.windMultiplier = sandWind[0].get();
                        ModConfig.save();
                    }
                });
        OptionRegistry.register("particlerain", sandWind[0]);

        final BooleanOption[] compact = new BooleanOption[1];
        compact[0] = new BooleanOption("general.compactOptions",
                "modoptions.general.compactOptions", ModConfig.compactOptions,
                OptionScope.CLIENT, new Runnable() {
                    @Override public void run() {
                        ModConfig.compactOptions = compact[0].get();
                        ModOptionsStyle.compactLayout = compact[0].get();
                        ModConfig.save();
                    }
                });
        ModOptionsStyle.compactLayout = compact[0].get();
        // Keep the library layout setting with the mod's complete option set.
        // A separate "modoptions" entry made the navigation look as if the
        // weather settings disappeared when that entry was selected.
        OptionRegistry.register("particlerain", compact[0]);
    }
}
