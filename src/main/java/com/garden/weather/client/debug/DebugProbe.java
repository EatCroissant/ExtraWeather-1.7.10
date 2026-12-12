package com.garden.weather.client.debug;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.system.ParticleSystem;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** With {@code debugLogging}: particle counts and paths every 5 seconds. */
@SideOnly(Side.CLIENT)
public final class DebugProbe implements WeatherSubsystem {

    private static final Logger LOG = LogManager.getLogger("ExtraWeather/Probe");
    private static final int INTERVAL_TICKS = 100;
    private static final int PATH_SAMPLE = 8;

    private final ParticleSystem particles;
    private final WeatherSettings settings;
    private int timer;

    public DebugProbe(ParticleSystem particles, WeatherSettings settings) {
        this.particles = particles;
        this.settings = settings;
    }

    @Override
    public String name() {
        return "debugProbe";
    }

    @Override
    public void tick(TickContext ctx) {
        if (!settings.debugLogging() || ++timer < INTERVAL_TICKS) return;
        timer = 0;
        LOG.info("alive={} raining={}", particles.size(), ctx.world().isRaining());
        LOG.info("particle-groups {}", particles.summary());
        LOG.info("particle-paths{}", particles.pathSample(PATH_SAMPLE));
    }

    @Override
    public void reset() {
        timer = 0;
    }
}
