package com.garden.weather.client.weather.spawn;

import com.garden.weather.client.weather.TickContext;
import com.garden.weather.client.weather.WindDrivenRain;
import com.garden.weather.client.world.climate.PrecipitationType;
import com.garden.weather.config.WeatherSettings;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.ParticleKind;
import com.garden.weather.particle.ParticleSink;
import com.garden.weather.particle.fog.GroundFogFX;
import com.garden.weather.particle.rain.RainFX;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Raindrops, mist among them and ground fog over water. */
@SideOnly(Side.CLIENT)
final class RainEmitter implements ColumnEmitter {

    private static final Logger LOG = LogManager.getLogger("ExtraWeather/Rain");

    /**
     * Visible amount = spawn rate x time in the air. A drop falls the band in
     * ~7 ticks, a flake in ~110: this rate balances rain against snow.
     */
    private static final double RATE = 1.6;
    /** Extra drops of one roll are scattered this far around the first one. */
    private static final double EXTRA_DROP_SPREAD = 1.0;
    private static final double EXTRA_DROP_HEIGHT = 4.0;
    private static final double MIN_FALL_SPEED = 0.01;
    /** Ground fog appears over liquid surfaces this many blocks below its configured height. */
    private static final int GROUND_FOG_DEPTH = 4;

    private final ParticleEnvironment env;
    private final WeatherSettings settings;
    /** Set once the ground fog class fails to link; the user setting stays untouched. */
    private boolean groundFogBroken;
    private final GroundFogSpacing fogSpacing = new GroundFogSpacing();
    private final ParticleSink sink;
    private final SpawnRandom random;
    private final CloudMist mist;

    RainEmitter(ParticleEnvironment env, SpawnRandom random, CloudMist mist) {
        this.env = env;
        this.settings = env.settings();
        this.sink = env.sink();
        this.random = random;
        this.mist = mist;
    }

    @Override
    public PrecipitationType type() {
        return PrecipitationType.RAIN;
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
        return Math.max(MIN_FALL_SPEED, settings.rain().gravity());
    }

    @Override
    public float windStrength(boolean storm) {
        return WindDrivenRain.windStrength(settings, storm);
    }

    @Override
    public void emit(SpawnColumn column) {
        boolean sheltered = column.y < column.surface;
        if (!sheltered) {
            mist.emit(column);
            spawnGroundFog(column);
        }
        if (!settings.doRainParticles()) return;
        int drops = random.rolls(SpawnRandom.share(settings.rain().density()) * RATE * column.humidity);
        // Only the original point was checked for an unobstructed path under the roof.
        if (sheltered) drops = Math.min(1, drops);
        for (int i = 0; i < drops && sink.canSpawn(ParticleKind.RAIN); i++) {
            boolean extra = i > 0;
            sink.add(new RainFX(env,
                    column.x + (extra ? random.centered(EXTRA_DROP_SPREAD) : 0.0),
                    column.y + (extra ? random.nextDouble() * EXTRA_DROP_HEIGHT : 0.0),
                    column.z + (extra ? random.centered(EXTRA_DROP_SPREAD) : 0.0)));
        }
    }

    /** Mist over lakes and rivers near the configured height while it rains. */
    private void spawnGroundFog(SpawnColumn column) {
        if (groundFogBroken || !settings.doGroundFogParticles() || !sink.canSpawn(ParticleKind.FOG)
                || sink.count(ParticleKind.FOG) >= settings.groundFog().density()) {
            return;
        }
        int maxHeight = settings.groundFog().spawnHeight();
        if (column.surface > maxHeight || column.surface < maxHeight - GROUND_FOG_DEPTH
                || !env.view().isLiquidSurface(column.columnX, column.columnZ)) {
            return;
        }
        if (!fogSpacing.isFree(column.x, column.z, settings.groundFog().size())) return;
        try {
            GroundFogFX layer = new GroundFogFX(env, column.x, column.surface + random.nextFloat(), column.z);
            sink.add(layer);
            fogSpacing.track(layer);
        } catch (LinkageError error) {
            // Ground fog is optional; a missing client class must not crash the weather tick.
            groundFogBroken = true;
            LOG.error("ground fog disabled: {}", error.getClass().getSimpleName());
        }
    }
}
