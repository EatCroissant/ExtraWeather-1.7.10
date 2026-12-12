package com.garden.weather.client.weather.system;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;
import com.garden.weather.client.wind.WindField;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Global wind field that moves rain, snow and sand. */
@SideOnly(Side.CLIENT)
public final class WindSimulation implements WeatherSubsystem {

    private final WindField wind;

    public WindSimulation(WindField wind) {
        this.wind = wind;
    }

    @Override
    public String name() {
        return "wind";
    }

    @Override
    public void tick(TickContext ctx) {
        wind.tick(ctx.world());
    }

    @Override
    public void reset() {
        // Wind keeps evolving between worlds; nothing world-specific to drop.
    }
}
