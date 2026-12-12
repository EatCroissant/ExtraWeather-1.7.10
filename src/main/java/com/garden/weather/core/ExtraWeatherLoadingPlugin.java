package com.garden.weather.core;

import cpw.mods.fml.relauncher.IFMLLoadingPlugin;

import java.util.Map;

@IFMLLoadingPlugin.MCVersion("1.7.10")
@IFMLLoadingPlugin.TransformerExclusions({"com.garden.weather.core."})
public class ExtraWeatherLoadingPlugin implements IFMLLoadingPlugin {
    @Override
    public String[] getASMTransformerClass() {
        return new String[]{"com.garden.weather.core.transform.ExtraWeatherClassTransformer"};
    }

    @Override
    public String getModContainerClass() {
        // ExtraWeather is already registered by its normal @Mod class. A
        // second dummy container only creates a duplicate disabled entry in
        // Forge's native Mod List.
        return null;
    }

    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {
    }

    @Override
    public String getAccessTransformerClass() {
        return null;
    }
}
