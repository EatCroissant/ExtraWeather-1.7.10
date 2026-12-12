package com.garden.weather.client.weather.system;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;
import com.garden.weather.particle.system.ParticleSystem;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Last subsystem of the tick: starts the particle step, which runs while
 * the main thread renders the world. Everything the step reads (snapshot,
 * wind, camera) was updated earlier in this tick and stays still until
 * {@link ParticleTickBarrier} or the renderer awaits the step.
 */
@SideOnly(Side.CLIENT)
public final class ParticleStepLaunch implements WeatherSubsystem {

    private final ParticleSystem particles;

    public ParticleStepLaunch(ParticleSystem particles) {
        this.particles = particles;
    }

    @Override
    public String name() {
        return "particleLaunch";
    }

    @Override
    public void tick(TickContext ctx) {
        particles.launchStep();
    }

    @Override
    public void reset() {
        particles.awaitStep();
    }
}
