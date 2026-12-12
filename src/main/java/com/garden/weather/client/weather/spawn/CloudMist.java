package com.garden.weather.client.weather.spawn;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.ParticleKind;
import com.garden.weather.particle.fog.FogFX;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Fog puffs among falling rain and snow; muted while the desert storm owns the view. */
@SideOnly(Side.CLIENT)
final class CloudMist {

    private final ParticleEnvironment env;
    private final WeatherSettings settings;
    private final SpawnRandom random;
    private boolean active;

    CloudMist(ParticleEnvironment env, SpawnRandom random) {
        this.env = env;
        this.settings = env.settings();
        this.random = random;
    }

    void beginTick(TickContext ctx) {
        active = settings.doFogParticles() && !ctx.desertActive();
    }

    void emit(SpawnColumn column) {
        if (active && env.sink().canSpawn(ParticleKind.FOG) && random.percent(settings.fog().density())) {
            env.sink().add(new FogFX(env, column.x, column.y, column.z));
        }
    }
}
