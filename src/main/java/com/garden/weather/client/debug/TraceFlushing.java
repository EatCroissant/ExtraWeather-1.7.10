package com.garden.weather.client.debug;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Hands buffered particle traces to the background writer once a second. */
@SideOnly(Side.CLIENT)
public final class TraceFlushing implements WeatherSubsystem {

    private static final int INTERVAL_TICKS = 20;

    private final ParticleTraceDatabase traces;
    private int timer;

    public TraceFlushing(ParticleTraceDatabase traces) {
        this.traces = traces;
    }

    @Override
    public String name() {
        return "traceFlush";
    }

    @Override
    public void tick(TickContext ctx) {
        if (++timer < INTERVAL_TICKS) return;
        timer = 0;
        traces.flush();
    }

    @Override
    public void reset() {
        timer = 0;
        traces.flush();
    }
}
