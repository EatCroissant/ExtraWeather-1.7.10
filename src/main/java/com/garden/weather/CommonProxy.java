package com.garden.weather;

import com.garden.weather.config.ModConfig;
import com.garden.weather.network.WeatherNetwork;

/** Dedicated server: the wind lives in common code, nothing client-side to set up. */
public class CommonProxy {
    public void init(ModConfig config, WeatherNetwork network) {}
}
