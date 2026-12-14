package com.garden.weather.particle.fog;

import com.garden.weather.particle.Particle;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.ParticleKind;
import com.garden.weather.particle.render.QuadWriter;
import com.garden.weather.particle.render.RenderFrame;
import com.garden.weather.particle.render.Rgb;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.world.biome.BiomeGenBase;

import java.util.Random;

/**
 * Ground fog: a large flat quad in the biome sky colour. As in 1.20 the quad
 * is 2 x size blocks and the dithered texture is stretched across it.
 */
@SideOnly(Side.CLIENT)
public class GroundFogFX extends Particle {

    private static final int MAX_AGE = 30000;
    private static final double DRIFT_SPEED = 0.005;
    private static final double CENTERED = 0.5;
    private static final double SYMMETRIC = 2.0;
    private static final float TARGET_ALPHA = 0.4f;
    private static final float SKY_TEMPERATURE = 0.0f;
    private static final float ROLL_PER_TICK = 0.002f;

    public GroundFogFX(ParticleEnvironment env, double x, double y, double z) {
        this(env, x, y, z, (float) env.settings().groundFog().size());
    }

    protected GroundFogFX(ParticleEnvironment env, double x, double y, double z, float scale) {
        super(env, x, y, z, scale);
        Random random = env.random();
        this.maxAge = MAX_AGE;
        this.motionX = DRIFT_SPEED * (random.nextDouble() - CENTERED) * SYMMETRIC;
        this.motionZ = DRIFT_SPEED * (random.nextDouble() - CENTERED) * SYMMETRIC;
        this.targetAlpha = TARGET_ALPHA;
        this.sprite = env.sprites().groundFog().first();
        BiomeGenBase biome = env.view().biome(floor(x), floor(z));
        if (biome != null) {
            int sky = biome.getSkyColorByTemp(SKY_TEMPERATURE);
            setColor(Rgb.red(sky), Rgb.green(sky), Rgb.blue(sky));
        }
    }

    @Override
    public ParticleKind kind() {
        return ParticleKind.FOG;
    }

    protected final float groundVisibility(RenderFrame frame) {
        double dy = Math.abs(relY(frame));
        double dx = relX(frame), dz = relZ(frame);
        double slope = dy / Math.sqrt(1.0 + dx * dx + dz * dz);
        return (float) Math.max(0.0, 1.0 - Math.max(dy / 8.0, slope * 2.5));
    }

    @Override
    public void render(RenderFrame frame, QuadWriter quads) {
        if (!beginQuad(quads, groundVisibility(frame))) return;
        quads.flat(relX(frame), relY(frame), relZ(frame), scale, scale, age * ROLL_PER_TICK, sprite);
    }
}
