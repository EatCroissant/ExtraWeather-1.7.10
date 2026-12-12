package com.garden.weather.client.wind;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import java.util.Locale;

/** How {@link WindField} produces the wind: the natural field or a debug experiment. */
@SideOnly(Side.CLIENT)
public enum WindMode {
    /** Drifting base direction plus slowly turning cells. */
    NATURAL,
    /** One fixed direction everywhere. */
    DIRECT,
    /** Circles around the camera. */
    VORTEX,
    /** Alternating bands along one direction. */
    PRESSURE;

    public String label() {
        return name().toLowerCase(Locale.ROOT);
    }
}
