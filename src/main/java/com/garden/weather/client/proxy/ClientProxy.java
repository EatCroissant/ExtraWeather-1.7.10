package com.garden.weather.client.proxy;

import com.garden.weather.CommonProxy;
import com.garden.weather.api.wind.WindApi;
import com.garden.weather.client.render.GlassAppearanceSync;
import com.garden.weather.client.render.GlassFrostTextures;
import com.garden.weather.client.weather.WeatherModule;
import com.garden.weather.client.wind.ClientWindSync;
import com.garden.weather.config.ModConfig;
import com.garden.weather.config.ModOptionsBinding;
import com.garden.weather.network.WeatherNetwork;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraftforge.common.MinecraftForge;

@SideOnly(Side.CLIENT)
public class ClientProxy extends CommonProxy {
    @Override
    public void init(ModConfig config, WeatherNetwork network) {
        ClientWindSync serverWind = new ClientWindSync();
        network.setWindReceiver(serverWind);
        // FMLNetworkEvent lives on the FML bus in 1.7.10.
        FMLCommonHandler.instance().bus().register(serverWind);
        WindApi.bindClient(serverWind);

        GlassAppearanceSync glass = new GlassAppearanceSync(config.settings());
        MinecraftForge.EVENT_BUS.register(new GlassFrostTextures());
        glass.run();
        new ModOptionsBinding(config, glass).register();
        new WeatherModule(config.settings(), serverWind).install();
    }
}
