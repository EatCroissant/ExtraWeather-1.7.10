package com.garden.weather.client.debug.profiling;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Decorator: measures {@link WeatherSubsystem#tick} as section "tick.&lt;name&gt;". */
@SideOnly(Side.CLIENT)
public final class ProfiledSubsystem implements WeatherSubsystem {

    private final WeatherSubsystem inner;
    private final TimingSection section;

    public ProfiledSubsystem(WeatherSubsystem inner, WeatherProfiler profiler) {
        this.inner = inner;
        this.section = profiler.section("tick." + inner.name());
    }

    @Override
    public String name() {
        return inner.name();
    }

    @Override
    public void tick(TickContext ctx) {
        section.begin();
        try {
            inner.tick(ctx);
        } finally {
            section.end();
        }
    }

    @Override
    public void reset() {
        inner.reset();
    }
}
