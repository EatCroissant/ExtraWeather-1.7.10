package com.garden.weather.client.weather.system;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WeatherSubsystem;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.system.ParticleSystem;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Start of the particle part of a tick: the previous step is finished, its
 * vanilla effects are released, the environment is bound to this tick's
 * world. Emitters run after this; {@link ParticleStepLaunch} closes the tick.
 */
@SideOnly(Side.CLIENT)
public final class ParticleSimulation implements WeatherSubsystem {

    private final ParticleSystem particles;
    private final ParticleEnvironment env;

    public ParticleSimulation(ParticleSystem particles, ParticleEnvironment env) {
        this.particles = particles;
        this.env = env;
    }

    @Override
    public String name() {
        return "particles";
    }

    @Override
    public void tick(TickContext ctx) {
        particles.awaitStep();
        env.vanillaEffects().flush(ctx.world());
        env.bind(ctx.world(), ctx.tick());
    }

    @Override
    public void reset() {
        particles.clear();
        env.vanillaEffects().flush(null);
    }
}
