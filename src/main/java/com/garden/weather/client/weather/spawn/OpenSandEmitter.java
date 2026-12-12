package com.garden.weather.client.weather.spawn;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.world.climate.PrecipitationType;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.ParticleKind;
import com.garden.weather.particle.ParticleSink;
import com.garden.weather.particle.atmospheric.ShrubFX;
import com.garden.weather.particle.dust.DustMoteFX;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Sand columns seen from outside a desert: sparse motes and tumbleweeds.
 * Inside a desert the {@link SandEmitter} storm owns sand, so this one is off.
 */
@SideOnly(Side.CLIENT)
final class OpenSandEmitter implements ColumnEmitter {

    private static final double MIN_FALL_SPEED = 0.01;

    private final ParticleEnvironment env;
    private final WeatherSettings settings;
    private final ParticleSink sink;
    private final SpawnRandom random;

    OpenSandEmitter(ParticleEnvironment env, SpawnRandom random) {
        this.env = env;
        this.settings = env.settings();
        this.sink = env.sink();
        this.random = random;
    }

    @Override
    public PrecipitationType type() {
        return PrecipitationType.SAND;
    }

    @Override
    public boolean isActive(TickContext ctx) {
        return !ctx.desertActive();
    }

    @Override
    public boolean startsAboveSurface() {
        return false;
    }

    /** Motes drift with the rain wind model, as the shared spawner always did. */
    @Override
    public double fallSpeed() {
        return Math.max(MIN_FALL_SPEED, settings.rain().gravity());
    }

    @Override
    public float windStrength(boolean storm) {
        return (float) (settings.rain().gravity() * (storm ? settings.rain().stormWindStrength() : settings.rain().windStrength()));
    }

    @Override
    public void emit(SpawnColumn column) {
        double y = settings.sand().spawnOnGround() ? column.surface : column.y;
        if (settings.doSandParticles() && sink.canSpawn(ParticleKind.SAND) && random.percent(settings.sand().density())) {
            sink.add(new DustMoteFX(env, column.x, y, column.z));
        }
        if (settings.doShrubParticles() && sink.canSpawn(ParticleKind.SAND) && random.percent(settings.shrub().density())) {
            sink.add(new ShrubFX(env, column.x, y, column.z));
        }
    }
}
