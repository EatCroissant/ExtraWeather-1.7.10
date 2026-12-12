package com.garden.weather.client.weather.spawn;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.world.climate.PrecipitationType;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.ParticleKind;
import com.garden.weather.particle.ParticleSink;
import com.garden.weather.particle.snow.SnowFX;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Snowflakes and mist among them. */
@SideOnly(Side.CLIENT)
final class SnowEmitter implements ColumnEmitter {

    /** Flakes hang in the air ~15x longer than drops, so they spawn this much rarer per percent. */
    private static final double RATE = 0.3;
    private static final double EXTRA_FLAKE_HEIGHT = 4.0;

    private final ParticleEnvironment env;
    private final WeatherSettings settings;
    private final ParticleSink sink;
    private final SpawnRandom random;
    private final CloudMist mist;

    SnowEmitter(ParticleEnvironment env, SpawnRandom random, CloudMist mist) {
        this.env = env;
        this.settings = env.settings();
        this.sink = env.sink();
        this.random = random;
        this.mist = mist;
    }

    @Override
    public PrecipitationType type() {
        return PrecipitationType.SNOW;
    }

    @Override
    public boolean isActive(TickContext ctx) {
        return true;
    }

    @Override
    public boolean startsAboveSurface() {
        return true;
    }

    @Override
    public double fallSpeed() {
        return SnowFX.fallSpeed(settings);
    }

    @Override
    public float windStrength(boolean storm) {
        return (float) (settings.snow().gravity() * (storm ? settings.snow().stormWindStrength() : settings.snow().windStrength()));
    }

    @Override
    public void emit(SpawnColumn column) {
        mist.emit(column);
        if (!settings.doSnowParticles()) return;
        int flakes = random.rolls(SpawnRandom.share(settings.snow().density()) * RATE * column.humidity);
        for (int i = 0; i < flakes && sink.canSpawn(ParticleKind.SNOW); i++) {
            double lift = i > 0 ? random.nextDouble() * EXTRA_FLAKE_HEIGHT : 0.0;
            sink.add(new SnowFX(env, column.x, column.y + lift, column.z));
        }
    }
}
