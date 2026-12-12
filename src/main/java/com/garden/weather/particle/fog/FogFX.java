package com.garden.weather.particle.fog;

import com.garden.weather.client.wind.WindVector;
import com.garden.weather.particle.Particle;
import com.garden.weather.particle.ParticleEnvironment;
import com.garden.weather.particle.ParticleKind;
import com.garden.weather.particle.render.QuadWriter;
import com.garden.weather.particle.render.RenderFrame;
import com.garden.weather.particle.render.Rgb;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import java.util.Random;

/** Rain fog around the player: a visible cloud quad tinted by the surface. */
@SideOnly(Side.CLIENT)
public class FogFX extends Particle {

    private static final double MIN_SIZE = 0.8;
    /** Config size is a radius in the 1.20 reference; quads here are +/- scale. */
    private static final double CONFIG_SIZE_FACTOR = 2.0;
    private static final double SIZE_VARIATION_BASE = 0.65;
    private static final double SIZE_VARIATION_SPREAD = 0.70;
    /** Lifetime in ticks per block of particle radius. */
    private static final int AGE_PER_RADIUS_BLOCK = 5;
    private static final float ALPHA_BASE = 0.045f;
    private static final float ALPHA_SPREAD = 0.105f;
    /** Fog drifts with a third of the config gravity as wind strength. */
    private static final double WIND_DIVISOR = 3.0;
    /** Surface tint lifted towards neutral so the dither reads as haze, not yellow pixels. */
    private static final float TINT_FLOOR = 0.65f;
    private static final float TINT_GAIN = 0.25f;
    /** Extra render-side fade-in over this many ticks. */
    private static final float RENDER_FADE_TICKS = 40.0f;
    private static final float MIN_RENDER_SIZE = 0.1f;
    private static final float NO_ROLL = 0.0f;

    public FogFX(ParticleEnvironment env, double x, double y, double z) {
        super(env, x, y, z, (float) (Math.max(MIN_SIZE, env.settings().fog().size() * CONFIG_SIZE_FACTOR)
                * (SIZE_VARIATION_BASE + env.random().nextDouble() * SIZE_VARIATION_SPREAD)));
        Random random = env.random();
        this.maxAge = settings.particleRadius() * AGE_PER_RADIUS_BLOCK;
        this.targetAlpha = ALPHA_BASE + random.nextFloat() * ALPHA_SPREAD;
        WindVector wind = env.wind().sample(x, z, (float) (settings.fog().gravity() / WIND_DIVISOR
                * settings.fog().windMultiplier()));
        this.motionX = wind.x();
        this.motionZ = wind.z();
        this.sprite = env.sprites().fog().first();

        int color = env.surfaceColor(floor(x), floor(z));
        setColor(TINT_FLOOR + Rgb.red(color) * TINT_GAIN,
                TINT_FLOOR + Rgb.green(color) * TINT_GAIN,
                TINT_FLOOR + Rgb.blue(color) * TINT_GAIN);
    }

    @Override
    public ParticleKind kind() {
        return ParticleKind.FOG;
    }

    @Override
    public void render(RenderFrame frame, QuadWriter quads) {
        if (!beginQuad(quads, Math.min(1.0f, age / RENDER_FADE_TICKS))) return;
        float size = Math.max(MIN_RENDER_SIZE, scale);
        quads.billboard(relX(frame), relY(frame), relZ(frame), size, size, NO_ROLL, sprite);
    }
}
